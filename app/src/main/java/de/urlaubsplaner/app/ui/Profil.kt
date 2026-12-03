package de.urlaubsplaner.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.Config
import de.urlaubsplaner.app.pdf.AntragPdf

@Composable
fun ProfilScreen(vm: AppVM) {
    val p = vm.profil ?: return
    val c = LocalContext.current
    var hatBild by remember { mutableStateOf(AntragPdf.hintergrundDatei(c).exists()) }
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

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Karte {
            Text(p.anzeigeName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(p.email)
            Text(if (p.istAdmin) "Rolle: Admin" else "Rolle: Mitarbeiter")
            Text("Abteilung: ${p.abteilung.ifBlank { "–" }}")
            Text("Urlaubstage pro Jahr: ${p.jahresurlaub}")
            Text("Resturlaub: ${p.uebertrag} Tage (gilt für ${p.uebertragJahr})")
            Text("Arbeitstage: " + p.arbeitstage.sorted().mapNotNull { WOCHENTAGE.getOrNull(it - 1) }.joinToString(", "))
            Text("Feiertage: ${vm.einstellungen.bundesland.anzeige}")
            Text("Diese Werte kann nur der Admin ändern.", style = MaterialTheme.typography.bodySmall)
        }
        Karte {
            Text("Hintergrundbild für PDF-Anträge", style = MaterialTheme.typography.titleMedium)
            Text(if (hatBild) "Ein Bild ist gespeichert." else "Kein Bild gewählt (Farbverlauf).")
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
        if (!p.istAdmin) {
            OutlinedButton(
                onClick = { mailSchreiben(c, Config.ADMIN_EMAIL, "Urlaubsplaner", "Hallo,\n\n") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Admin per E-Mail kontaktieren") }
        }
        Button(
            onClick = { vm.abmelden() },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Abmelden") }
        Text("Urlaubsplaner 2.0", style = MaterialTheme.typography.bodySmall)
    }
}


