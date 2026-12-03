package de.urlaubsplaner.app.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.urlaubsplaner.app.data.Api
import de.urlaubsplaner.app.data.ApiFehler
import de.urlaubsplaner.app.data.Bilder
import de.urlaubsplaner.app.domain.Abwesenheit
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Bilanz
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Einstellungen
import de.urlaubsplaner.app.domain.Gruppe
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.RechnerKontext
import de.urlaubsplaner.app.domain.Regeln
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.export.Ics
import de.urlaubsplaner.app.export.Xlsx
import de.urlaubsplaner.app.notify.Push
import de.urlaubsplaner.app.domain.Sperre
import de.urlaubsplaner.app.domain.TeamMitglied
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
import java.util.UUID

enum class Phase { LADEN, LOGIN, BEITRETEN, DEAKTIVIERT, APP }

class AppVM(app: Application) : AndroidViewModel(app) {

    private val api = Api(app)

    var phase by mutableStateOf(Phase.LADEN)
        private set
    var laedt by mutableStateOf(false)
        private set
    var meldung by mutableStateOf<String?>(null)

    // ---- eigene Daten
    var profil by mutableStateOf<Profil?>(null)
        private set
    var antraege by mutableStateOf<List<Antrag>>(emptyList())
        private set
    var meineKrank by mutableStateOf<List<Krankmeldung>>(emptyList())
        private set
    var abwesenheiten by mutableStateOf<List<Abwesenheit>>(emptyList())
        private set
    var sperren by mutableStateOf<List<Sperre>>(emptyList())
        private set
    var einstellungen by mutableStateOf(Einstellungen())
        private set
    var gruppeInfo by mutableStateOf<Gruppe?>(null)
        private set
    var team by mutableStateOf<List<TeamMitglied>>(emptyList())
        private set

    // ---- Verwaltung (Chef: eigene Mitarbeiter, Admin: alle)
    var personen by mutableStateOf<List<Profil>>(emptyList())
        private set
    var verwalteteAntraege by mutableStateOf<List<Antrag>>(emptyList())
        private set
    var gruppen by mutableStateOf<List<Gruppe>>(emptyList())
        private set
    var krank by mutableStateOf<List<Krankmeldung>>(emptyList())
        private set
    var chefRegeln by mutableStateOf<Map<String, Regeln>>(emptyMap())
        private set

    var jahr by mutableStateOf(LocalDate.now().year)

    /** Geladene Fotos der Krankmeldungen (Pfad -> Bild). */
    val fotos = mutableStateMapOf<String, ImageBitmap>()
    private val fotoLaedt = mutableSetOf<String>()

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

    fun anmelden(email: String, passwort: String) {
        aktion {
            io { api.anmelden(email, passwort) }
            laden()
        }
    }

    fun registrieren(name: String, email: String, passwort: String, code: String) {
        aktion {
            val mitSitzung = io { api.registrieren(email, passwort, name, code) }
            if (mitSitzung) {
                laden()
                meldung = when {
                    profil?.istAdmin == true -> "Willkommen, Admin!"
                    profil?.istChef == true -> "Willkommen! Du bist als Chef registriert."
                    else -> "Willkommen im Team ${gruppeInfo?.name ?: ""}!"
                }
            } else {
                meldung = "Registriert. Bitte bestätige den Link in deiner E-Mail und melde dich dann an."
            }
        }
    }

    fun abmelden() {
        aktion {
            val token = Push.gespeicherterToken(getApplication<Application>())
            if (token != null) {
                try {
                    io { api.rpc("geraet_abmelden", JSONObject().put("token", token)) }
                } catch (_: Exception) {
                }
                Push.abgemeldet(getApplication<Application>())
            }
            io { api.abmelden() }
            profil = null
            antraege = emptyList()
            meineKrank = emptyList()
            abwesenheiten = emptyList()
            personen = emptyList()
            verwalteteAntraege = emptyList()
            gruppen = emptyList()
            krank = emptyList()
            gruppeInfo = null
            team = emptyList()
            fotos.clear()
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
        if (!p.istAktiv) {
            phase = Phase.DEAKTIVIERT
            return
        }
        if (p.rolle == "mitarbeiter" && p.gruppeId == null) {
            phase = Phase.BEITRETEN
            return
        }
        val e = io { api.liste("einstellungen?id=eq.1&select=*") }
        einstellungen = if (e.length() > 0) {
            val o = e.getJSONObject(0)
            Einstellungen(Bundesland.vonKuerzel(o.optString("bundesland")), o.optInt("max_abwesend", 2), Regeln.aus(o))
        } else {
            Einstellungen()
        }
        antraege = io { api.liste("antraege?user_id=eq.$uid&select=*&order=von.asc") }.alle { Antrag.aus(it) }
        meineKrank = io { api.liste("krankmeldungen?user_id=eq.$uid&select=*&order=von.desc") }.alle { Krankmeldung.aus(it) }
        abwesenheiten = io { api.liste("abwesenheiten?select=*&order=von.asc") }.alle { Abwesenheit.aus(it) }
        sperren = io { api.liste("sperren?select=*&order=von.asc") }.alle { Sperre.aus(it) }
        chefRegeln = io { api.liste("chef_regeln?select=*") }.alle { it.getString("chef_id") to Regeln.aus(it) }.toMap()

        if (p.rolle == "mitarbeiter") {
            gruppeInfo = io { api.liste("meine_gruppe_info?select=*") }.alle { Gruppe.aus(it) }.firstOrNull()
            team = io { api.liste("mein_team?select=*&order=name.asc") }.alle { TeamMitglied.aus(it) }
            personen = emptyList()
            verwalteteAntraege = emptyList()
            gruppen = emptyList()
            krank = emptyList()
        } else {
            gruppeInfo = null
            team = emptyList()
            personen = io { api.liste("profile?id=neq.$uid&select=*&order=name.asc") }.alle { Profil.aus(it) }
            verwalteteAntraege = io { api.liste("antraege?user_id=neq.$uid&select=*&order=von.asc") }.alle { Antrag.aus(it) }
            gruppen = io { api.liste("gruppen?select=*&order=name.asc") }.alle { Gruppe.aus(it) }
            krank = io { api.liste("krankmeldungen?user_id=neq.$uid&select=*&order=von.desc") }.alle { Krankmeldung.aus(it) }
        }
        phase = Phase.APP
        pushRegistrieren()
    }

    /** Meldet dieses Handy für Sofort-Benachrichtigungen an (nur wenn Firebase eingerichtet ist). */
    private fun pushRegistrieren() {
        viewModelScope.launch {
            try {
                val token = Push.token(getApplication<Application>()) ?: return@launch
                io { api.rpc("geraet_registrieren", JSONObject().put("token", token)) }
                Push.registriert(getApplication<Application>(), token)
            } catch (_: Exception) {
                // Ohne Push funktioniert die App trotzdem (Hintergrund-Prüfung)
            }
        }
    }

    fun codeEinloesen(code: String) {
        aktion {
            val roh = io { api.rpc("code_einloesen", JSONObject().put("code", code.trim())) }
            val antwort = roh.trim().trim('"')
            if (antwort.isEmpty()) {
                meldung = "Der Code ist falsch."
            } else {
                laden()
                meldung = if (antwort == "chef") "Du bist jetzt als Chef eingetragen." else "Willkommen im Team $antwort!"
            }
        }
    }

    // ------------------------------------------------------------ Hilfen für Berechnungen

    val ich: Profil? get() = profil

    fun kontext(p: Profil) = RechnerKontext(einstellungen.bundesland, p.arbeitsWochentage)

    fun profilVon(id: String): Profil? =
        if (id == profil?.id) profil else personen.firstOrNull { it.id == id }

    fun antraegeVon(p: Profil): List<Antrag> =
        if (p.id == profil?.id) antraege else verwalteteAntraege.filter { it.userId == p.id }

    fun krankVon(p: Profil): List<Krankmeldung> =
        if (p.id == profil?.id) meineKrank else krank.filter { it.userId == p.id }

    /** Regeln für Resturlaub: vom Chef der Person, sonst die allgemeinen vom Admin. */
    fun regelnFuer(p: Profil): Regeln = p.chefId?.let { chefRegeln[it] } ?: einstellungen.regeln

    fun konto(p: Profil, antraegeListe: List<Antrag> = antraegeVon(p)) = Urlaubsrechner.Konto(
        antraege = antraegeListe,
        k = kontext(p),
        anspruch = p.jahresurlaub,
        startUebertrag = p.uebertrag,
        startJahr = p.uebertragJahr,
        regeln = regelnFuer(p),
        krank = krankVon(p)
    )

    fun bilanz(p: Profil, j: Int): Bilanz = Urlaubsrechner.bilanz(j, konto(p))

    fun eigeneBilanz(j: Int): Bilanz? = profil?.let { bilanz(it, j) }

    fun tageFuer(a: Antrag): Double {
        val p = profilVon(a.userId) ?: return a.tage
        return Urlaubsrechner.antragTage(a, kontext(p))
    }

    fun krankTage(p: Profil, j: Int): Int {
        val k = kontext(p)
        return krankVon(p).sumOf { Urlaubsrechner.urlaubstageImJahr(it.von, it.bis, j, k) }
    }

    fun gruppeVon(p: Profil): Gruppe? {
        val gid = p.gruppeId ?: return null
        return gruppen.firstOrNull { it.id == gid } ?: gruppeInfo?.takeIf { it.id == gid }
    }

    fun gruppenVonChef(chefId: String): List<Gruppe> = gruppen.filter { it.chefId == chefId }

    fun mitglieder(g: Gruppe): List<Profil> = personen.filter { it.gruppeId == g.id && it.istAktiv }

    fun mitarbeiterVonChef(chefId: String): List<Profil> = personen.filter { it.chefId == chefId }

    fun chefs(): List<Profil> = personen.filter { it.rolle == "chef" }

    fun maxAbwesendFuer(p: Profil): Int = gruppeVon(p)?.maxAbwesend ?: einstellungen.maxAbwesend

    fun istKrankAm(p: Profil, tag: LocalDate): Boolean =
        krankVon(p).any { !tag.isBefore(it.von) && !tag.isAfter(it.bis) }

    fun istImUrlaubAm(p: Profil, tag: LocalDate): Boolean =
        antraegeVon(p).any { it.status == AntragStatus.GENEHMIGT && !tag.isBefore(it.von) && !tag.isAfter(it.bis) }

    /** Kollegen derselben Gruppe, die im Zeitraum Urlaub haben oder beantragt haben. */
    fun kollegenImZeitraum(p: Profil, von: LocalDate, bis: LocalDate): List<Abwesenheit> {
        val gid = p.gruppeId ?: return emptyList()
        return abwesenheiten.filter {
            it.userId != p.id && it.gruppeId == gid && Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis)
        }
    }

    /** Sperren, die für diese Person gelten (vom Admin oder von ihrem Chef). */
    fun sperrenFuer(p: Profil): List<Sperre> =
        sperren.filter { it.chefId == null || it.chefId == p.chefId || it.chefId == p.id }

    /** Alle Warnungen zu einem (geplanten) Antrag. Es wird nichts automatisch abgelehnt. */
    fun pruefen(
        p: Profil,
        ohneId: Long?,
        von: LocalDate,
        bis: LocalDate,
        typ: UrlaubsTyp,
        ersterHalb: Boolean = false,
        letzterHalb: Boolean = false
    ): List<String> {
        val k = kontext(p)
        val eigene = antraegeVon(p)
        val w = mutableListOf<String>()
        if (typ.zaehltGegenAnspruch) {
            for (j in von.year..bis.year) {
                val tageJ = Urlaubsrechner.antragTage(von, bis, ersterHalb, letzterHalb, k, j)
                if (tageJ == 0.0) continue
                val b = Urlaubsrechner.bilanz(j, konto(p, eigene), ohneId = ohneId)
                if (tageJ > b.verfuegbar) {
                    w += "Nicht genug Urlaubstage $j: benötigt ${tageJ.tage()}, verfügbar ${b.verfuegbar.tage()}."
                } else if (tageJ > b.nachOffenen) {
                    w += "Mit den offenen Anträgen reichen die Tage $j nicht: benötigt ${tageJ.tage()}, danach frei ${b.nachOffenen.tage()}."
                }
            }
        }
        eigene.filter {
            it.id != ohneId &&
                (it.status == AntragStatus.BEANTRAGT || it.status == AntragStatus.GENEHMIGT) &&
                Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis)
        }.forEach {
            w += "Überschneidet sich mit ${it.von.kurz()} – ${it.bis.kurz()} (${it.status.anzeige})."
        }
        sperrenFuer(p).filter { Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis) }.forEach {
            w += "Urlaubssperre: ${it.bezeichnung.ifBlank { "Sperre" }} (${it.von.kurz()} – ${it.bis.kurz()})."
        }
        val kollegen = kollegenImZeitraum(p, von, bis)
        if (kollegen.isNotEmpty()) {
            val spitze = Urlaubsrechner.maxGleichzeitig(von, bis, kollegen.map { it.von to it.bis }, k)
            val gesamt = spitze.anzahl + 1
            val max = maxAbwesendFuer(p)
            if (spitze.tag != null && gesamt > max) {
                w += "Besetzung: Am ${spitze.tag.kurz()} wären $gesamt Personen gleichzeitig weg (erlaubt: $max)."
            }
        }
        val kranke = krankVon(p).filter { Urlaubsrechner.ueberschneidet(it.von, it.bis, von, bis) }
        if (kranke.isNotEmpty()) w += "Im Zeitraum ist eine Krankmeldung eingetragen."
        return w
    }

    // ------------------------------------------------------------ Anträge

    fun antragSpeichern(
        fuer: Profil,
        id: Long?,
        von: LocalDate,
        bis: LocalDate,
        typ: UrlaubsTyp,
        nachricht: String,
        status: AntragStatus,
        ersterHalb: Boolean,
        letzterHalb: Boolean,
        onFertig: () -> Unit
    ) {
        aktion {
            val tage = Urlaubsrechner.antragTage(von, bis, ersterHalb, letzterHalb, kontext(fuer))
            val o = JSONObject()
                .put("von", von.toString())
                .put("bis", bis.toString())
                .put("typ", typ.name)
                .put("tage", tage)
                .put("erster_halb", ersterHalb)
                .put("letzter_halb", letzterHalb && von != bis)
                .put("nachricht", nachricht.trim())
                .put("status", status.name)
            if (id == null) {
                if (fuer.id != profil?.id) o.put("user_id", fuer.id)
                io { api.einfuegen("antraege", o) }
            } else {
                val r = io { api.aendern("antraege?id=eq.$id", o) }
                if (r.length() == 0) throw ApiFehler("Der Antrag konnte nicht geändert werden.")
            }
            laden()
            meldung = when (status) {
                AntragStatus.BEANTRAGT -> "Antrag eingereicht."
                AntragStatus.GENEHMIGT -> "Urlaub eingetragen."
                else -> "Entwurf gespeichert."
            }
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
            meldung = "Antrag gelöscht."
        }
    }

    /** Chef/Admin: genehmigen, ablehnen oder stornieren. */
    fun entscheiden(a: Antrag, neu: AntragStatus, bemerkung: String) {
        aktion {
            val o = JSONObject().put("status", neu.name).put("bemerkung_admin", bemerkung.trim())
            val r = io { api.aendern("antraege?id=eq.${a.id}", o) }
            if (r.length() == 0) throw ApiFehler("Antrag wurde nicht geändert (keine Berechtigung?).")
            laden()
            meldung = "Antrag: ${neu.anzeige}"
        }
    }

    // ------------------------------------------------------------ Gruppen

    fun gruppeSpeichern(
        id: Long?,
        name: String,
        beschreibung: String,
        farbe: String,
        emoji: String,
        maxAbwesend: Int,
        onFertig: () -> Unit
    ) {
        aktion {
            val o = JSONObject()
                .put("name", name.trim())
                .put("beschreibung", beschreibung.trim())
                .put("farbe", farbe)
                .put("emoji", emoji)
                .put("max_abwesend", maxAbwesend.coerceAtLeast(1))
            if (id == null) {
                o.put("chef_id", profil?.id ?: "")
                o.put("code", "NEU")
                io { api.einfuegen("gruppen", o) }
            } else {
                val r = io { api.aendern("gruppen?id=eq.$id", o) }
                if (r.length() == 0) throw ApiFehler("Gruppe wurde nicht gespeichert.")
            }
            laden()
            meldung = if (id == null) "Gruppe erstellt." else "Gruppe gespeichert."
            onFertig()
        }
    }

    fun gruppeLoeschen(g: Gruppe, onFertig: () -> Unit) {
        aktion {
            io { api.loeschen("gruppen?id=eq.${g.id}") }
            laden()
            meldung = "Gruppe gelöscht."
            onFertig()
        }
    }

    fun gruppeCodeNeu(g: Gruppe) {
        aktion {
            io { api.rpc("gruppe_code_neu", JSONObject().put("gid", g.id)) }
            laden()
            meldung = "Neuer Code erstellt. Der alte gilt nicht mehr."
        }
    }

    // ------------------------------------------------------------ Mitarbeiter

    fun personSpeichern(id: String, o: JSONObject) {
        aktion {
            val r = io { api.aendern("profile?id=eq.$id", o) }
            if (r.length() == 0) throw ApiFehler("Wurde nicht gespeichert (keine Berechtigung?).")
            laden()
            meldung = "Gespeichert."
        }
    }

    fun rauswerfen(p: Profil, onFertig: () -> Unit) {
        aktion {
            val o = JSONObject().put("gruppe_id", JSONObject.NULL).put("chef_id", JSONObject.NULL)
            val r = io { api.aendern("profile?id=eq.${p.id}", o) }
            if (r.length() == 0) throw ApiFehler("Konnte nicht entfernt werden.")
            laden()
            meldung = "${p.anzeigeName} wurde aus dem Team entfernt."
            onFertig()
        }
    }

    /** Nur Admin: Konto sperren oder wieder freigeben. */
    fun kontoAktiv(p: Profil, aktiv: Boolean) {
        personSpeichern(p.id, JSONObject().put("status", if (aktiv) "aktiv" else "deaktiviert"))
    }

    fun chefCodeAendern(neu: String) {
        aktion {
            io { api.rpc("chef_code_aendern", JSONObject().put("neu", neu)) }
            meldung = "Chef-Code geändert."
        }
    }

    /** Regeln für Resturlaub speichern: chefId = null -> allgemeine Regeln (nur Admin). */
    fun regelnSpeichern(chefId: String?, r: Regeln) {
        aktion {
            val o = JSONObject()
                .put("uebertrag_auto", r.uebertragAuto)
                .put("verfall_monat", r.verfallMonat)
                .put("verfall_tag", r.verfallTag)
                .put("max_uebertrag", r.maxUebertrag ?: JSONObject.NULL)
            if (chefId == null) {
                val e = io { api.aendern("einstellungen?id=eq.1", o) }
                if (e.length() == 0) throw ApiFehler("Regeln wurden nicht gespeichert.")
            } else {
                o.put("chef_id", chefId)
                io { api.upsert("chef_regeln", o) }
            }
            laden()
            meldung = "Regeln gespeichert."
        }
    }

    // ------------------------------------------------------------ Passwort vergessen

    fun passwortVergessen(email: String, onGesendet: () -> Unit) {
        aktion {
            io { api.passwortVergessen(email) }
            meldung = "Wenn die Adresse registriert ist, kommt gleich eine E-Mail mit Code."
            onGesendet()
        }
    }

    fun passwortZuruecksetzen(email: String, code: String, neu: String) {
        aktion {
            io { api.passwortZuruecksetzen(email, code, neu) }
            laden()
            meldung = "Passwort geändert. Du bist angemeldet."
        }
    }

    // ------------------------------------------------------------ Export

    /** Excel-Datei mit Urlaubskonten, Urlauben und Krankmeldungen der Personen für ein Jahr. */
    fun excelExport(leute: List<Profil>, j: Int, onDatei: (File) -> Unit) {
        aktion {
            val kopf = listOf(
                "Name", "E-Mail", "Gruppe", "Anspruch", "Resturlaub Vorjahr", "Verfallen", "Genommen",
                "Geplant", "Beantragt", "Verfügbar", "Krank (Arbeitstage)", "Krank im Urlaub gutgeschrieben"
            )
            val uebersicht = mutableListOf<List<Any?>>(kopf)
            val eintraege = mutableListOf<List<Any?>>(
                listOf("Name", "Art", "Von", "Bis", "Tage", "Status / Nachweis", "Notiz")
            )
            for (p in leute.sortedBy { it.anzeigeName.lowercase() }) {
                val b = bilanz(p, j)
                uebersicht += listOf(
                    p.anzeigeName, p.email, gruppeVon(p)?.name ?: "", b.anspruch, b.uebertrag, b.verfallen,
                    b.genommen, b.geplant, b.beantragt, b.verfuegbar, krankTage(p, j), b.krankGutgeschrieben
                )
                antraegeVon(p).filter { it.von.year == j || it.bis.year == j }.sortedBy { it.von }.forEach { a ->
                    eintraege += listOf(
                        p.anzeigeName, a.typ.anzeige, a.von.kurz(), a.bis.kurz(), tageFuer(a), a.status.anzeige, a.nachricht
                    )
                }
                krankVon(p).filter { it.von.year == j || it.bis.year == j }.sortedBy { it.von }.forEach { k ->
                    eintraege += listOf(
                        p.anzeigeName, "Krank", k.von.kurz(), k.bis.kurz(),
                        Urlaubsrechner.urlaubstage(k.von, k.bis, kontext(p)),
                        when {
                            k.fotoPfad.isNotBlank() -> "Nachweis (Foto)"
                            k.nachweis -> "Nachweis liegt vor"
                            else -> "Kein Nachweis"
                        },
                        k.notiz
                    )
                }
            }
            val ordner = File(getApplication<Application>().cacheDir, "export").apply { mkdirs() }
            val datei = File(ordner, "Urlaub_und_Krank_$j.xlsx")
            io {
                Xlsx.schreiben(
                    datei,
                    listOf(Xlsx.Blatt("Übersicht $j", uebersicht), Xlsx.Blatt("Einträge $j", eintraege))
                )
            }
            onDatei(datei)
        }
    }

    /** Kalenderdatei (.ics) mit allen genehmigten Urlauben, inklusive Erinnerung am Vortag. */
    fun kalenderExport(onDatei: (File) -> Unit) {
        aktion {
            val genehmigt = antraege.filter { it.status == AntragStatus.GENEHMIGT }
            if (genehmigt.isEmpty()) throw ApiFehler("Noch kein genehmigter Urlaub vorhanden.")
            val ordner = File(getApplication<Application>().cacheDir, "export").apply { mkdirs() }
            val datei = File(ordner, "Mein_Urlaub.ics")
            io { datei.writeText(Ics.erstellen(genehmigt)) }
            onDatei(datei)
        }
    }

    fun einstellungenSpeichern(land: Bundesland) {
        aktion {
            val r = io { api.aendern("einstellungen?id=eq.1", JSONObject().put("bundesland", land.kuerzel)) }
            if (r.length() == 0) throw ApiFehler("Einstellungen wurden nicht gespeichert.")
            laden()
            meldung = "Einstellungen gespeichert."
        }
    }

    fun sperreHinzufuegen(von: LocalDate, bis: LocalDate, bezeichnung: String, chefId: String?) {
        aktion {
            val o = JSONObject().put("von", von.toString()).put("bis", bis.toString()).put("bezeichnung", bezeichnung.trim())
            if (chefId != null) o.put("chef_id", chefId)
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

    // ------------------------------------------------------------ Krankmeldungen

    fun krankSpeichern(
        p: Profil,
        vorhanden: Krankmeldung?,
        von: LocalDate,
        bis: LocalDate,
        notiz: String,
        nachweis: Boolean,
        neuesFoto: Uri?,
        fotoEntfernen: Boolean,
        onFertig: () -> Unit
    ) {
        aktion {
            val alt = vorhanden?.fotoPfad.orEmpty()
            var pfad = if (fotoEntfernen) "" else alt
            if (neuesFoto != null) {
                val daten = io { Bilder.alsJpeg(getApplication<Application>(), neuesFoto) }
                val neu = "${p.id}/${UUID.randomUUID()}.jpg"
                io { api.fotoHochladen(neu, daten) }
                pfad = neu
            }
            val o = JSONObject()
                .put("von", von.toString())
                .put("bis", bis.toString())
                .put("notiz", notiz.trim())
                .put("nachweis", nachweis || pfad.isNotBlank())
                .put("foto_pfad", pfad)
            if (vorhanden == null) {
                o.put("user_id", p.id)
                io { api.einfuegen("krankmeldungen", o) }
            } else {
                val r = io { api.aendern("krankmeldungen?id=eq.${vorhanden.id}", o) }
                if (r.length() == 0) throw ApiFehler("Krankmeldung wurde nicht gespeichert.")
            }
            if (alt.isNotBlank() && alt != pfad) {
                try {
                    io { api.fotoLoeschen(alt) }
                } catch (_: Exception) {
                }
                fotos.remove(alt)
            }
            laden()
            meldung = "Krankmeldung gespeichert."
            onFertig()
        }
    }

    fun krankLoeschen(k: Krankmeldung, onFertig: () -> Unit) {
        aktion {
            io { api.loeschen("krankmeldungen?id=eq.${k.id}") }
            if (k.fotoPfad.isNotBlank()) {
                try {
                    io { api.fotoLoeschen(k.fotoPfad) }
                } catch (_: Exception) {
                }
                fotos.remove(k.fotoPfad)
            }
            laden()
            meldung = "Krankmeldung gelöscht."
            onFertig()
        }
    }

    fun fotoLaden(pfad: String) {
        if (pfad.isBlank() || fotos.containsKey(pfad) || !fotoLaedt.add(pfad)) return
        viewModelScope.launch {
            try {
                val daten = io { api.fotoLaden(pfad) }
                val bmp = io { BitmapFactory.decodeByteArray(daten, 0, daten.size) }
                    ?: throw ApiFehler("Foto ist beschädigt.")
                fotos[pfad] = bmp.asImageBitmap()
            } catch (e: Exception) {
                meldung = "Foto konnte nicht geladen werden: ${e.message}"
            } finally {
                fotoLaedt.remove(pfad)
            }
        }
    }

    // ------------------------------------------------------------ Backup (Admin)

    fun backupErstellen(onDatei: (File) -> Unit) {
        aktion {
            val inhalt = io {
                JSONObject()
                    .put("erstellt", LocalDateTime.now().toString())
                    .put("profile", api.liste("profile?select=*"))
                    .put("gruppen", api.liste("gruppen?select=*"))
                    .put("antraege", api.liste("antraege?select=*"))
                    .put("krankmeldungen", api.liste("krankmeldungen?select=*"))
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


