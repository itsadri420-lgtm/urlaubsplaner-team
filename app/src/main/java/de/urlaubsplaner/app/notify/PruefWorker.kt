package de.urlaubsplaner.app.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.urlaubsplaner.app.data.Api
import de.urlaubsplaner.app.data.ApiFehler
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.RechnerKontext
import de.urlaubsplaner.app.domain.Regeln
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.alle
import de.urlaubsplaner.app.domain.tage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * Prüft im Hintergrund (ca. alle 15 Minuten), ob es Neuigkeiten gibt:
 * Mitarbeiter: Entscheidungen über eigene Anträge.
 * Chef/Admin: neue oder zurückgezogene Anträge und neue Teammitglieder.
 */
class PruefWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        val api = Api(c)
        val uid = api.userId ?: return@withContext Result.success()
        val prefs = c.getSharedPreferences("benachrichtigung", Context.MODE_PRIVATE)
        val jetzt = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        val seit = prefs.getString("seit", null)
        if (seit == null) {
            prefs.edit().putString("seit", jetzt.toString()).apply()
            return@withContext Result.success()
        }
        try {
            // Kommen Ereignisse schon per Push, hier nicht doppelt melden.
            val meldungen = if (Push.aktiv(c)) mutableListOf<Pair<String, String>>() else neuigkeiten(api, uid, seit).toMutableList()
            prefs.edit().putString("seit", jetzt.toString()).apply()
            val heute = LocalDate.now()
            if (prefs.getString("erinnerung_tag", "") != heute.toString()) {
                meldungen += erinnerungen(api, uid, heute, prefs)
                prefs.edit().putString("erinnerung_tag", heute.toString()).apply()
            }
            meldungen.forEach { (titel, text) -> Benachrichtigungen.zeigen(c, titel, text) }
            Result.success()
        } catch (e: ApiFehler) {
            if (e.code in 400..499) Result.success() else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    /** Einmal am Tag: Urlaub beginnt morgen, Resturlaub verfällt in 30 bzw. 7 Tagen. */
    private fun erinnerungen(
        api: Api,
        uid: String,
        heute: LocalDate,
        prefs: android.content.SharedPreferences
    ): List<Pair<String, String>> {
        val m = mutableListOf<Pair<String, String>>()
        val erledigt = (prefs.getStringSet("erinnert", emptySet()) ?: emptySet()).toMutableSet()
        val f = DateTimeFormatter.ofPattern("dd.MM.")
        val morgen = heute.plusDays(1)
        api.liste("antraege?user_id=eq.$uid&status=eq.GENEHMIGT&von=eq.$morgen&select=id,von,bis").alle { it }.forEach { a ->
            val key = "start_${a.getLong("id")}"
            if (erledigt.add(key)) {
                m += "Morgen geht's los 🌴" to "Dein Urlaub beginnt morgen (bis ${LocalDate.parse(a.getString("bis")).format(f)}). Gute Erholung!"
            }
        }
        val pl = api.liste("profile?id=eq.$uid&select=*")
        if (pl.length() > 0) {
            val p = Profil.aus(pl.getJSONObject(0))
            val e = api.liste("einstellungen?id=eq.1&select=*").alle { it }.firstOrNull()
            var regeln = e?.let { Regeln.aus(it) } ?: Regeln()
            val land = Bundesland.vonKuerzel(e?.optString("bundesland"))
            val cid = p.chefId
            if (cid != null) {
                api.liste("chef_regeln?chef_id=eq.$cid&select=*").alle { Regeln.aus(it) }.firstOrNull()?.let { regeln = it }
            }
            val konto = Urlaubsrechner.Konto(
                antraege = api.liste("antraege?user_id=eq.$uid&select=*").alle { Antrag.aus(it) },
                k = RechnerKontext(land, p.arbeitsWochentage),
                anspruch = p.jahresurlaub,
                startUebertrag = p.uebertrag,
                startJahr = p.uebertragJahr,
                regeln = regeln,
                krank = api.liste("krankmeldungen?user_id=eq.$uid&select=*").alle { Krankmeldung.aus(it) }
            )
            val b = Urlaubsrechner.bilanz(heute.year, konto, heute)
            val vd = b.verfallDatum
            if (b.drohtVerfall > 0 && vd != null) {
                val rest = ChronoUnit.DAYS.between(heute, vd)
                val stufe = when {
                    rest in 0..7 -> 7
                    rest in 8..30 -> 30
                    else -> null
                }
                if (stufe != null && erledigt.add("verfall_${heute.year}_$stufe")) {
                    m += "Resturlaub verfällt bald" to
                        "${b.drohtVerfall.tage()} Tage Resturlaub verfallen am ${vd.format(f)}, wenn du sie nicht vorher nimmst."
                }
            }
        }
        prefs.edit().putStringSet("erinnert", erledigt).apply()
        return m
    }

    private fun zeit(o: JSONObject, feld: String): Instant? =
        if (o.isNull(feld)) null else runCatching { OffsetDateTime.parse(o.getString(feld)).toInstant() }.getOrNull()

    private fun neuigkeiten(api: Api, uid: String, seit: String): List<Pair<String, String>> {
        val ab = Instant.parse(seit)
        val ich = api.liste("profile?id=eq.$uid&select=rolle,status").alle { it }.firstOrNull()
            ?: return emptyList()
        if (ich.optString("status") != "aktiv") return emptyList()
        val verwaltet = ich.optString("rolle") != "mitarbeiter"
        val f = DateTimeFormatter.ofPattern("dd.MM.")
        val meldungen = mutableListOf<Pair<String, String>>()

        val geaendert = api.liste("antraege?select=*&geaendert=gt.$seit&order=geaendert.asc").alle { it }
        val fremdeIds = geaendert.map { it.getString("user_id") }.filter { it != uid }.distinct()
        val namen = if (fremdeIds.isEmpty()) emptyMap() else
            api.liste("profile?select=id,name,email&id=in.(${fremdeIds.joinToString(",")})")
                .alle { it }.associate { it.getString("id") to it.optString("name").ifBlank { it.optString("email") } }

        for (a in geaendert) {
            val von = LocalDate.parse(a.getString("von")).format(f)
            val bis = LocalDate.parse(a.getString("bis")).format(f)
            val zeitraum = if (von == bis) von else "$von – $bis"
            val status = a.optString("status")
            val entschieden = zeit(a, "entschieden_am")
            val entschiedenVon = if (a.isNull("entschieden_von")) null else a.getString("entschieden_von")
            if (a.getString("user_id") == uid) {
                if (entschieden != null && entschieden.isAfter(ab) && entschiedenVon != uid) {
                    val wort = when (status) {
                        "GENEHMIGT" -> "genehmigt ✅"
                        "ABGELEHNT" -> "abgelehnt"
                        "ZURUECKGEZOGEN" -> "storniert"
                        else -> continue
                    }
                    val bem = a.optString("bemerkung_admin")
                    meldungen += "Urlaub $wort" to ("Dein Urlaub $zeitraum wurde $wort." + if (bem.isNotBlank()) " Bemerkung: $bem" else "")
                }
            } else if (verwaltet) {
                val name = namen[a.getString("user_id")] ?: "Ein Mitarbeiter"
                when {
                    status == "BEANTRAGT" -> meldungen += "Neuer Urlaubsantrag" to "$name möchte Urlaub: $zeitraum"
                    status == "ZURUECKGEZOGEN" && entschiedenVon == null ->
                        meldungen += "Antrag zurückgezogen" to "$name hat den Antrag $zeitraum zurückgezogen."
                }
            }
        }

        if (verwaltet) {
            val neu = api.liste("profile?select=name,email,rolle&erstellt=gt.$seit&id=neq.$uid").alle { it }
            for (p in neu) {
                val name = p.optString("name").ifBlank { p.optString("email") }
                meldungen += if (p.optString("rolle") == "chef") {
                    "Neuer Chef registriert" to "$name hat sich als Chef registriert."
                } else {
                    "Neues Teammitglied" to "$name ist deinem Team beigetreten."
                }
            }
        }
        return meldungen
    }

    companion object {
        private const val NAME = "urlaub_pruefen"

        fun planen(c: Context) {
            val netz = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val req = PeriodicWorkRequestBuilder<PruefWorker>(15, TimeUnit.MINUTES)
                .setConstraints(netz)
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** Einmal sofort prüfen (z. B. zum Testen). */
        fun jetztPruefen(c: Context) {
            WorkManager.getInstance(c).enqueue(OneTimeWorkRequestBuilder<PruefWorker>().build())
        }

        /** Beim Öffnen der App ist alles gesehen – ab jetzt nur Neues melden. */
        fun gesehen(c: Context) {
            c.getSharedPreferences("benachrichtigung", Context.MODE_PRIVATE).edit()
                .putString("seit", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()).apply()
        }
    }
}

