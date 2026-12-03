package de.urlaubsplaner.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.UrlaubsTyp
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.pdf.AntragPdf
import de.urlaubsplaner.app.pdf.PdfStil
import de.urlaubsplaner.app.ui.theme.Marke
import java.io.File

@Composable
fun AntragKarte(
    a: Antrag,
    name: String?,
    tage: Double,
    zusatz: @Composable ColumnScope.() -> Unit = {},
    aktionen: @Composable RowScope.() -> Unit
) {
    Karte(akzent = Color(a.status.farbe)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (name != null) {
                Avatar(name, groesse = 38.dp)
                Spacer(Modifier.padding(start = 10.dp))
            }
            Column(Modifier.weight(1f)) {
                if (name != null) Text(name, style = MaterialTheme.typography.titleMedium)
                Text(a.typ.anzeige, color = Marke.TextLeise, style = MaterialTheme.typography.bodySmall)
            }
            StatusChip(a.status)
        }
        Text(zeitraum(a.von, a.bis), style = MaterialTheme.typography.titleMedium)
        Text(
            "${tage.tage()} Urlaubstage" +
                (if (a.hatHalbtag) " · mit halbem Tag" else "") +
                if (!a.typ.zaehltGegenAnspruch) " · zählt nicht vom Anspruch" else "",
            color = Marke.Gelb
        )
        if (a.nachricht.isNotBlank()) Text("„${a.nachricht}“", fontStyle = FontStyle.Italic, color = Marke.TextLeise)
        if (a.bemerkungAdmin.isNotBlank()) Text("Bemerkung: ${a.bemerkungAdmin}")
        zusatz()
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            content = aktionen
        )
    }
}

@Composable
fun AntragsListe(vm: AppVM, navi: Navi) {
    val c = LocalContext.current
    var loeschen by remember { mutableStateOf<Antrag?>(null) }
    var zurueck by remember { mutableStateOf<Antrag?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { navi.oeffnen(Ansicht.Formular(null, null)) },
                containerColor = Marke.Gelb,
                contentColor = Marke.Navy,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Neuer Antrag", fontWeight = FontWeight.Bold) }
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Meine Anträge", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    if (vm.antraege.any { it.status == AntragStatus.GENEHMIGT }) {
                        TextButton(onClick = {
                            vm.kalenderExport { f -> dateiTeilen(c, f, "text/calendar", "Urlaube in Kalender übernehmen") }
                        }) { Text("📅 Alle in Kalender") }
                    }
                }
            }
            if (vm.antraege.isEmpty()) {
                item { Hinweis("Noch keine Anträge. Tippe unten auf „Neuer Antrag“.") }
            }
            itemsIndexed(vm.antraege.sortedByDescending { it.von }, key = { _, a -> a.id }) { idx, a ->
                Erscheinen(idx) {
                    AntragKarte(a, null, vm.tageFuer(a)) {
                        when (a.status) {
                            AntragStatus.ENTWURF -> {
                                TextButton(onClick = { loeschen = a }) { Text("Löschen") }
                                TextButton(onClick = { navi.oeffnen(Ansicht.Formular(a, null)) }) { Text("Bearbeiten") }
                                TextButton(onClick = { vm.statusSetzen(a, AntragStatus.BEANTRAGT) }) { Text("Beantragen") }
                            }
                            AntragStatus.BEANTRAGT -> {
                                TextButton(onClick = { zurueck = a }) { Text("Zurückziehen") }
                                TextButton(onClick = { navi.oeffnen(Ansicht.Formular(a, null)) }) { Text("Bearbeiten") }
                            }
                            AntragStatus.GENEHMIGT -> {
                                TextButton(onClick = { kalenderEintragen(c, a) }) { Text("📅 Kalender") }
                            }
                            else -> {}
                        }
                        TextButton(onClick = { navi.pdf(a) }) { Text("PDF") }
                    }
                }
            }
            item { Spacer(Modifier.height(90.dp)) }
        }
    }

    val l = loeschen
    if (l != null) {
        AlertDialog(
            onDismissRequest = { loeschen = null },
            title = { Text("Entwurf löschen?") },
            text = { Text(zeitraum(l.von, l.bis)) },
            confirmButton = { Button(onClick = { vm.antragLoeschen(l); loeschen = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { loeschen = null }) { Text("Abbrechen") } }
        )
    }
    val z = zurueck
    if (z != null) {
        AlertDialog(
            onDismissRequest = { zurueck = null },
            title = { Text("Antrag zurückziehen?") },
            text = { Text("${zeitraum(z.von, z.bis)}\nDer Antrag bleibt sichtbar, wird aber nicht mehr bearbeitet.") },
            confirmButton = {
                Button(onClick = { vm.statusSetzen(z, AntragStatus.ZURUECKGEZOGEN); zurueck = null }) { Text("Zurückziehen") }
            },
            dismissButton = { TextButton(onClick = { zurueck = null }) { Text("Abbrechen") } }
        )
    }
}

/**
 * Antrag anlegen oder bearbeiten.
 * [fuer] ist die Person, für die der Urlaub gilt. Trägt der Chef für einen Mitarbeiter ein,
 * wird der Urlaub direkt als genehmigt gespeichert.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntragFormular(vm: AppVM, vorhanden: Antrag?, fuer: Profil, onFertig: () -> Unit) {
    val ich = vm.profil ?: return
    val fuerAndere = fuer.id != ich.id
    var von by remember { mutableStateOf(vorhanden?.von) }
    var bis by remember { mutableStateOf(vorhanden?.bis) }
    var typ by remember { mutableStateOf(vorhanden?.typ ?: UrlaubsTyp.ERHOLUNG) }
    var nachricht by remember { mutableStateOf(vorhanden?.nachricht ?: "") }
    var ersterHalb by remember { mutableStateOf(vorhanden?.ersterHalb ?: false) }
    var letzterHalb by remember { mutableStateOf(vorhanden?.letzterHalb ?: false) }
    var dialog by remember { mutableStateOf(0) }
    val k = vm.kontext(fuer)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            fuerAndere -> "Urlaub für ${fuer.anzeigeName}"
                            vorhanden == null -> "Neuer Urlaubsantrag"
                            else -> "Antrag bearbeiten"
                        }
                    )
                },
                navigationIcon = { IconButton(onClick = onFertig) { Icon(Icons.Default.ArrowBack, "Zurück") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { dialog = 1 }, modifier = Modifier.weight(1f)) {
                    Text(von?.let { "Von ${it.kurz()}" } ?: "Beginn wählen")
                }
                OutlinedButton(onClick = { dialog = 2 }, modifier = Modifier.weight(1f)) {
                    Text(bis?.let { "Bis ${it.kurz()}" } ?: "Ende wählen")
                }
            }
            Auswahl("Urlaubsart", typ, UrlaubsTyp.values().toList(), { it.anzeige }) { typ = it }
            val v0 = von
            val b0 = bis
            if (v0 != null && b0 != null && !b0.isBefore(v0)) {
                if (v0 == b0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ersterHalb, onCheckedChange = { ersterHalb = it; letzterHalb = false })
                        Text("Nur halber Tag")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ersterHalb, onCheckedChange = { ersterHalb = it })
                        Text("Erster Tag halb", Modifier.weight(1f))
                        Checkbox(checked = letzterHalb, onCheckedChange = { letzterHalb = it })
                        Text("Letzter Tag halb")
                    }
                }
            }
            OutlinedTextField(
                nachricht, { nachricht = it.take(500) },
                label = { Text(if (fuerAndere) "Notiz (optional)" else "Nachricht an den Chef (optional)") },
                minLines = 2, modifier = Modifier.fillMaxWidth()
            )

            val v = von
            val b = bis
            var kannSenden = false
            if (v != null && b != null) {
                if (b.isBefore(v)) {
                    Warnung("Das Ende liegt vor dem Beginn.")
                } else {
                    val lh = letzterHalb && v != b
                    val tage = Urlaubsrechner.antragTage(v, b, ersterHalb, lh, k)
                    kannSenden = tage > 0
                    Karte(akzent = Marke.Gelb) {
                        Text(zeitraum(v, b), style = MaterialTheme.typography.labelLarge, color = Marke.TextLeise)
                        Row(verticalAlignment = Alignment.Bottom) {
                            AnimierteTage(tage, MaterialTheme.typography.displaySmall, farbe = Marke.Gelb)
                            Text(" Urlaubstage", Modifier.padding(bottom = 6.dp))
                        }
                        Text(
                            "Feiertage (${vm.einstellungen.bundesland.anzeige}) und freie Wochentage zählen nicht.",
                            style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                        )
                    }
                    if (tage == 0.0) Warnung("Im Zeitraum liegt kein Arbeitstag – dafür braucht es keinen Urlaub.")
                    vm.pruefen(fuer, vorhanden?.id, v, b, typ, ersterHalb, lh).forEach { Warnung(it) }
                    val kollegen = vm.kollegenImZeitraum(fuer, v, b)
                    if (kollegen.isNotEmpty()) {
                        Karte(akzent = Marke.Cyan) {
                            Abschnitt("Im Team gleichzeitig weg (${kollegen.size})")
                            kollegen.forEach {
                                Text("• ${it.name}: ${it.von.kurz()} – ${it.bis.kurz()} (${it.status.anzeige})")
                            }
                        }
                    } else if (tage > 0 && fuer.gruppeId != null) {
                        Hinweis("Im Zeitraum ist niemand aus dem Team weg.")
                    }
                }
            }

            if (fuerAndere || ich.istAdmin) {
                Button(
                    enabled = kannSenden && !vm.laedt,
                    onClick = {
                        if (v != null && b != null) {
                            vm.antragSpeichern(fuer, vorhanden?.id, v, b, typ, nachricht, AntragStatus.GENEHMIGT, ersterHalb, letzterHalb && v != b, onFertig)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Marke.Gruen),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Als genehmigt eintragen") }
            }
            if (!fuerAndere) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        enabled = kannSenden && !vm.laedt,
                        onClick = {
                            if (v != null && b != null) {
                                vm.antragSpeichern(fuer, vorhanden?.id, v, b, typ, nachricht, AntragStatus.ENTWURF, ersterHalb, letzterHalb && v != b, onFertig)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Als Entwurf") }
                    Button(
                        enabled = kannSenden && !vm.laedt,
                        onClick = {
                            if (v != null && b != null) {
                                vm.antragSpeichern(fuer, vorhanden?.id, v, b, typ, nachricht, AntragStatus.BEANTRAGT, ersterHalb, letzterHalb && v != b, onFertig)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Marke.Gelb, contentColor = Marke.Navy),
                        modifier = Modifier.weight(1f)
                    ) { Text("Beantragen", fontWeight = FontWeight.Bold) }
                }
                Text(
                    "Dein Chef entscheidet über den Antrag. Die App genehmigt oder lehnt nichts automatisch ab.",
                    style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                )
            }
        }
    }

    if (dialog == 1) {
        DatumDialog(von, { neu ->
            von = neu
            val altBis = bis
            if (altBis == null || altBis.isBefore(neu)) bis = neu
            dialog = 0
        }, { dialog = 0 })
    }
    if (dialog == 2) {
        DatumDialog(bis ?: von, { neu ->
            bis = neu
            dialog = 0
        }, { dialog = 0 })
    }
}

/** Genehmigen, ablehnen oder stornieren – mit optionaler Bemerkung und E-Mail. */
@Composable
fun EntscheidungDialog(vm: AppVM, a: Antrag, neu: AntragStatus, onClose: () -> Unit) {
    val c = LocalContext.current
    val ap = vm.profilVon(a.userId)
    var bemerkung by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf(false) }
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
                        Text("Zusätzlich per E-Mail informieren")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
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
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (neu == AntragStatus.GENEHMIGT) Marke.Gruen else Marke.Rot
                )
            ) { Text("Bestätigen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}

@Composable
fun PdfDialog(vm: AppVM, a: Antrag, onClose: () -> Unit) {
    val c = LocalContext.current
    var hatBild by remember { mutableStateOf(AntragPdf.hintergrundDatei(c).exists()) }
    var mitBild by remember { mutableStateOf(true) }
    var datei by remember { mutableStateOf<File?>(null) }
    var stil by remember { mutableStateOf(PdfStil.AUTO) }
    val waehler = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try {
                AntragPdf.hintergrundSpeichern(c, uri)
                hatBild = true
                mitBild = true
                datei = null
            } catch (e: Exception) {
                vm.meldung = "Bild konnte nicht geladen werden."
            }
        }
    }
    val antragsteller = vm.profilVon(a.userId) ?: vm.profil ?: return
    val team = vm.gruppeVon(antragsteller)?.name ?: ""

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Urlaubsantrag als PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${antragsteller.anzeigeName}\n${zeitraum(a.von, a.bis)}")
                Text(
                    if (hatBild) "Ein Hintergrundbild ist gespeichert."
                    else "Kein Hintergrundbild gewählt – es wird ein Farbverlauf verwendet.",
                    style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                )
                OutlinedButton(
                    onClick = { waehler.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (hatBild) "Anderes Bild wählen" else "Hintergrundbild wählen") }
                if (hatBild) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mitBild, onCheckedChange = { mitBild = it; datei = null })
                        Text("Bild verwenden")
                    }
                    if (mitBild) {
                        Auswahl("Layout", stil, PdfStil.values().toList(), { it.anzeige }) {
                            stil = it
                            datei = null
                        }
                    }
                }
                val f = datei
                if (f != null) {
                    Text("PDF ist fertig.", fontWeight = FontWeight.SemiBold, color = Marke.Gruen)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { dateiOeffnen(c, f, "application/pdf") }) { Text("Öffnen") }
                        Button(onClick = { dateiTeilen(c, f, "application/pdf", "Urlaubsantrag senden") }) { Text("Teilen") }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                try {
                    datei = AntragPdf.erstellen(c, a, antragsteller, vm.tageFuer(a), hatBild && mitBild, team, stil)
                } catch (e: Exception) {
                    vm.meldung = "PDF konnte nicht erstellt werden: ${e.message}"
                }
            }) { Text(if (datei == null) "PDF erstellen" else "Neu erstellen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Schließen") } }
    )
}

