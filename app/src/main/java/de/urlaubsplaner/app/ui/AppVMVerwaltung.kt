package de.urlaubsplaner.app.ui

import de.urlaubsplaner.app.data.ApiFehler
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Gruppe
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Sperre
import org.json.JSONObject
import java.time.LocalDate

// Verwaltung durch Chef und Admin: Gruppen, Mitarbeiter, Einstellungen, Sperren.

// ------------------------------------------------------------ Gruppen

fun AppVM.gruppeSpeichern(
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

fun AppVM.gruppeLoeschen(g: Gruppe, onFertig: () -> Unit) {
    aktion {
        io { api.loeschen("gruppen?id=eq.${g.id}") }
        laden()
        meldung = "Gruppe gelöscht."
        onFertig()
    }
}

fun AppVM.gruppeCodeNeu(g: Gruppe) {
    aktion {
        io { api.rpc("gruppe_code_neu", JSONObject().put("gid", g.id)) }
        laden()
        meldung = "Neuer Code erstellt. Der alte gilt nicht mehr."
    }
}

// ------------------------------------------------------------ Mitarbeiter

fun AppVM.personSpeichern(id: String, o: JSONObject) {
    aktion {
        val r = io { api.aendern("profile?id=eq.$id", o) }
        if (r.length() == 0) throw ApiFehler("Wurde nicht gespeichert (keine Berechtigung?).")
        laden()
        meldung = "Gespeichert."
    }
}

fun AppVM.rauswerfen(p: Profil, onFertig: () -> Unit) {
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
fun AppVM.kontoAktiv(p: Profil, aktiv: Boolean) {
    personSpeichern(p.id, JSONObject().put("status", if (aktiv) "aktiv" else "deaktiviert"))
}

fun AppVM.chefCodeAendern(neu: String) {
    aktion {
        io { api.rpc("chef_code_aendern", JSONObject().put("neu", neu)) }
        meldung = "Chef-Code geändert."
    }
}

fun AppVM.einstellungenSpeichern(land: Bundesland) {
    aktion {
        val r = io { api.aendern("einstellungen?id=eq.1", JSONObject().put("bundesland", land.kuerzel)) }
        if (r.length() == 0) throw ApiFehler("Einstellungen wurden nicht gespeichert.")
        laden()
        meldung = "Einstellungen gespeichert."
    }
}

fun AppVM.sperreHinzufuegen(von: LocalDate, bis: LocalDate, bezeichnung: String, chefId: String?) {
    aktion {
        val o = JSONObject().put("von", von.toString()).put("bis", bis.toString()).put("bezeichnung", bezeichnung.trim())
        if (chefId != null) o.put("chef_id", chefId)
        io { api.einfuegen("sperren", o) }
        laden()
        meldung = "Sperre hinzugefügt."
    }
}

fun AppVM.sperreLoeschen(s: Sperre) {
    aktion {
        io { api.loeschen("sperren?id=eq.${s.id}") }
        laden()
        meldung = "Sperre gelöscht."
    }
}


