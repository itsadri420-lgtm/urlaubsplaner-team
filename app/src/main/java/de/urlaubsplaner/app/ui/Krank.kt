package de.urlaubsplaner.app.ui
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.urlaubsplaner.app.data.Bilder
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Krankmeldung
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

// ------------------------------------------------------------ Krankmeldungen

/** Krankmeldung anlegen oder bearbeiten, mit Foto von Kamera oder Galerie. */
@Composable
fun KrankDialog(vm: AppVM, p: Profil, vorhanden: Krankmeldung?, onClose: () -> Unit) {
    val c = LocalContext.current
    var von by remember { mutableStateOf(vorhanden?.von ?: LocalDate.now()) }
    var bis by remember { mutableStateOf(vorhanden?.bis ?: LocalDate.now()) }
    var notiz by remember { mutableStateOf(vorhanden?.notiz ?: "") }
    var nachweis by remember { mutableStateOf(vorhanden?.nachweis ?: false) }
    var neuesFoto by rememberSaveable { mutableStateOf<Uri?>(null) }
    var kameraZiel by rememberSaveable { mutableStateOf<Uri?>(null) }
    var fotoEntfernen by remember { mutableStateOf(false) }
    var vorschau by remember { mutableStateOf<ImageBitmap?>(null) }
    var dialog by remember { mutableStateOf(0) }

    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            neuesFoto = kameraZiel
            fotoEntfernen = false
        }
    }
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            neuesFoto = uri
            fotoEntfernen = false
        }
    }
    LaunchedEffect(neuesFoto) {
        val u = neuesFoto
        vorschau = if (u == null) null else try {
            withContext(Dispatchers.IO) { Bilder.laden(c, u, 900).asImageBitmap() }
        } catch (e: Exception) {
            null
        }
    }
    val altesFoto = vorhanden?.fotoPfad.orEmpty()
    LaunchedEffect(altesFoto) { if (altesFoto.isNotBlank()) vm.fotoLaden(altesFoto) }
    val bild = vorschau ?: if (!fotoEntfernen && altesFoto.isNotBlank()) vm.fotos[altesFoto] else null

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (vorhanden == null) "Krankmeldung · ${p.anzeigeName}" else "Krankmeldung bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dialog = 1 }, modifier = Modifier.weight(1f)) { Text("Von ${von.kurz()}") }
                    OutlinedButton(onClick = { dialog = 2 }, modifier = Modifier.weight(1f)) { Text("Bis ${bis.kurz()}") }
                }
                if (bis.isBefore(von)) Warnung("Das Ende liegt vor dem Beginn.")
                Text(
                    "${Urlaubsrechner.urlaubstage(von, bis, vm.kontext(p))} Arbeitstage",
                    color = Marke.Rot, fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(notiz, { notiz = it.take(300) }, label = { Text("Notiz (optional)") }, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = nachweis, onCheckedChange = { nachweis = it })
                    Text("Nachweis liegt vor (Papier / eAU)")
                }
                Text("Foto der Krankmeldung", style = MaterialTheme.typography.labelLarge)
                if (bild != null) {
                    Image(
                        bild, contentDescription = "Krankmeldung",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    TextButton(onClick = { neuesFoto = null; fotoEntfernen = true }) { Text("Foto entfernen", color = Marke.Rot) }
                } else if (!fotoEntfernen && altesFoto.isNotBlank()) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val ordner = File(c.cacheDir, "kamera").apply { mkdirs() }
                        val ziel = dateiUri(c, File(ordner, "aufnahme_${System.currentTimeMillis()}.jpg"))
                        kameraZiel = ziel
                        kamera.launch(ziel)
                    }) { Text("📷 Kamera") }
                    OutlinedButton(onClick = {
                        galerie.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Galerie") }
                }
                Text(
                    "Gesundheitsdaten: Das Foto ist nur für den Chef, den Admin und die Person selbst sichtbar.",
                    style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !bis.isBefore(von) && !vm.laedt,
                onClick = { vm.krankSpeichern(p, vorhanden, von, bis, notiz, nachweis, neuesFoto, fotoEntfernen, onFertig = onClose) }
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )

    if (dialog == 1) DatumDialog(von, { von = it; if (bis.isBefore(it)) bis = it; dialog = 0 }, { dialog = 0 })
    if (dialog == 2) DatumDialog(bis, { bis = it; dialog = 0 }, { dialog = 0 })
}

/** Krankmeldung ansehen (mit Foto), bearbeiten oder löschen. */
@Composable
fun KrankDetailDialog(vm: AppVM, k: Krankmeldung, onClose: () -> Unit) {
    val p = vm.profilVon(k.userId)
    val darf = vm.profil?.let { it.istAdmin || it.istChef } == true
    var bearbeiten by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    var gross by remember { mutableStateOf(false) }
    LaunchedEffect(k.fotoPfad) { if (k.fotoPfad.isNotBlank()) vm.fotoLaden(k.fotoPfad) }
    val bild = vm.fotos[k.fotoPfad]

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Krankmeldung") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p != null) Text(p.anzeigeName, style = MaterialTheme.typography.titleMedium)
                Text(zeitraum(k.von, k.bis))
                if (p != null) Text("${Urlaubsrechner.urlaubstage(k.von, k.bis, vm.kontext(p))} Arbeitstage", color = Marke.Rot)
                Plakette(
                    when {
                        k.fotoPfad.isNotBlank() -> "Nachweis als Foto"
                        k.nachweis -> "Nachweis liegt vor"
                        else -> "Kein Nachweis"
                    },
                    if (k.hatNachweis) Marke.Gruen else Marke.Orange
                )
                if (k.notiz.isNotBlank()) Text(k.notiz, color = Marke.TextLeise)
                if (k.fotoPfad.isNotBlank()) {
                    if (bild != null) {
                        Image(
                            bild, contentDescription = "Krankmeldung",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { gross = true }
                        )
                        Text("Tippen zum Vergrößern", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                    } else {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
        },
        confirmButton = {
            if (darf && p != null) Button(onClick = { bearbeiten = true }) { Text("Bearbeiten") }
        },
        dismissButton = {
            Row {
                if (darf) TextButton(onClick = { loeschen = true }) { Text("Löschen", color = Marke.Rot) }
                TextButton(onClick = onClose) { Text("Schließen") }
            }
        }
    )

    if (bearbeiten && p != null) KrankDialog(vm, p, k, onClose = { bearbeiten = false; onClose() })
    if (loeschen) {
        AlertDialog(
            onDismissRequest = { loeschen = false },
            title = { Text("Krankmeldung löschen?") },
            text = { Text("Auch das Foto wird gelöscht.") },
            confirmButton = {
                Button(
                    onClick = { loeschen = false; vm.krankLoeschen(k, onFertig = onClose) },
                    colors = ButtonDefaults.buttonColors(containerColor = Marke.Rot)
                ) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { loeschen = false }) { Text("Abbrechen") } }
        )
    }
    if (gross && bild != null) {
        Dialog(onDismissRequest = { gross = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { gross = false },
                contentAlignment = Alignment.Center
            ) {
                Image(bild, contentDescription = "Krankmeldung groß", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}


