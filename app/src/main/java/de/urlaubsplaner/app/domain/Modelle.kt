package de.urlaubsplaner.app.domain

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** Wandelt ein JSON-Array in eine Liste um. */
fun <T> JSONArray.alle(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name, "")

private fun JSONObject.textOderNull(name: String): String? = if (isNull(name) || !has(name)) null else optString(name)

private fun JSONObject.zahlOderNull(name: String): Long? = if (isNull(name) || !has(name)) null else optLong(name)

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
    val arbeitstage: Set<Int>,
    val chefId: String?,
    val gruppeId: Long?
) {
    val istAdmin: Boolean get() = rolle == "admin" && status == "aktiv"
    val istChef: Boolean get() = rolle == "chef" && status == "aktiv"
    val istAktiv: Boolean get() = status == "aktiv"
    val rollenName: String
        get() = when (rolle) {
            "admin" -> "Admin"
            "chef" -> "Chef"
            else -> "Mitarbeiter"
        }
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
                .split(",").mapNotNull { it.trim().toIntOrNull() }.toSet(),
            chefId = o.textOderNull("chef_id"),
            gruppeId = o.zahlOderNull("gruppe_id")
        )
    }
}

data class Antrag(
    val id: Long,
    val userId: String,
    val von: LocalDate,
    val bis: LocalDate,
    val typ: UrlaubsTyp,
    val tage: Double,
    val status: AntragStatus,
    val nachricht: String,
    val bemerkungAdmin: String,
    val erstellt: LocalDate,
    val entschiedenAm: LocalDate?,
    val ersterHalb: Boolean = false,
    val letzterHalb: Boolean = false
) {
    val hatHalbtag: Boolean get() = ersterHalb || letzterHalb

    companion object {
        fun aus(o: JSONObject) = Antrag(
            id = o.getLong("id"),
            userId = o.getString("user_id"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            typ = UrlaubsTyp.von(o.text("typ")),
            tage = o.optDouble("tage", 0.0).let { if (it.isNaN()) 0.0 else it },
            status = AntragStatus.von(o.text("status")),
            nachricht = o.text("nachricht"),
            bemerkungAdmin = o.text("bemerkung_admin"),
            erstellt = o.datum("erstellt") ?: LocalDate.now(),
            entschiedenAm = o.datum("entschieden_am"),
            ersterHalb = o.optBoolean("erster_halb", false),
            letzterHalb = o.optBoolean("letzter_halb", false)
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
    val status: AntragStatus,
    val gruppeId: Long?
) {
    companion object {
        fun aus(o: JSONObject) = Abwesenheit(
            antragId = o.getLong("id"),
            userId = o.getString("user_id"),
            name = o.text("name").ifBlank { "Kollege" },
            abteilung = o.text("abteilung"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            status = AntragStatus.von(o.text("status")),
            gruppeId = o.zahlOderNull("gruppe_id")
        )
    }
}

/** Eine Gruppe (Team) eines Chefs. Der Code ist nur für Chef und Admin sichtbar. */
data class Gruppe(
    val id: Long,
    val chefId: String,
    val name: String,
    val beschreibung: String,
    val farbe: String,
    val emoji: String,
    val maxAbwesend: Int,
    val code: String
) {
    /** Code zum Anzeigen, z. B. "K7M2-9QXA". */
    val codeAnzeige: String get() = if (code.length == 8) code.substring(0, 4) + "-" + code.substring(4) else code

    companion object {
        fun aus(o: JSONObject) = Gruppe(
            id = o.getLong("id"),
            chefId = o.text("chef_id"),
            name = o.text("name"),
            beschreibung = o.text("beschreibung"),
            farbe = o.text("farbe").ifBlank { "#2F6BFF" },
            emoji = o.text("emoji").ifBlank { "🛒" },
            maxAbwesend = o.optInt("max_abwesend", 2),
            code = o.text("code")
        )
    }
}

data class TeamMitglied(val id: String, val name: String, val rolle: String) {
    companion object {
        fun aus(o: JSONObject) = TeamMitglied(o.getString("id"), o.text("name"), o.text("rolle"))
    }
}

data class Krankmeldung(
    val id: Long,
    val userId: String,
    val von: LocalDate,
    val bis: LocalDate,
    val notiz: String,
    val nachweis: Boolean,
    val fotoPfad: String
) {
    val hatNachweis: Boolean get() = nachweis || fotoPfad.isNotBlank()

    companion object {
        fun aus(o: JSONObject) = Krankmeldung(
            id = o.getLong("id"),
            userId = o.getString("user_id"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            notiz = o.text("notiz"),
            nachweis = o.optBoolean("nachweis", false),
            fotoPfad = o.text("foto_pfad")
        )
    }
}

data class Sperre(val id: Long, val von: LocalDate, val bis: LocalDate, val bezeichnung: String, val chefId: String?) {
    companion object {
        fun aus(o: JSONObject) = Sperre(
            id = o.getLong("id"),
            von = LocalDate.parse(o.getString("von")),
            bis = LocalDate.parse(o.getString("bis")),
            bezeichnung = o.text("bezeichnung"),
            chefId = o.textOderNull("chef_id")
        )
    }
}

data class Einstellungen(
    val bundesland: Bundesland = Bundesland.BW,
    val maxAbwesend: Int = 2,
    val regeln: Regeln = Regeln()
)

/**
 * Regeln für Resturlaub: automatisch ins Folgejahr übertragen, bis zu einem Stichtag nutzbar,
 * optional begrenzt auf eine Höchstzahl Tage.
 */
data class Regeln(
    val uebertragAuto: Boolean = true,
    val verfallMonat: Int = 3,
    val verfallTag: Int = 31,
    val maxUebertrag: Int? = null
) {
    fun verfall(jahr: Int): LocalDate {
        val m = LocalDate.of(jahr, verfallMonat.coerceIn(1, 12), 1)
        return m.withDayOfMonth(verfallTag.coerceIn(1, m.lengthOfMonth()))
    }

    companion object {
        fun aus(o: JSONObject) = Regeln(
            uebertragAuto = o.optBoolean("uebertrag_auto", true),
            verfallMonat = o.optInt("verfall_monat", 3),
            verfallTag = o.optInt("verfall_tag", 31),
            maxUebertrag = if (o.isNull("max_uebertrag") || !o.has("max_uebertrag")) null else o.optInt("max_uebertrag")
        )
    }
}

/** Urlaubstage schön anzeigen: 7 oder 7,5. */
fun Double.tage(): String =
    if (this % 1.0 == 0.0) this.toLong().toString() else String.format(java.util.Locale.GERMAN, "%.1f", this)

