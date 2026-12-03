package de.urlaubsplaner.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Profil
import org.json.JSONObject
import java.time.LocalDate

@Composable
fun AdminBereich(vm: AppVM, onPdf: (Antrag) -> Unit) {
    var reiter by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = reiter) {
            listOf("Anträge", "Mitarbeiter", "Einstellungen").forEachIndexed { i, t ->
                Tab(selected = reiter == i, onClick = { reiter = i }, text = { Text(t) })
            }
        }
        when (reiter) {
            0 -> AdminAntraege(vm, onPdf)
            1 -> AdminMitarbeiter(vm)
            else -> AdminEinstellungen(vm)
        }
    }
}

// ------------------------------------------------------------ Anträge

@Composable
private fun AdminAntraege(vm: AppVM, onPdf: (Antrag) -> Unit) {
    var entscheidung by remember { mutableStateOf<Pair<Antrag, AntragStatus>?>(null) }
    val heute = LocalDate.now()
    val offen = vm.alleAntraege.filter { it.status == AntragStatus.BEANTRAGT }.sortedBy { it.von }
    val kommend = vm.alleAntraege
        .filter { it.status == AntragStatus.GENEHMIGT && !it.bis.isBefore(heute) }
        .sortedBy { it.von }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Offene Anträge (${offen.size})", style = MaterialTheme.typography.titleLarge) }
        if (offen.isEmpty()) item { Text("Keine offenen Anträge.") }
        items(offen, key = { "o" + it.id }) { a ->
            val ap = vm.profilVon(a.userId)
            AntragKarte(
                a, ap?.anzeigeName ?: "Unbekannt", vm.tageFuer(a),
                zusatz = {
                    if (ap != null) {
                        val b = vm.bilanzFuer(ap, a.von.year)
                        Text(
                            "Konto ${a.von.year}: ${b.verfuegbar} Tage verfügbar, ${b.beantragt} beantragt",
                            style = MaterialTheme.typography.bodySmall
                        )
                        vm.pruefen(ap, a.id, a.von, a.bis, a.typ, vm.alleAntraege.filter { it.userId == ap.id })
                            .forEach { Warnung(it) }
                    }
                }
            ) {
                TextButton(onClick = { onPdf(a) }) { Text("PDF") }
                TextButton(onClick = { entscheidung = a to AntragStatus.ABGELEHNT }) { Text("Ablehnen") }
                Button(onClick = { entscheidung = a to AntragStatus.GENEHMIGT }) { Text("Genehmigen") }
            }
        }
        item { Text("Genehmigt, kommend (${kommend.size})", style = MaterialTheme.typography.titleLarge) }
        if (kommend.isEmpty()) item { Text("Keine.") }
        items(kommend, key = { "g" + it.id }) { a ->
            AntragKarte(a, vm.profilVon(a.userId)?.anzeigeName ?: "Unbekannt", vm.tageFuer(a)) {
                TextButton(onClick = { onPdf(a) }) { Text("PDF") }
                TextButton(onClick = { entscheidung = a to AntragStatus.ZURUECKGEZOGEN }) { Text("Stornieren") }
            }
        }
    }

    val e = entscheidung
    if (e != null) EntscheidungDialog(vm, e.first, e.second, onClose = { entscheidung = null })
}

@Composable
private fun EntscheidungDialog(vm: AppVM, a: Antrag, neu: AntragStatus, onClose: () -> Unit) {
    val c = LocalContext.current
    val ap = vm.profilVon(a.userId)
    var bemerkung by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf(true) }
    val wort = when (neu) {
        AntragStatus.GENEHMIGT -> "genehmigt"
        AntragStatus.ABGELEHNT -> "abgelehnt"
        else -> "storniert"
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Antrag $wort?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${ap?.anzeigeName ?: ""}\n${zeitraum(a.von, a.bis)}")
                OutlinedTextField(
                    bemerkung, { bemerkung = it.take(300) },
                    label = { Text("Bemerkung (optional)") }, modifier = Modifier.fillMaxWidth()
                )
                if (ap != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mail, onCheckedChange = { mail = it })
                        Text("Mitarbeiter per E-Mail informieren")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.entscheiden(a, neu, bemerkung)
                if (mail && ap != null) {
                    mailSchreiben(
                        c, ap.email, "Dein Urlaubsantrag wurde $wort",
                        "Hallo ${ap.name},\n\ndein Urlaubsantrag für ${zeitraum(a.von, a.bis)} wurde $wort." +
                            (if (bemerkung.isNotBlank()) "\n\nBemerkung: ${bemerkung.trim()}" else "") +
                            "\n\nViele Grüße"
                    )
                }
                onClose()
            }) { Text("Bestätigen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}

// ------------------------------------------------------------ Mitarbeiter

@Composable
private fun AdminMitarbeiter(vm: AppVM) {
    val c = LocalContext.current
    var code by remember { mutableStateOf<Pair<Profil, String>?>(null) }
    var bearbeiten by remember { mutableStateOf<Profil?>(null) }
    val wartend = vm.alleProfile.filter { it.status == "wartend" || it.status == "freigegeben" }
    val aktiv = vm.alleProfile.filter { it.status == "aktiv" }
    val inaktiv = vm.alleProfile.filter { it.status == "deaktiviert" }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Warten auf Freigabe (${wartend.size})", style = MaterialTheme.typography.titleLarge) }
        if (wartend.isEmpty()) item { Text("Niemand wartet.") }
        items(wartend, key = { "w" + it.id }) { p ->
            Karte {
                Text(p.anzeigeName, style = MaterialTheme.typography.titleMedium)
                Text(p.email, style = MaterialTheme.typography.bodySmall)
                Text(if (p.status == "freigegeben") "Code erstellt, wartet auf Eingabe" else "Neu registriert")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.freigeben(p) { neu -> code = p to neu } }) {
                        Text(if (p.status == "freigegeben") "Neuer Code" else "Freigeben")
                    }
                    TextButton(onClick = {
                        vm.profilSpeichern(p.id, JSONObject().put("status", "deaktiviert"))
                    }) { Text("Ablehnen") }
                }
            }
        }
        item { Text("Mitarbeiter (${aktiv.size})", style = MaterialTheme.typography.titleLarge) }
        items(aktiv, key = { "a" + it.id }) { p ->
            val b = vm.bilanzFuer(p, vm.jahr)
            Karte(onClick = { bearbeiten = p }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.anzeigeName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (p.rolle == "admin") Text("Admin", color = MaterialTheme.colorScheme.primary)
                }
                Text(listOf(p.abteilung, p.email).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                Text("${vm.jahr}: ${b.verfuegbar} von ${b.gesamt} Tagen frei · ${b.genommen} genommen · ${b.beantragt} beantragt")
            }
        }
        if (inaktiv.isNotEmpty()) {
            item { Text("Deaktiviert (${inaktiv.size})", style = MaterialTheme.typography.titleLarge) }
            items(inaktiv, key = { "d" + it.id }) { p ->
                Karte(onClick = { bearbeiten = p }) {
                    Text(p.anzeigeName, style = MaterialTheme.typography.titleMedium)
                    Text(p.email, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { vm.backupErstellen { f -> dateiTeilen(c, f, "application/json", "Backup speichern") } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Backup aller Daten exportieren") }
        }
    }

    val cd = code
    if (cd != null) {
        val (p, wert) = cd
        AlertDialog(
            onDismissRequest = { code = null },
            title = { Text("Freischalt-Code für ${p.anzeigeName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(wert, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
                    Text("Schick diesen Code an ${p.email}. Er gilt 7 Tage, einmalig, mit höchstens 5 Versuchen.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { kopieren(c, wert) }) { Text("Kopieren") }
                        OutlinedButton(onClick = {
                            textTeilen(c, "Dein Freischalt-Code für den Urlaubsplaner: $wert")
                        }) { Text("Teilen") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    mailSchreiben(
                        c, p.email, "Dein Freischalt-Code für den Urlaubsplaner",
                        "Hallo ${p.name},\n\ndein Freischalt-Code lautet: $wert\n\n" +
                            "Öffne die App, melde dich an und gib den Code ein.\n\nViele Grüße"
                    )
                }) { Text("Per E-Mail") }
            },
            dismissButton = { TextButton(onClick = { code = null }) { Text("Fertig") } }
        )
    }
    val bp = bearbeiten
    if (bp != null) MitarbeiterDialog(vm, bp, onClose = { bearbeiten = null })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MitarbeiterDialog(vm: AppVM, p: Profil, onClose: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var abteilung by remember { mutableStateOf(p.abteilung) }
    var anspruch by remember { mutableStateOf(p.jahresurlaub.toString()) }
    var uebertrag by remember { mutableStateOf(p.uebertrag.toString()) }
    var uebertragJahr by remember { mutableStateOf(p.uebertragJahr.toString()) }
    var tage by remember { mutableStateOf(p.arbeitstage) }
    var admin by remember { mutableStateOf(p.rolle == "admin") }
    var aktiv by remember { mutableStateOf(p.status == "aktiv") }
    val ichSelbst = p.id == vm.profil?.id
    val zahl = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Mitarbeiter bearbeiten") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(p.email, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(abteilung, { abteilung = it }, label = { Text("Abteilung / Team") }, singleLine = true)
                OutlinedTextField(
                    anspruch, { anspruch = it.filter(Char::isDigit).take(3) },
                    label = { Text("Urlaubstage pro Jahr") }, singleLine = true, keyboardOptions = zahl
                )
                OutlinedTextField(
                    uebertrag, { uebertrag = it.filter(Char::isDigit).take(3) },
                    label = { Text("Resturlaub aus Vorjahr") }, singleLine = true, keyboardOptions = zahl
                )
                OutlinedTextField(
                    uebertragJahr, { uebertragJahr = it.filter(Char::isDigit).take(4) },
                    label = { Text("Resturlaub gilt für Jahr") }, singleLine = true, keyboardOptions = zahl
                )
                Text("Arbeitstage", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    WOCHENTAGE.forEachIndexed { i, t ->
                        val nr = i + 1
                        FilterChip(
                            selected = nr in tage,
                            onClick = { tage = if (nr in tage) tage - nr else tage + nr },
                            label = { Text(t) }
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = admin, onCheckedChange = { admin = it }, enabled = !ichSelbst)
                    Text("Admin-Rechte", Modifier.weight(1f).padding(start = 8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = aktiv, onCheckedChange = { aktiv = it }, enabled = !ichSelbst)
                    Text("Konto aktiv", Modifier.weight(1f).padding(start = 8.dp))
                }
                if (ichSelbst) Text("Deine eigene Rolle und deinen Status kannst du nicht ändern.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val a = anspruch.toIntOrNull()
                val u = uebertrag.toIntOrNull()
                val uj = uebertragJahr.toIntOrNull()
                if (a == null || a > 366 || u == null || uj == null || uj < 2000) {
                    vm.meldung = "Bitte gültige Zahlen eingeben."
                } else if (tage.isEmpty()) {
                    vm.meldung = "Bitte mindestens einen Arbeitstag wählen."
                } else {
                    vm.profilSpeichern(
                        p.id,
                        JSONObject()
                            .put("name", name.trim())
                            .put("abteilung", abteilung.trim())
                            .put("jahresurlaub", a)
                            .put("uebertrag", u)
                            .put("uebertrag_jahr", uj)
                            .put("arbeitstage", tage.sorted().joinToString(","))
                            .put("rolle", if (admin) "admin" else "mitarbeiter")
                            .put("status", if (aktiv) "aktiv" else "deaktiviert")
                    )
                    onClose()
                }
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}


// ------------------------------------------------------------ Einstellungen

@Composable
private fun AdminEinstellungen(vm: AppVM) {
    var land by remember(vm.einstellungen) { mutableStateOf(vm.einstellungen.bundesland) }
    var max by remember(vm.einstellungen) { mutableStateOf(vm.einstellungen.maxAbwesend.toString()) }
    var sVon by remember { mutableStateOf<LocalDate?>(null) }
    var sBis by remember { mutableStateOf<LocalDate?>(null) }
    var sName by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf(0) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Karte {
                Text("Allgemein", style = MaterialTheme.typography.titleMedium)
                Auswahl("Bundesland", land, Bundesland.values().toList(), { it.anzeige }) { land = it }
                OutlinedTextField(
                    max, { max = it.filter(Char::isDigit).take(3) },
                    label = { Text("Max. gleichzeitig abwesend") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Wird die Zahl überschritten, zeigt die App eine Warnung. Anträge werden nie automatisch abgelehnt.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = { vm.einstellungenSpeichern(land, max.toIntOrNull() ?: 1) }) { Text("Speichern") }
            }
        }
        item {
            Karte {
                Text("Urlaubssperren", style = MaterialTheme.typography.titleMedium)
                if (vm.sperren.isEmpty()) Text("Keine Sperren eingetragen.")
                vm.sperren.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.bezeichnung.ifBlank { "Sperre" }, fontWeight = FontWeight.SemiBold)
                            Text("${s.von.kurz()} – ${s.bis.kurz()}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { vm.sperreLoeschen(s) }) { Icon(Icons.Default.Delete, "Löschen") }
                    }
                }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dialog = 1 }, modifier = Modifier.weight(1f)) { Text(sVon?.kurz() ?: "Von") }
                    OutlinedButton(onClick = { dialog = 2 }, modifier = Modifier.weight(1f)) { Text(sBis?.kurz() ?: "Bis") }
                }
                OutlinedTextField(
                    sName, { sName = it.take(60) }, label = { Text("Bezeichnung (z. B. Ostern)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = sVon != null && sBis != null,
                    onClick = {
                        val v = sVon
                        val b = sBis
                        if (v != null && b != null) {
                            if (b.isBefore(v)) {
                                vm.meldung = "Das Ende liegt vor dem Beginn."
                            } else {
                                vm.sperreHinzufuegen(v, b, sName)
                                sVon = null
                                sBis = null
                                sName = ""
                            }
                        }
                    }
                ) { Text("Sperre hinzufügen") }
            }
        }
    }

    if (dialog == 1) DatumDialog(sVon, { sVon = it; if (sBis == null) sBis = it; dialog = 0 }, { dialog = 0 })
    if (dialog == 2) DatumDialog(sBis ?: sVon, { sBis = it; dialog = 0 }, { dialog = 0 })
}

