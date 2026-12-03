package de.urlaubsplaner.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.urlaubsplaner.app.data.Api
import de.urlaubsplaner.app.data.ApiFehler
import de.urlaubsplaner.app.domain.Abwesenheit
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Bilanz
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Einstellungen
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.RechnerKontext
import de.urlaubsplaner.app.domain.Sperre
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.UrlaubsTyp
import de.urlaubsplaner.app.domain.alle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

enum class Phase { LADEN, KONFIG, LOGIN, WARTEN, DEAKTIVIERT, APP }

class AppVM(app: Application) : AndroidViewModel(app) {

    private val api = Api(app)

    var phase by mutableStateOf(Phase.LADEN)
        private set
    var laedt by mutableStateOf(false)
        private set
    var meldung by mutableStateOf<String?>(null)

    var profil by mutableStateOf<Profil?>(null)
        private set
    var antraege by mutableStateOf<List<Antrag>>(emptyList())
        private set
    var abwesenheiten by mutableStateOf<List<Abwesenheit>>(emptyList())
        private set
    var sperren by mutableStateOf<List<Sperre>>(emptyList())
        private set
    var einstellungen by mutableStateOf(Einstellungen())
        private set
    var alleProfile by mutableStateOf<List<Profil>>(emptyList())
        private set
    var alleAntraege by mutableStateOf<List<Antrag>>(emptyList())
        private set

    var jahr by mutableStateOf(LocalDate.now().year)

    val serverFestEingetragen: Boolean get() = api.istFestEingetragen()

    init {
        start()
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun aktion(block: suspend () -> Unit) {
        viewModelScope.launch {
            laedt = true
            try {
                block()
            } catch (e: Exception) {
                meldung = e.message ?: "Unbekannter Fehler"
            } finally {
                laedt = false
            }
        }
    }

    // ------------------------------------------------------------ Start & Anmeldung

    fun start() {
        aktion {
            if (!api.istKonfiguriert()) {
                phase = Phase.KONFIG
                return@aktion
            }
            if (!api.hatSitzung()) {
                phase = Phase.LOGIN
                return@aktion
            }
            try {
                io { api.erneuern() }
            } catch (e: ApiFehler) {
                if (e.code in 400..499) {
                    api.sitzungLoeschen()
                    phase = Phase.LOGIN
                    return@aktion
                }
                throw e
            }
            laden()
        }
    }

    fun serverAendern() {
        api.sitzungLoeschen()
        phase = Phase.KONFIG
    }

    fun konfigurieren(url: String, key: String) {
        when {
            !url.trim().startsWith("https://") -> meldung = "Die URL muss mit https:// beginnen."
            key.isBlank() -> meldung = "Bitte den anon-Key eintragen."
            else -> {
                api.konfigurieren(url, key)
                start()
            }
        }
    }

    fun anmelden(email: String, passwort: String) {
        aktion {
            io { api.anmelden(email, passwort) }
            laden()
        }
    }

    fun registrieren(name: String, email: String, passwort: String) {
        aktion {
            val mitSitzung = io { api.registrieren(email, passwort, name) }
            if (mitSitzung) {
                laden()
            } else {
                meldung = "Registriert. Bitte bestätige zuerst den Link in deiner E-Mail und melde dich dann an."
            }
        }
    }

    fun abmelden() {
        aktion {
            io { api.abmelden() }
            profil = null
            antraege = emptyList()
            abwesenheiten = emptyList()
            alleProfile = emptyList()
            alleAntraege = emptyList()
            phase = Phase.LOGIN
        }
    }

    fun neuLaden() {
        aktion { laden() }
    }

    private suspend fun laden() {
        val uid = api.userId
        if (uid == null) {
            phase = Phase.LOGIN
            return
        }
        val pListe = io { api.liste("profile?id=eq.$uid&select=*") }
        if (pListe.length() == 0) {
            api.sitzungLoeschen()
            phase = Phase.LOGIN
            meldung = "Kein Profil gefunden. Wurde das SQL-Skript in Supabase ausgeführt?"
            return
        }
        val p = Profil.aus(pListe.getJSONObject(0))
        profil = p
        when (p.status) {
            "aktiv" -> {}
            "deaktiviert" -> {
                phase = Phase.DEAKTIVIERT
                return
            }
            else -> {
                phase = Phase.WARTEN
                return
            }
        }
        val e = io { api.liste("einstellungen?id=eq.1&select=*") }
        einstellungen = if (e.length() > 0) {
            val o = e.getJSONObject(0)
            Einstellungen(Bundesland.vonKuerzel(o.optString("bundesland")), o.optInt("max_abwesend", 2))
        } else {
            Einstellungen()
        }
        antraege = io { api.liste("antraege?user_id=eq.$uid&select=*&order=von.asc") }.alle { Antrag.aus(it) }
        abwesenheiten = io { api.liste("abwesenheiten?select=*&order=von.asc") }.alle { Abwesenheit.aus(it) }
        sperren = io { api.liste("sperren?select=*&order=von.asc") }.alle { Sperre.aus(it) }
        if (p.istAdmin) {
            alleProfile = io { api.liste("profile?select=*&order=name.asc") }.alle { Profil.aus(it) }
            alleAntraege = io { api.liste("antraege?select=*&order=von.asc") }.alle { Antrag.aus(it) }
        } else {
            alleProfile = emptyList()
            alleAntraege = emptyList()
        }
        phase = Phase.APP
    }

    fun codeEinloesen(code: String) {
        aktion {
            val ok = io { api.rpc("code_einloesen", JSONObject().put("code", code.trim())) } == "true"
            if (ok) {
                laden()
                meldung = "Freigeschaltet. Willkommen!"
            } else {
                meldung = "Der Code ist falsch."
            }
        }
    }

    // ------------------------------------------------------------ Berechnungen

    fun kontext(p: Profil) = RechnerKontext(einstellungen.bundesland, p.arbeitsWochentage)

    fun profilVon(id: String): Profil? =
        if (id == profil?.id) profil else alleProfile.firstOrNull { it.id == id }

    fun eigeneBilanz(j: Int): Bilanz? {
        val p = profil ?: return null
        return Urlaubsrechner.bilanz(j, antraege, kontext(p), p.jahresurlaub, p.uebertragFuer(j))
    }

    fun bilanzFuer(p: Profil, j: Int): Bilanz =
        Urlaubsrechner.bilanz(j, alleAntraege.filter { it.userId == p.id }, kontext(p), p.jahresurlaub, p.uebertragFuer(j))

    fun tageFuer(a: Antrag): Int {
        val p = profilVon(a.userId) ?: profil ?: return a.tage
        return Urlaubsrechner.urlaubstage(a.von, a.bis, kontext(p))
    }

    fun kollegenImZeitraum(userId: String, von: LocalDate, bis: LocalDate): List<Abwesenheit> =
        abwesenheiten.filter { it.userId != userId && Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis) }

    /** Alle Warnungen zu einem (geplanten) Antrag. Es wird nichts automatisch abgelehnt. */
    fun pruefen(
        p: Profil,
        ohneId: Long?,
        von: LocalDate,
        bis: LocalDate,
        typ: UrlaubsTyp,
        eigene: List<Antrag>
    ): List<String> {
        val k = kontext(p)
        val w = mutableListOf<String>()
        if (typ.zaehltGegenAnspruch) {
            for (j in von.year..bis.year) {
                val tageJ = Urlaubsrechner.urlaubstageImJahr(von, bis, j, k)
                if (tageJ == 0) continue
                val b = Urlaubsrechner.bilanz(j, eigene, k, p.jahresurlaub, p.uebertragFuer(j), ohneId = ohneId)
                if (tageJ > b.verfuegbar) {
                    w += "Nicht genug Urlaubstage $j: benötigt $tageJ, verfügbar ${b.verfuegbar}."
                } else if (tageJ > b.nachOffenen) {
                    w += "Zusammen mit den offenen Anträgen reichen die Tage $j nicht: benötigt $tageJ, " +
                        "nach offenen Anträgen frei ${b.nachOffenen}."
                }
            }
        }
        eigene.filter {
            it.id != ohneId &&
                (it.status == AntragStatus.BEANTRAGT || it.status == AntragStatus.GENEHMIGT) &&
                Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis)
        }.forEach {
            w += "Überschneidet sich mit eigenem Antrag ${it.von.kurz()} – ${it.bis.kurz()} (${it.status.anzeige})."
        }
        sperren.filter { Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis) }.forEach {
            w += "Urlaubssperre: ${it.bezeichnung.ifBlank { "Sperre" }} (${it.von.kurz()} – ${it.bis.kurz()})."
        }
        val kollegen = kollegenImZeitraum(p.id, von, bis)
        if (kollegen.isNotEmpty()) {
            val spitze = Urlaubsrechner.maxGleichzeitig(von, bis, kollegen.map { it.von to it.bis }, k)
            val gesamt = spitze.anzahl + 1
            if (spitze.tag != null && gesamt > einstellungen.maxAbwesend) {
                w += "Besetzung: Am ${spitze.tag.kurz()} wären $gesamt Personen gleichzeitig weg " +
                    "(erlaubt: ${einstellungen.maxAbwesend})."
            }
        }
        return w
    }

    // ------------------------------------------------------------ Anträge

    fun antragSpeichern(
        id: Long?,
        von: LocalDate,
        bis: LocalDate,
        typ: UrlaubsTyp,
        nachricht: String,
        status: AntragStatus,
        onFertig: () -> Unit
    ) {
        val p = profil ?: return
        aktion {
            val tage = Urlaubsrechner.urlaubstage(von, bis, kontext(p))
            val o = JSONObject()
                .put("von", von.toString())
                .put("bis", bis.toString())
                .put("typ", typ.name)
                .put("tage", tage)
                .put("nachricht", nachricht.trim())
                .put("status", status.name)
            if (id == null) {
                io { api.einfuegen("antraege", o) }
            } else {
                val r = io { api.aendern("antraege?id=eq.$id", o) }
                if (r.length() == 0) throw ApiFehler("Der Antrag konnte nicht geändert werden.")
            }
            laden()
            meldung = if (status == AntragStatus.BEANTRAGT) "Antrag eingereicht." else "Entwurf gespeichert."
            onFertig()
        }
    }

    fun statusSetzen(a: Antrag, neu: AntragStatus) {
        aktion {
            val r = io { api.aendern("antraege?id=eq.${a.id}", JSONObject().put("status", neu.name)) }
            if (r.length() == 0) throw ApiFehler("Status konnte nicht geändert werden.")
            laden()
            meldung = "Status: ${neu.anzeige}"
        }
    }

    fun antragLoeschen(a: Antrag) {
        aktion {
            io { api.loeschen("antraege?id=eq.${a.id}") }
            laden()
            meldung = "Entwurf gelöscht."
        }
    }

    /** Nur Admin: genehmigen, ablehnen oder stornieren. */
    fun entscheiden(a: Antrag, neu: AntragStatus, bemerkung: String) {
        aktion {
            val o = JSONObject().put("status", neu.name).put("bemerkung_admin", bemerkung.trim())
            val r = io { api.aendern("antraege?id=eq.${a.id}", o) }
            if (r.length() == 0) throw ApiFehler("Antrag wurde nicht geändert (keine Berechtigung?).")
            laden()
            meldung = "Antrag: ${neu.anzeige}"
        }
    }

    // ------------------------------------------------------------ Admin

    fun freigeben(p: Profil, onCode: (String) -> Unit) {
        aktion {
            val code = io { api.rpc("freigeben", JSONObject().put("ziel", p.id)) }.trim('"')
            laden()
            onCode(code)
        }
    }

    fun profilSpeichern(id: String, o: JSONObject) {
        aktion {
            val r = io { api.aendern("profile?id=eq.$id", o) }
            if (r.length() == 0) throw ApiFehler("Profil wurde nicht geändert (keine Berechtigung?).")
            laden()
            meldung = "Gespeichert."
        }
    }

    fun einstellungenSpeichern(land: Bundesland, maxAbwesend: Int) {
        aktion {
            val o = JSONObject().put("bundesland", land.kuerzel).put("max_abwesend", maxAbwesend.coerceAtLeast(1))
            val r = io { api.aendern("einstellungen?id=eq.1", o) }
            if (r.length() == 0) throw ApiFehler("Einstellungen wurden nicht gespeichert.")
            laden()
            meldung = "Einstellungen gespeichert."
        }
    }

    fun sperreHinzufuegen(von: LocalDate, bis: LocalDate, bezeichnung: String) {
        aktion {
            val o = JSONObject().put("von", von.toString()).put("bis", bis.toString()).put("bezeichnung", bezeichnung.trim())
            io { api.einfuegen("sperren", o) }
            laden()
            meldung = "Sperre hinzugefügt."
        }
    }

    fun sperreLoeschen(s: Sperre) {
        aktion {
            io { api.loeschen("sperren?id=eq.${s.id}") }
            laden()
            meldung = "Sperre gelöscht."
        }
    }

    /** Nur Admin: alle Daten als JSON-Datei sichern. */
    fun backupErstellen(onDatei: (File) -> Unit) {
        aktion {
            val inhalt = io {
                JSONObject()
                    .put("erstellt", LocalDateTime.now().toString())
                    .put("profile", api.liste("profile?select=*"))
                    .put("antraege", api.liste("antraege?select=*"))
                    .put("sperren", api.liste("sperren?select=*"))
                    .put("einstellungen", api.liste("einstellungen?select=*"))
                    .toString(2)
            }
            val ordner = File(getApplication<Application>().cacheDir, "export").apply { mkdirs() }
            val datei = File(ordner, "Urlaubsplaner_Backup_${LocalDate.now()}.json")
            io { datei.writeText(inhalt) }
            onDatei(datei)
        }
    }
}

