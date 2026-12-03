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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.UrlaubsTyp
import de.urlaubsplaner.app.pdf.AntragPdf
import java.io.File
import java.time.LocalDate

@Composable
fun AntragKarte(
    a: Antrag,
    name: String?,
    tage: Int,
    zusatz: @Composable ColumnScope.() -> Unit = {},
    aktionen: @Composable RowScope.() -> Unit
) {
    Karte {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (name != null) Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(a.typ.anzeige, style = if (name == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
            }
            StatusChip(a.status)
        }
        Text(zeitraum(a.von, a.bis))
        Text(
            "$tage Urlaubstage" + if (!a.typ.zaehltGegenAnspruch) " (zählt nicht vom Jahresanspruch)" else "",
            fontWeight = FontWeight.SemiBold
        )
        if (a.nachricht.isNotBlank()) Text("„${a.nachricht}“", fontStyle = FontStyle.Italic)
        if (a.bemerkungAdmin.isNotBlank()) Text("Bemerkung Admin: ${a.bemerkungAdmin}")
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
fun AntragsListe(vm: AppVM, onNeu: () -> Unit, onBearbeiten: (Antrag) -> Unit, onPdf: (Antrag) -> Unit) {
    var loeschen by remember { mutableStateOf<Antrag?>(null) }
    var zurueck by remember { mutableStateOf<Antrag?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNeu,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Neuer Antrag") }
            )
        }
    ) { pad ->
        if (vm.antraege.isEmpty()) {
            Box(
                Modifier
                    .padding(pad)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { Text("Noch keine Anträge.") }
        } else {
            LazyColumn(
                Modifier.padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text("Meine Anträge", style = MaterialTheme.typography.headlineSmall) }
                items(vm.antraege.sortedByDescending { it.von }, key = { it.id }) { a ->
                    AntragKarte(a, null, vm.tageFuer(a)) {
                        when (a.status) {
                            AntragStatus.ENTWURF -> {
                                TextButton(onClick = { loeschen = a }) { Text("Löschen") }
                                TextButton(onClick = { onBearbeiten(a) }) { Text("Bearbeiten") }
                                TextButton(onClick = { vm.statusSetzen(a, AntragStatus.BEANTRAGT) }) { Text("Beantragen") }
                            }
                            AntragStatus.BEANTRAGT -> {
                                TextButton(onClick = { zurueck = a }) { Text("Zurückziehen") }
                                TextButton(onClick = { onBearbeiten(a) }) { Text("Bearbeiten") }
                            }
                            else -> {}
                        }
                        TextButton(onClick = { onPdf(a) }) { Text("PDF") }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntragFormular(vm: AppVM, vorhanden: Antrag?, onFertig: () -> Unit) {
    val p = vm.profil ?: return
    var von by remember { mutableStateOf(vorhanden?.von) }
    var bis by remember { mutableStateOf(vorhanden?.bis) }
    var typ by remember { mutableStateOf(vorhanden?.typ ?: UrlaubsTyp.ERHOLUNG) }
    var nachricht by remember { mutableStateOf(vorhanden?.nachricht ?: "") }
    var dialog by remember { mutableStateOf(0) }
    val k = vm.kontext(p)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vorhanden == null) "Neuer Urlaubsantrag" else "Antrag bearbeiten") },
                navigationIcon = { IconButton(onClick = onFertig) { Icon(Icons.Default.Close, "Schließen") } }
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
                    Text(von?.let { "Von: ${it.kurz()}" } ?: "Beginn wählen")
                }
                OutlinedButton(onClick = { dialog = 2 }, modifier = Modifier.weight(1f)) {
                    Text(bis?.let { "Bis: ${it.kurz()}" } ?: "Ende wählen")
                }
            }
            Auswahl("Urlaubsart", typ, UrlaubsTyp.values().toList(), { it.anzeige }) { typ = it }
            OutlinedTextField(
                nachricht, { nachricht = it.take(500) },
                label = { Text("Nachricht an den Admin (optional)") },
                minLines = 2, modifier = Modifier.fillMaxWidth()
            )

            val v = von
            val b = bis
            var kannSenden = false
            if (v != null && b != null) {
                if (b.isBefore(v)) {
                    Warnung("Das Ende liegt vor dem Beginn.")
                } else {
                    val tage = Urlaubsrechner.urlaubstage(v, b, k)
                    kannSenden = tage > 0
                    Karte {
                        Text(zeitraum(v, b), style = MaterialTheme.typography.labelLarge)
                        Text("$tage Urlaubstage", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Feiertage (${vm.einstellungen.bundesland.anzeige}) und Tage, an denen du nicht arbeitest, zählen nicht.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (tage == 0) Warnung("Im Zeitraum liegt kein Arbeitstag – dafür brauchst du keinen Urlaub.")
                    vm.pruefen(p, vorhanden?.id, v, b, typ, vm.antraege).forEach { Warnung(it) }
                    val kollegen = vm.kollegenImZeitraum(p.id, v, b)
                    if (kollegen.isNotEmpty()) {
                        Karte {
                            Text("Kollegen in diesem Zeitraum (${kollegen.size})", style = MaterialTheme.typography.titleSmall)
                            kollegen.forEach {
                                Text("• ${it.name}: ${it.von.kurz()} – ${it.bis.kurz()} (${it.status.anzeige})")
                            }
                        }
                    } else if (tage > 0) {
                        Hinweis("Im Zeitraum ist noch kein Kollege abwesend.")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    enabled = kannSenden && !vm.laedt,
                    onClick = {
                        if (v != null && b != null) {
                            vm.antragSpeichern(vorhanden?.id, v, b, typ, nachricht, AntragStatus.ENTWURF, onFertig)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Als Entwurf") }
                Button(
                    enabled = kannSenden && !vm.laedt,
                    onClick = {
                        if (v != null && b != null) {
                            vm.antragSpeichern(vorhanden?.id, v, b, typ, nachricht, AntragStatus.BEANTRAGT, onFertig)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Beantragen") }
            }
            Text(
                "Nur der Admin kann Anträge genehmigen. Die App genehmigt nichts automatisch und lehnt nichts automatisch ab.",
                style = MaterialTheme.typography.bodySmall
            )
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

@Composable
fun PdfDialog(vm: AppVM, a: Antrag, onClose: () -> Unit) {
    val c = LocalContext.current
    var hatBild by remember { mutableStateOf(AntragPdf.hintergrundDatei(c).exists()) }
    var mitBild by remember { mutableStateOf(true) }
    var datei by remember { mutableStateOf<File?>(null) }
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

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Urlaubsantrag als PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${antragsteller.anzeigeName}\n${zeitraum(a.von, a.bis)}")
                Text(
                    if (hatBild) "Ein Hintergrundbild ist gespeichert."
                    else "Kein Hintergrundbild gewählt – es wird ein Farbverlauf verwendet.",
                    style = MaterialTheme.typography.bodySmall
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
                }
                val f = datei
                if (f != null) {
                    Text("PDF ist fertig.", fontWeight = FontWeight.SemiBold)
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
                    datei = AntragPdf.erstellen(c, a, antragsteller, vm.tageFuer(a), hatBild && mitBild)
                } catch (e: Exception) {
                    vm.meldung = "PDF konnte nicht erstellt werden: ${e.message}"
                }
            }) { Text(if (datei == null) "PDF erstellen" else "Neu erstellen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Schließen") } }
    )
}

