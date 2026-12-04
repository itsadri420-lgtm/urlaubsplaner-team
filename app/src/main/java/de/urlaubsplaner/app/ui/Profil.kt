package de.urlaubsplaner.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.Config
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.notify.Benachrichtigungen
import de.urlaubsplaner.app.pdf.AntragPdf
import de.urlaubsplaner.app.ui.theme.Marke

@Composable
fun ProfilScreen(vm: AppVM) {
    val p = vm.profil ?: return
    val c = LocalContext.current
    var hatBild by remember { mutableStateOf(AntragPdf.hintergrundDatei(c).exists()) }
    var detail by remember { mutableStateOf<Krankmeldung?>(null) }
    val waehler = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try {
                AntragPdf.hintergrundSpeichern(c, uri)
                hatBild = true
                vm.meldung = "Hintergrundbild gespeichert."
            } catch (e: Exception) {
                vm.meldung = "Bild konnte nicht geladen werden."
            }
        }
    }
    val gruppe = vm.gruppeInfo

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Erscheinen(0) {
                Karte(akzent = Marke.Gelb) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.anzeigeName, groesse = 64.dp)
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(p.anzeigeName, style = MaterialTheme.typography.headlineSmall)
                            Text(p.email, color = Marke.TextLeise)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Plakette(p.rollenName, Marke.Gelb)
                        if (gruppe != null) Plakette("${gruppe.emoji} ${gruppe.name}", farbeAus(gruppe.farbe))
                    }
                    if (p.abteilung.isNotBlank()) Text("Abteilung: ${p.abteilung}")
                    Text("Urlaubstage pro Jahr: ${p.jahresurlaub}")
                    Text("Resturlaub: ${p.uebertrag} Tage (gilt für ${p.uebertragJahr})")
                    Text("Arbeitstage: " + p.arbeitstage.sorted().mapNotNull { WOCHENTAGE.getOrNull(it - 1) }.joinToString(", "))
                    Text("Feiertage: ${vm.einstellungen.bundesland.anzeige}")
                    if (!p.istAdmin) {
                        Text(
                            if (p.istChef) "Deine Urlaubstage trägt der Admin ein." else "Diese Werte trägt dein Chef ein.",
                            style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                        )
                    }
                }
            }
        }
        item { Abschnitt("Meine Krankmeldungen") }
        if (vm.meineKrank.isEmpty()) item { Text("Keine Krankmeldungen.", color = Marke.TextLeise) }
        vm.meineKrank.forEach { k -> item(key = "k${k.id}") { KrankZeile(vm, k, null) { detail = k } } }
        item {
            Erscheinen(1) {
                Karte {
                    Abschnitt("Hintergrund für PDF-Anträge")
                    Text(if (hatBild) "Ein Bild ist gespeichert." else "Kein Bild gewählt (Farbverlauf).", color = Marke.TextLeise)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            waehler.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(if (hatBild) "Ändern" else "Bild wählen") }
                        if (hatBild) {
                            TextButton(onClick = {
                                AntragPdf.hintergrundEntfernen(c)
                                hatBild = false
                            }) { Text("Entfernen") }
                        }
                    }
                }
            }
        }
        item {
            Karte(akzent = Marke.Cyan) {
                Abschnitt("Benachrichtigungen")
                Text(
                    if (Benachrichtigungen.erlaubt(c)) "Eingeschaltet. Die App prüft etwa alle 15 Minuten auf Neuigkeiten."
                    else "Ausgeschaltet. Erlaube Benachrichtigungen in den Einstellungen.",
                    color = Marke.TextLeise
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        Benachrichtigungen.zeigen(c, "Test", "So sehen deine Urlaubs-Benachrichtigungen aus.")
                    }) { Text("Testen") }
                    OutlinedButton(onClick = { Benachrichtigungen.einstellungenOeffnen(c) }) { Text("Ton & Einstellungen") }
                }
            }
        }
        if (!p.istAdmin) {
            item {
                OutlinedButton(
                    onClick = { mailSchreiben(c, Config.ADMIN_EMAIL, "Urlaubsplaner", "Hallo,\n\n") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Admin per E-Mail kontaktieren") }
            }
        }
        item {
            Button(
                onClick = { vm.abmelden() },
                colors = ButtonDefaults.buttonColors(containerColor = Marke.Rot),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Abmelden") }
        }
        item {
            Text("Urlaubsplaner 3.0", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
            Spacer(Modifier.height(30.dp))
        }
    }
    val d = detail
    if (d != null) KrankDetailDialog(vm, d, onClose = { detail = null })
}


