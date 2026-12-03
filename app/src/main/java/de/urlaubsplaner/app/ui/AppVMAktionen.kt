package de.urlaubsplaner.app.ui

import android.app.Application
import android.net.Uri
import de.urlaubsplaner.app.data.ApiFehler
import de.urlaubsplaner.app.data.Bilder
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Regeln
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.export.Ics
import de.urlaubsplaner.app.export.Xlsx
import de.urlaubsplaner.app.domain.AntragStatus
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

// Weitere Aktionen des AppVM: Regeln, Passwort, Export, Krankmeldungen, Backup.

/** Regeln für Resturlaub speichern: chefId = null -> allgemeine Regeln (nur Admin). */
fun AppVM.regelnSpeichern(chefId: String?, r: Regeln) {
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

fun AppVM.passwortVergessen(email: String, onGesendet: () -> Unit) {
    aktion {
        io { api.passwortVergessen(email) }
        meldung = "Wenn die Adresse registriert ist, kommt gleich eine E-Mail mit Code."
        onGesendet()
    }
}

fun AppVM.passwortZuruecksetzen(email: String, code: String, neu: String) {
    aktion {
        io { api.passwortZuruecksetzen(email, code, neu) }
        laden()
        meldung = "Passwort geändert. Du bist angemeldet."
    }
}

// ------------------------------------------------------------ Export

/** Excel-Datei mit Urlaubskonten, Urlauben und Krankmeldungen der Personen für ein Jahr. */
fun AppVM.excelExport(leute: List<Profil>, j: Int, onDatei: (File) -> Unit) {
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
fun AppVM.kalenderExport(onDatei: (File) -> Unit) {
    aktion {
        val genehmigt = antraege.filter { it.status == AntragStatus.GENEHMIGT }
        if (genehmigt.isEmpty()) throw ApiFehler("Noch kein genehmigter Urlaub vorhanden.")
        val ordner = File(getApplication<Application>().cacheDir, "export").apply { mkdirs() }
        val datei = File(ordner, "Mein_Urlaub.ics")
        io { datei.writeText(Ics.erstellen(genehmigt)) }
        onDatei(datei)
    }
}


// ------------------------------------------------------------ Krankmeldungen

fun AppVM.krankSpeichern(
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

fun AppVM.krankLoeschen(k: Krankmeldung, onFertig: () -> Unit) {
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


// ------------------------------------------------------------ Backup (Admin)

fun AppVM.backupErstellen(onDatei: (File) -> Unit) {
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

