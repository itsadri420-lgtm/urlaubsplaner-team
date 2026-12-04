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


