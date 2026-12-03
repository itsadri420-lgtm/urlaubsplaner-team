package de.urlaubsplaner.app.data

import android.content.Context
import de.urlaubsplaner.app.Config
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiFehler(nachricht: String, val code: Int = 0) : Exception(nachricht)

/**
 * Verbindung zu Supabase: Anmeldung (Auth), Datenbank (REST) und Fotos (Storage).
 * Alle Methoden blockieren und müssen im Hintergrund (Dispatchers.IO) aufgerufen werden.
 */
class Api(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("sitzung", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonTyp = "application/json; charset=utf-8".toMediaType()

    private val url: String get() = Config.SUPABASE_URL.trim().trimEnd('/')
    private val key: String get() = Config.SUPABASE_ANON_KEY.trim()

    // Immer frisch aus dem Speicher lesen: App und Hintergrund-Prüfung teilen sich die Sitzung.
    private val accessToken: String? get() = prefs.getString("access", null)
    private val refreshToken: String? get() = prefs.getString("refresh", null)
    val userId: String? get() = prefs.getString("uid", null)

    fun hatSitzung(): Boolean = refreshToken != null && userId != null

    @Synchronized
    private fun speichereSitzung(o: JSONObject) {
        prefs.edit()
            .putString("access", o.getString("access_token"))
            .putString("refresh", o.getString("refresh_token"))
            .putString("uid", o.getJSONObject("user").getString("id"))
            .commit()
    }

    fun sitzungLoeschen() {
        prefs.edit().remove("access").remove("refresh").remove("uid").commit()
    }

    /** Registrierung mit Chef- oder Gruppen-Code. Liefert true, wenn direkt eine Sitzung besteht. */
    fun registrieren(email: String, passwort: String, name: String, code: String): Boolean {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", passwort)
            .put("data", JSONObject().put("name", name.trim()).put("code", code.trim()))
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

    private fun rohAusfuehren(req: Request): ByteArray {
        try {
            client.newCall(req).execute().use { resp ->
                val daten = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) throw ApiFehler(fehlertext(String(daten, Charsets.UTF_8), resp.code), resp.code)
                return daten
            }
        } catch (e: IOException) {
            throw ApiFehler("Keine Verbindung zum Server. Bitte Internet prüfen.")
        }
    }

    private fun ausfuehren(req: Request): String = String(rohAusfuehren(req), Charsets.UTF_8)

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
            roh.contains("Database error saving new user", true) || roh.contains("UNGUELTIGER_CODE") ->
                "Der Code ist ungültig. Bitte prüfe den Chef- oder Team-Code."
            roh.contains("Password should be", true) -> "Das Passwort ist zu kurz."
            roh.contains("Email not confirmed", true) -> "Die E-Mail-Adresse ist noch nicht bestätigt."
            roh.contains("row-level security", true) -> "Keine Berechtigung für diese Aktion."
            roh.contains("Invalid API key", true) -> "Der Server-Schlüssel ist falsch."
            roh.contains("rate limit", true) -> "Zu viele Versuche. Bitte kurz warten."
            roh.contains("Token has expired", true) || roh.contains("otp_expired", true) ->
                "Der Code ist ungültig oder abgelaufen."
            roh.contains("Error sending recovery email", true) || roh.contains("sending", true) && roh.contains("email", true) ->
                "Die E-Mail konnte nicht gesendet werden. Der Admin muss in Supabase den E-Mail-Versand (SMTP) einrichten."
            roh.isBlank() -> "Serverfehler ($code)"
            else -> roh
        }
    }

    /** Führt eine Anfrage mit Anmeldung aus und erneuert die Sitzung einmal, falls sie abgelaufen ist. */
    private fun mitSitzung(bau: (String?) -> Request): ByteArray {
        return try {
            rohAusfuehren(bau(accessToken))
        } catch (e: ApiFehler) {
            if ((e.code == 401 || e.code == 403 && e.message?.contains("jwt", true) == true) && refreshToken != null) {
                erneuern()
                rohAusfuehren(bau(accessToken))
            } else {
                throw e
            }
        }
    }

    private fun rest(methode: String, pfad: String, body: String?, prefer: String = "return=representation"): String {
        val daten = mitSitzung { token ->
            val b = Request.Builder()
                .url("$url/rest/v1/$pfad")
                .header("apikey", key)
                .header("Prefer", prefer)
                .method(methode, body?.toRequestBody(jsonTyp))
            if (token != null) b.header("Authorization", "Bearer $token")
            b.build()
        }
        return String(daten, Charsets.UTF_8)
    }

    fun liste(pfad: String): JSONArray = JSONArray(rest("GET", pfad, null).ifBlank { "[]" })

    fun einfuegen(tabelle: String, o: JSONObject): JSONArray =
        JSONArray(rest("POST", tabelle, o.toString()).ifBlank { "[]" })

    fun aendern(pfad: String, o: JSONObject): JSONArray =
        JSONArray(rest("PATCH", pfad, o.toString()).ifBlank { "[]" })

    fun loeschen(pfad: String): JSONArray = JSONArray(rest("DELETE", pfad, null).ifBlank { "[]" })

    fun rpc(name: String, args: JSONObject): String = rest("POST", "rpc/$name", args.toString()).trim()

    /** Einfügen oder (bei gleichem Schlüssel) aktualisieren. */
    fun upsert(tabelle: String, o: JSONObject): JSONArray =
        JSONArray(rest("POST", tabelle, o.toString(), "resolution=merge-duplicates,return=representation").ifBlank { "[]" })

    // ------------------------------------------------------------ Passwort vergessen

    /** Schickt eine E-Mail mit einem Code zum Zurücksetzen des Passworts. */
    fun passwortVergessen(email: String) {
        auth("recover", JSONObject().put("email", email.trim()))
    }

    /** Prüft den Code aus der E-Mail und setzt ein neues Passwort. Danach ist man angemeldet. */
    fun passwortZuruecksetzen(email: String, code: String, neu: String) {
        val r = auth(
            "verify",
            JSONObject().put("type", "recovery").put("email", email.trim()).put("token", code.trim())
        )
        if (!r.has("access_token")) throw ApiFehler("Der Code ist ungültig oder abgelaufen.")
        speichereSitzung(r)
        mitSitzung { token ->
            Request.Builder()
                .url("$url/auth/v1/user")
                .header("apikey", key)
                .header("Authorization", "Bearer $token")
                .put(JSONObject().put("password", neu).toString().toRequestBody(jsonTyp))
                .build()
        }
    }

    // ------------------------------------------------------------ Fotos (privater Speicher "nachweise")

    private fun speicher(methode: String, teil: String, body: RequestBody?): ByteArray = mitSitzung { token ->
        val b = Request.Builder()
            .url("$url/storage/v1/$teil")
            .header("apikey", key)
            .method(methode, body)
        if (token != null) b.header("Authorization", "Bearer $token")
        b.build()
    }

    fun fotoHochladen(pfad: String, daten: ByteArray) {
        speicher("POST", "object/nachweise/$pfad", daten.toRequestBody("image/jpeg".toMediaType()))
    }

    fun fotoLaden(pfad: String): ByteArray = speicher("GET", "object/authenticated/nachweise/$pfad", null)

    fun fotoLoeschen(pfad: String) {
        speicher("DELETE", "object/nachweise/$pfad", null)
    }
}

