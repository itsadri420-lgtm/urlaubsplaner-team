package de.urlaubsplaner.app.data

import android.content.Context
import de.urlaubsplaner.app.Config
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiFehler(nachricht: String, val code: Int = 0) : Exception(nachricht)

/**
 * Verbindung zu Supabase: Anmeldung (Auth) und Datenbank (REST).
 * Alle Methoden blockieren und müssen im Hintergrund (Dispatchers.IO) aufgerufen werden.
 */
class Api(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("sitzung", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonTyp = "application/json; charset=utf-8".toMediaType()

    private val url: String
        get() = Config.SUPABASE_URL.ifBlank { prefs.getString("url", "") ?: "" }.trim().trimEnd('/')
    private val key: String
        get() = Config.SUPABASE_ANON_KEY.ifBlank { prefs.getString("key", "") ?: "" }.trim()

    private var accessToken: String? = prefs.getString("access", null)
    private var refreshToken: String? = prefs.getString("refresh", null)
    var userId: String? = prefs.getString("uid", null)
        private set

    fun istKonfiguriert(): Boolean = url.startsWith("https://") && key.isNotEmpty()
    fun istFestEingetragen(): Boolean = Config.SUPABASE_URL.isNotBlank() && Config.SUPABASE_ANON_KEY.isNotBlank()

    fun konfigurieren(u: String, k: String) {
        prefs.edit().putString("url", u.trim()).putString("key", k.trim()).apply()
    }

    fun hatSitzung(): Boolean = refreshToken != null && userId != null

    private fun speichereSitzung(o: JSONObject) {
        accessToken = o.getString("access_token")
        refreshToken = o.getString("refresh_token")
        userId = o.getJSONObject("user").getString("id")
        prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putString("uid", userId)
            .apply()
    }

    fun sitzungLoeschen() {
        accessToken = null
        refreshToken = null
        userId = null
        prefs.edit().remove("access").remove("refresh").remove("uid").apply()
    }

    /** Liefert true, wenn direkt eine Sitzung besteht (E-Mail-Bestätigung in Supabase ausgeschaltet). */
    fun registrieren(email: String, passwort: String, name: String): Boolean {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", passwort)
            .put("data", JSONObject().put("name", name.trim()))
        val r = auth("signup", body)
        return if (r.has("access_token")) {
            speichereSitzung(r)
            true
        } else {
            false
        }
    }

    fun anmelden(email: String, passwort: String) {
        speichereSitzung(
            auth("token?grant_type=password", JSONObject().put("email", email.trim()).put("password", passwort))
        )
    }

    fun erneuern() {
        val r = refreshToken ?: throw ApiFehler("Nicht angemeldet.", 401)
        speichereSitzung(auth("token?grant_type=refresh_token", JSONObject().put("refresh_token", r)))
    }

    fun abmelden() {
        val t = accessToken
        if (t != null) {
            try {
                val req = Request.Builder()
                    .url("$url/auth/v1/logout")
                    .header("apikey", key)
                    .header("Authorization", "Bearer $t")
                    .post("{}".toRequestBody(jsonTyp))
                    .build()
                ausfuehren(req)
            } catch (_: Exception) {
            }
        }
        sitzungLoeschen()
    }

    private fun auth(pfad: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$url/auth/v1/$pfad")
            .header("apikey", key)
            .post(body.toString().toRequestBody(jsonTyp))
            .build()
        val text = ausfuehren(req)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun ausfuehren(req: Request): String {
        try {
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw ApiFehler(fehlertext(text, resp.code), resp.code)
                return text
            }
        } catch (e: IOException) {
            throw ApiFehler("Keine Verbindung zum Server. Bitte Internet prüfen.")
        }
    }

    private fun fehlertext(text: String, code: Int): String {
        val roh = try {
            val o = JSONObject(text)
            listOf("msg", "message", "error_description", "error")
                .map { if (o.isNull(it)) "" else o.optString(it) }
                .firstOrNull { it.isNotBlank() } ?: text
        } catch (e: Exception) {
            text
        }
        return when {
            roh.contains("Invalid login credentials", true) -> "E-Mail oder Passwort falsch."
            roh.contains("already registered", true) -> "Diese E-Mail ist schon registriert. Bitte anmelden."
            roh.contains("Password should be", true) -> "Das Passwort ist zu kurz."
            roh.contains("Email not confirmed", true) -> "Die E-Mail-Adresse ist noch nicht bestätigt."
            roh.contains("row-level security", true) -> "Keine Berechtigung für diese Aktion."
            roh.contains("Invalid API key", true) -> "Der Server-Schlüssel (anon key) ist falsch."
            roh.isBlank() -> "Serverfehler ($code)"
            else -> roh
        }
    }

    private fun rest(methode: String, pfad: String, body: String?): String {
        fun bau(): Request {
            val b = Request.Builder()
                .url("$url/rest/v1/$pfad")
                .header("apikey", key)
                .header("Prefer", "return=representation")
                .method(methode, body?.toRequestBody(jsonTyp))
            val t = accessToken
            if (t != null) b.header("Authorization", "Bearer $t")
            return b.build()
        }
        return try {
            ausfuehren(bau())
        } catch (e: ApiFehler) {
            if (e.code == 401 && refreshToken != null) {
                erneuern()
                ausfuehren(bau())
            } else {
                throw e
            }
        }
    }

    fun liste(pfad: String): JSONArray = JSONArray(rest("GET", pfad, null).ifBlank { "[]" })

    fun einfuegen(tabelle: String, o: JSONObject): JSONArray =
        JSONArray(rest("POST", tabelle, o.toString()).ifBlank { "[]" })

    fun aendern(pfad: String, o: JSONObject): JSONArray =
        JSONArray(rest("PATCH", pfad, o.toString()).ifBlank { "[]" })

    fun loeschen(pfad: String): JSONArray = JSONArray(rest("DELETE", pfad, null).ifBlank { "[]" })

    fun rpc(name: String, args: JSONObject): String = rest("POST", "rpc/$name", args.toString()).trim()
}


