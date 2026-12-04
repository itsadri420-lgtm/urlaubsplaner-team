package de.urlaubsplaner.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Gruppe
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import java.time.LocalDate

// ------------------------------------------------------------ Sicht der Mitarbeiter

@Composable
fun TeamMitarbeiterBereich(vm: AppVM) {
    val g = vm.gruppeInfo
    val p = vm.profil ?: return
    val heute = LocalDate.now()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Erscheinen(0) {
                val farbe = farbeAus(g?.farbe ?: "#2F6BFF")
                Karte(akzent = farbe) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(g?.name ?: "Team", farbe, 64.dp, g?.emoji)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(g?.name ?: "Mein Team", style = MaterialTheme.typography.headlineSmall)
                            Text("${vm.team.size} Mitglieder", color = Marke.TextLeise)
                        }
                    }
                    if (!g?.beschreibung.isNullOrBlank()) Text(g?.beschreibung ?: "", color = Marke.TextLeise)
                }
            }
        }
        item { Abschnitt("Mitglieder") }
        itemsIndexed(vm.team, key = { _, m -> m.id }) { idx, m ->
            Erscheinen(idx + 1) {
                val weg = vm.abwesenheiten.firstOrNull {
                    it.userId == m.id && it.status == AntragStatus.GENEHMIGT && !heute.isBefore(it.von) && !heute.isAfter(it.bis)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Avatar(m.name)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(m.name + if (m.id == p.id) " (du)" else "", fontWeight = FontWeight.SemiBold)
                        Text(if (m.rolle == "chef") "Chef" else "Mitarbeiter", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                    }
                    if (m.rolle == "chef") Plakette("Chef", Marke.Gelb)
                    if (weg != null) Plakette("Urlaub", Marke.Gruen)
                }
            }
        }
    }
}

// ------------------------------------------------------------ Sicht des Chefs (auch für den Admin)

@Composable
fun TeamChefBereich(vm: AppVM, chefId: String, navi: Navi, modifier: Modifier = Modifier) {
    var reiter by rememberSaveable { mutableStateOf(0) }
    val leute = vm.mitarbeiterVonChef(chefId)
    val offen = vm.verwalteteAntraege.filter { a -> a.status == AntragStatus.BEANTRAGT && leute.any { it.id == a.userId } }
    Column(modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = reiter, containerColor = Color.Transparent, edgePadding = 12.dp) {
            listOf("Gruppen", "Anfragen" + if (offen.isNotEmpty()) " (${offen.size})" else "", "Plan", "Krank", "Regeln", "Sperren")
                .forEachIndexed { i, t -> Tab(selected = reiter == i, onClick = { reiter = i }, text = { Text(t) }) }
        }
        when (reiter) {
            0 -> GruppenListe(vm, chefId, navi)
            1 -> AnfragenListe(vm, offen, navi)
            2 -> TeamPlan(vm, leute.filter { it.istAktiv })
            3 -> KrankListe(vm, leute, navi)
            4 -> RegelnBereich(vm, chefId, leute.filter { it.istAktiv })
            else -> SperrenVerwaltung(vm, chefId)
        }
    }
}

@Composable
private fun GruppenListe(vm: AppVM, chefId: String, navi: Navi) {
    var neu by remember { mutableStateOf(false) }
    val gruppen = vm.gruppenVonChef(chefId)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (gruppen.isEmpty()) {
            item {
                Hinweis(
                    "Noch keine Gruppe. Erstelle eine Gruppe – die App erzeugt einen Code, " +
                        "mit dem sich deine Mitarbeiter registrieren."
                )
            }
        }
        itemsIndexed(gruppen, key = { _, g -> g.id }) { idx, g ->
            Erscheinen(idx) { GruppenZeile(vm, g) { navi.oeffnen(Ansicht.GruppeSeite(g.id)) } }
        }
        if (vm.profil?.id == chefId) {
            item {
                Button(
                    onClick = { neu = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Marke.Gelb, contentColor = Marke.Navy),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Text("Neue Gruppe", Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (neu) GruppeDialog(vm, null, onClose = { neu = false })
}

@Composable
fun GruppenZeile(vm: AppVM, g: Gruppe, onClick: () -> Unit) {
    val farbe = farbeAus(g.farbe)
    val mitglieder = vm.mitglieder(g)
    val heute = LocalDate.now()
    val weg = mitglieder.count { vm.istImUrlaubAm(it, heute) || vm.istKrankAm(it, heute) }
    Karte(onClick = onClick, akzent = farbe) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(g.name, farbe, 52.dp, g.emoji)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${mitglieder.size} Mitglieder" + if (weg > 0) " · $weg heute weg" else "",
                    color = Marke.TextLeise, style = MaterialTheme.typography.bodySmall
                )
            }
            Plakette(g.codeAnzeige, Marke.Gelb)
        }
    }
}

@Composable
private fun AnfragenListe(vm: AppVM, offen: List<Antrag>, navi: Navi) {
    var entscheidung by remember { mutableStateOf<Pair<Antrag, AntragStatus>?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (offen.isEmpty()) item { Hinweis("Keine offenen Anträge. Alles erledigt!") }
        itemsIndexed(offen.sortedBy { it.von }, key = { _, a -> a.id }) { idx, a ->
            val ap = vm.profilVon(a.userId)
            Erscheinen(idx) {
                AntragKarte(
                    a, ap?.anzeigeName ?: "Unbekannt", vm.tageFuer(a),
                    zusatz = {
                        if (ap != null) {
                            val b = vm.bilanz(ap, a.von.year)
                            Text(
                                "Konto ${a.von.year}: ${b.verfuegbar.tage()} frei · ${b.beantragt.tage()} beantragt",
                                style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                            )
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
fun TextButton2(text: String, farbe: Color = Marke.BlauHell, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(text, color = farbe) }
}

@Composable
private fun KrankListe(vm: AppVM, leute: List<Profil>, navi: Navi) {
    var waehlen by remember { mutableStateOf(false) }
    var neuFuer by remember { mutableStateOf<Profil?>(null) }
    var detail by remember { mutableStateOf<Krankmeldung?>(null) }
    val liste = vm.krank.filter { k -> leute.any { it.id == k.userId } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(
                onClick = { waehlen = true },
                enabled = leute.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Marke.Rot),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, null)
                Text("Krankmeldung eintragen", Modifier.padding(start = 8.dp))
            }
        }
        if (liste.isEmpty()) item { Hinweis("Keine Krankmeldungen eingetragen.") }
        itemsIndexed(liste, key = { _, k -> k.id }) { idx, k ->
            val person = vm.profilVon(k.userId)
            Erscheinen(idx) { KrankZeile(vm, k, person?.anzeigeName) { detail = k } }
        }
    }
    if (waehlen) {
        PersonWaehlenDialog(leute, onWahl = { neuFuer = it; waehlen = false }, onClose = { waehlen = false })
    }
    val nf = neuFuer
    if (nf != null) KrankDialog(vm, nf, null, onClose = { neuFuer = null })
    val d = detail
    if (d != null) KrankDetailDialog(vm, d, onClose = { detail = null })
}

@Composable
fun KrankZeile(vm: AppVM, k: Krankmeldung, name: String?, onClick: () -> Unit) {
    val p = vm.profilVon(k.userId)
    val tage = if (p != null) Urlaubsrechner.urlaubstage(k.von, k.bis, vm.kontext(p)) else 0
    Karte(onClick = onClick, akzent = Marke.Rot) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (name != null) Avatar(name, groesse = 38.dp)
            Column(Modifier.padding(start = if (name != null) 12.dp else 0.dp).weight(1f)) {
                if (name != null) Text(name, style = MaterialTheme.typography.titleMedium)
                Text(zeitraum(k.von, k.bis), style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                Text("$tage Arbeitstage", style = MaterialTheme.typography.bodySmall, color = Marke.Rot)
            }
            if (k.fotoPfad.isNotBlank()) {
                Plakette("📷 Foto", Marke.Gruen)
            } else if (k.nachweis) {
                Plakette("Nachweis ✓", Marke.Gruen)
            } else {
                Plakette("Kein Nachweis", Marke.Orange)
            }
        }
    }
}

@Composable
fun PersonWaehlenDialog(leute: List<Profil>, onWahl: (Profil) -> Unit, onClose: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Für wen?") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                leute.forEach { p ->
                    Karte(onClick = { onWahl(p) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(p.anzeigeName, groesse = 32.dp)
                            Text(p.anzeigeName, Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton2("Abbrechen", onClick = onClose) }
    )
}

// ------------------------------------------------------------ Sperren

/** Sperren verwalten: Chef seine eigenen, Admin die für alle (chefId = null). */
@Composable
fun SperrenVerwaltung(vm: AppVM, chefId: String?) {
    var sVon by remember { mutableStateOf<LocalDate?>(null) }
    var sBis by remember { mutableStateOf<LocalDate?>(null) }
    var sName by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf(0) }
    val darf = vm.profil?.istAdmin == true || vm.profil?.id == chefId
    val liste = vm.sperren.filter { it.chefId == chefId }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Karte(akzent = Marke.Orange) {
                Abschnitt(if (chefId == null) "Sperren für alle" else "Urlaubssperren im Team")
                if (liste.isEmpty()) Text("Keine Sperren eingetragen.", color = Marke.TextLeise)
                liste.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.bezeichnung.ifBlank { "Sperre" }, fontWeight = FontWeight.SemiBold)
                            Text("${s.von.kurz()} – ${s.bis.kurz()}", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                        }
                        if (darf) IconButton(onClick = { vm.sperreLoeschen(s) }) { Icon(Icons.Default.Delete, "Löschen") }
                    }
                }
                if (darf) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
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
                                    vm.sperreHinzufuegen(v, b, sName, chefId)
                                    sVon = null
                                    sBis = null
                                    sName = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sperre hinzufügen") }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }

    if (dialog == 1) DatumDialog(sVon, { sVon = it; if (sBis == null) sBis = it; dialog = 0 }, { dialog = 0 })
    if (dialog == 2) DatumDialog(sBis ?: sVon, { sBis = it; dialog = 0 }, { dialog = 0 })
}


