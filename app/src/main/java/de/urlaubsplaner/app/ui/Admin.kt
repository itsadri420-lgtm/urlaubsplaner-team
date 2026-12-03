package de.urlaubsplaner.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Bundesland
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke

@Composable
fun AdminBereich(vm: AppVM, navi: Navi) {
    var reiter by rememberSaveable { mutableStateOf(0) }
    val chefIds = vm.chefs().map { it.id }.toSet()
    val offen = vm.verwalteteAntraege.filter { it.status == AntragStatus.BEANTRAGT && it.userId in chefIds }
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = reiter, containerColor = Color.Transparent, edgePadding = 12.dp) {
            listOf("Chefs", "Anträge" + if (offen.isNotEmpty()) " (${offen.size})" else "", "Plan", "Regeln", "Sperren", "System")
                .forEachIndexed { i, t -> Tab(selected = reiter == i, onClick = { reiter = i }, text = { Text(t) }) }
        }
        when (reiter) {
            0 -> ChefListe(vm, navi)
            1 -> ChefAnfragen(vm, offen, navi)
            2 -> TeamPlan(vm, vm.personen.filter { it.istAktiv })
            3 -> RegelnBereich(vm, null, vm.chefs().filter { it.istAktiv })
            4 -> SperrenVerwaltung(vm, null)
            else -> SystemEinstellungen(vm)
        }
    }
}

@Composable
private fun ChefListe(vm: AppVM, navi: Navi) {
    val chefs = vm.chefs()
    val ohneTeam = vm.personen.filter { it.rolle == "mitarbeiter" && it.gruppeId == null }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Hinweis("Chefs registrieren sich mit dem Chef-Code. Tippe auf einen Chef, um sein Team zu sehen oder ihn zu sperren.")
        }
        if (chefs.isEmpty()) item { Text("Noch keine Chefs registriert.", color = Marke.TextLeise) }
        itemsIndexed(chefs, key = { _, p -> p.id }) { idx, chef ->
            Erscheinen(idx) { ChefZeile(vm, chef) { navi.oeffnen(Ansicht.Chef(chef.id)) } }
        }
        if (ohneTeam.isNotEmpty()) {
            item { Abschnitt("Ohne Team (${ohneTeam.size})") }
            itemsIndexed(ohneTeam, key = { _, p -> "o" + p.id }) { _, p ->
                Karte(onClick = { navi.oeffnen(Ansicht.Person(p.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.anzeigeName, groesse = 38.dp)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(p.anzeigeName)
                            Text(p.email, style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                        }
                        if (!p.istAktiv) Plakette("Gesperrt", Marke.Rot)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChefZeile(vm: AppVM, chef: Profil, onClick: () -> Unit) {
    val gruppen = vm.gruppenVonChef(chef.id)
    val leute = vm.mitarbeiterVonChef(chef.id)
    Karte(onClick = onClick, akzent = if (chef.istAktiv) Marke.Gelb else Marke.Rot) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(chef.anzeigeName, Marke.Gelb.copy(alpha = 0.85f), 48.dp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(chef.anzeigeName, style = MaterialTheme.typography.titleMedium)
                Text(chef.email, style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                Text("${gruppen.size} Gruppen · ${leute.size} Mitarbeiter", style = MaterialTheme.typography.bodySmall)
            }
            Plakette(if (chef.istAktiv) "Aktiv" else "Gesperrt", if (chef.istAktiv) Marke.Gruen else Marke.Rot)
        }
    }
}

@Composable
private fun ChefAnfragen(vm: AppVM, offen: List<Antrag>, navi: Navi) {
    var entscheidung by remember { mutableStateOf<Pair<Antrag, AntragStatus>?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Hinweis("Hier entscheidest du über die Urlaubsanträge der Chefs. Mitarbeiter-Anträge entscheidet ihr Chef.") }
        if (offen.isEmpty()) item { Text("Keine offenen Anträge.", color = Marke.TextLeise) }
        itemsIndexed(offen.sortedBy { it.von }, key = { _, a -> a.id }) { idx, a ->
            val ap = vm.profilVon(a.userId)
            Erscheinen(idx) {
                AntragKarte(
                    a, ap?.anzeigeName ?: "Unbekannt", vm.tageFuer(a),
                    zusatz = {
                        if (ap != null) {
                            val b = vm.bilanz(ap, a.von.year)
                            Text("Konto ${a.von.year}: ${b.verfuegbar.tage()} frei", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                            vm.pruefen(ap, a.id, a.von, a.bis, a.typ, a.ersterHalb, a.letzterHalb).forEach { Warnung(it) }
                        }
                    }
                ) {
                    TextButton2("PDF") { navi.pdf(a) }
                    TextButton2("Ablehnen", Marke.Rot) { entscheidung = a to AntragStatus.ABGELEHNT }
                    Button(
                        onClick = { entscheidung = a to AntragStatus.GENEHMIGT },
                        colors = ButtonDefaults.buttonColors(containerColor = Marke.Gruen)
                    ) { Text("Genehmigen") }
                }
            }
        }
    }
    val e = entscheidung
    if (e != null) EntscheidungDialog(vm, e.first, e.second, onClose = { entscheidung = null })
}

@Composable
private fun SystemEinstellungen(vm: AppVM) {
    val c = LocalContext.current
    var land by remember(vm.einstellungen) { mutableStateOf(vm.einstellungen.bundesland) }
    var neuerCode by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Karte {
                    Abschnitt("Feiertage")
                    Auswahl("Bundesland", land, Bundesland.values().toList(), { it.anzeige }) { land = it }
                    Button(onClick = { vm.einstellungenSpeichern(land) }) { Text("Speichern") }
                }
            }
            item {
                Karte(akzent = Marke.Gelb) {
                    Abschnitt("Chef-Code ändern")
                    Text(
                        "Der aktuelle Code ist verschlüsselt gespeichert und wird nirgends angezeigt. " +
                            "Bereits registrierte Chefs bleiben Chefs.",
                        style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                    )
                    OutlinedTextField(
                        neuerCode, { neuerCode = it.uppercase().take(20) },
                        label = { Text("Neuer Chef-Code") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = neuerCode.count { it.isLetterOrDigit() } >= 6,
                        onClick = {
                            vm.chefCodeAendern(neuerCode)
                            neuerCode = ""
                        }
                    ) { Text("Code ändern") }
                }
            }
            item {
                Karte {
                    Abschnitt("Datensicherung")
                    Text("Exportiert alle Daten (ohne Fotos) als JSON-Datei.", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                    OutlinedButton(
                        onClick = { vm.backupErstellen { f -> dateiTeilen(c, f, "application/json", "Backup speichern") } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Backup exportieren") }
                }
            }
    }
}

/** Admin-Ansicht eines Chefs: Konto sperren/freigeben und sein Team verwalten. */
@Composable
fun ChefScreen(vm: AppVM, id: String, navi: Navi) {
    val chef = vm.profilVon(id)
    if (chef == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Diesen Chef gibt es nicht mehr.")
            androidx.compose.material3.TextButton(onClick = navi.zurueck) { Text("Zurück") }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navi.zurueck) { Icon(Icons.Default.ArrowBack, "Zurück") }
            Avatar(chef.anzeigeName, Marke.Gelb.copy(alpha = 0.85f), 44.dp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(chef.anzeigeName, style = MaterialTheme.typography.titleMedium)
                Text(chef.email, style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
            }
        }
        Karte(Modifier.padding(horizontal = 16.dp), akzent = if (chef.istAktiv) Marke.Gruen else Marke.Rot) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (chef.istAktiv) "Konto aktiv" else "Konto gesperrt", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Ein gesperrter Chef kann sich nicht mehr anmelden. Sein Team bleibt erhalten.",
                        style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                    )
                }
                Switch(checked = chef.istAktiv, onCheckedChange = { vm.kontoAktiv(chef, it) })
            }
            androidx.compose.material3.TextButton(onClick = { navi.oeffnen(Ansicht.Person(chef.id)) }) {
                Text("Urlaubskonto des Chefs öffnen")
            }
        }
        Spacer(Modifier.height(8.dp))
        TeamChefBereich(vm, chef.id, navi, Modifier.weight(1f))
    }
}


