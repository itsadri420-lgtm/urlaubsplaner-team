package de.urlaubsplaner.app.domain

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** Wandelt ein JSON-Array in eine Liste um. */
fun <T> JSONArray.alle(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name, "")

private fun JSONObject.datum(name: String): LocalDate? =
    if (isNull(name)) null else runCatching { LocalDate.parse(optString(name).take(10)) }.getOrNull()

enum class AntragStatus(val anzeige: String, val farbe: Long) {
    ENTWURF("Entwurf", 0xFF64748B),
    BEANTRAGT("Beantragt", 0xFFF59E0B),
    GENEHMIGT("Genehmigt", 0xFF16A34A),
    ABGELEHNT("Abgelehnt", 0xFFDC2626),
    ZURUECKGEZOGEN("Zurückgezogen", 0xFF94A3B8);

    companion object {
        fun von(s: String?): AntragStatus = values().firstOrNull { it.name == s } ?: ENTWURF
    }
}

/** Urlaubsart. Nur Erholungsurlaub wird vom Jahresanspruch abgezogen. */
enum class UrlaubsTyp(val anzeige: String, val zaehltGegenAnspruch: Boolean) {
    ERHOLUNG("Erholungsurlaub", true),
    SONDER("Sonderurlaub", false),
    UNBEZAHLT("Unbezahlter Urlaub", false);

    companion object {
        fun von(s: String?): UrlaubsTyp = values().firstOrNull { it.name == s } ?: ERHOLUNG
    }
}

data class Profil(
    val id: String,
    val email: String,
    val name: String,
    val abteilung: String,
    val rolle: String,
    val status: String,
    val jahresurlaub: Int,
    val uebertrag: Int,
    val uebertragJahr: Int,
    val arbeitstage: Set<Int>
) {
    val istAdmin: Boolean get() = rolle == "admin" && status == "aktiv"
    val anzeigeName: String get() = name.ifBlank { email }
    val arbeitsWochentage: Set<DayOfWeek>
        get() = arbeitstage.filter { it in 1..7 }.map { DayOfWeek.of(it) }.toSet()

    fun uebertragFuer(jahr: Int): Int = if (jahr == uebertragJahr) uebertrag else 0

    companion object {
        fun aus(o: JSONObject) = Profil(
            id = o.getString("id"),
            email = o.text("email"),
            name = o.text("name"),
            abteilung = o.text("abteilung"),
            rolle = o.text("rolle").ifBlank { "mitarbeiter" },
            status = o.text("status").ifBlank { "wartend" },
            jahresurlaub = o.optInt("jahresurlaub", 30),
            uebertrag = o.optInt("uebertrag", 0),
            uebertragJahr = o.optInt("uebertrag_jahr", LocalDate.now().year),
            arbeitstage = o.text("arbeitstage").ifBlank { "1,2,3,4,5" }
                .split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        )
    }
}

data class Antrag(
    val id: Long,
    val userId: String,
    val von: LocalDate,
    val bis: LocalDate,
    val typ: UrlaubsTyp,
    val tage: Int,
    val status: AntragStatus,
    val nachricht: String,
    val bemerkungAdmin: String,
    val erstellt: LocalDate,
    val entschiedenAm: LocalDate?
) {
    companion object {
        fun aus(o: JSONObject) = Antrag(
            id = o.getLong("id"),
            userId = o.getString("user_id"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            typ = UrlaubsTyp.von(o.text("typ")),
            tage = o.optInt("tage", 0),
            status = AntragStatus.von(o.text("status")),
            nachricht = o.text("nachricht"),
            bemerkungAdmin = o.text("bemerkung_admin"),
            erstellt = o.datum("erstellt") ?: LocalDate.now(),
            entschiedenAm = o.datum("entschieden_am")
        )
    }
}

/** Abwesenheit eines Kollegen (nur Name, Zeitraum und Status – keine Nachrichten). */
data class Abwesenheit(
    val antragId: Long,
    val userId: String,
    val name: String,
    val abteilung: String,
    val von: LocalDate,
    val bis: LocalDate,
    val status: AntragStatus
) {
    companion object {
        fun aus(o: JSONObject) = Abwesenheit(
            antragId = o.getLong("id"),
            userId = o.getString("user_id"),
            name = o.text("name").ifBlank { "Kollege" },
            abteilung = o.text("abteilung"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            status = AntragStatus.von(o.text("status"))
        )
    }
}

data class Sperre(val id: Long, val von: LocalDate, val bis: LocalDate, val bezeichnung: String) {
    companion object {
        fun aus(o: JSONObject) = Sperre(
            id = o.getLong("id"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            bezeichnung = o.text("bezeichnung")
        )
    }
}

data class Einstellungen(
    val bundesland: Bundesland = Bundesland.BW,
    val maxAbwesend: Int = 2
)

