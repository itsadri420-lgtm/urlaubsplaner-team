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

/** Detailseite eines Mitarbeiters für Chef und Admin. */
@Composable
fun PersonScreen(vm: AppVM, id: String, navi: Navi) {
    val p = vm.profilVon(id)
    if (p == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Diese Person ist nicht mehr in deinem Team.")
            TextButton(onClick = navi.zurueck) { Text("Zurück") }
        }
        return
    }
    val ich = vm.profil ?: return
    var bearbeiten by remember { mutableStateOf(false) }
    var krankNeu by remember { mutableStateOf(false) }
    var krankDetail by remember { mutableStateOf<Krankmeldung?>(null) }
    var entfernen by remember { mutableStateOf(false) }
    var entscheidung by remember { mutableStateOf<Pair<Antrag, AntragStatus>?>(null) }
    val jahr = vm.jahr
    val b = vm.bilanz(p, jahr)
    val gruppe = vm.gruppeVon(p)
    val heute = LocalDate.now()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = navi.zurueck) { Icon(Icons.Default.ArrowBack, "Zurück") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { bearbeiten = true }) { Text("Bearbeiten") }
            }
        }
        item {
            Erscheinen(0) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(p.anzeigeName, groesse = 84.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(p.anzeigeName, style = MaterialTheme.typography.headlineSmall)
                    Text(p.email, color = Marke.TextLeise, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Plakette(p.rollenName, Marke.BlauHell)
                        if (gruppe != null) Plakette("${gruppe.emoji} ${gruppe.name}", farbeAus(gruppe.farbe))
                        if (!p.istAktiv) Plakette("Gesperrt", Marke.Rot)
                        if (vm.istKrankAm(p, heute)) Plakette("Krank", Marke.Rot)
                        if (vm.istImUrlaubAm(p, heute)) Plakette("Urlaub", Marke.Gruen)
                    }
                }
            }
        }
        item {
            Erscheinen(1) {
                Karte(akzent = Marke.Gelb) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Abschnitt("Urlaubskonto", Modifier.weight(1f))
                        IconButton(onClick = { vm.jahr = jahr - 1 }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.KeyboardArrowLeft, "Vorjahr")
                        }
                        Text("$jahr", color = Marke.Gelb, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { vm.jahr = jahr + 1 }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.KeyboardArrowRight, "Folgejahr")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                            UrlaubsRing(b.verfuegbar, b.gesamt, Modifier.size(96.dp), 9.dp)
                            AnimierteTage(b.verfuegbar, MaterialTheme.typography.headlineMedium)
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text("${p.jahresurlaub} Tage Anspruch")
                            if (b.uebertrag > 0) Text("+ ${b.uebertrag.tage()} Resturlaub", color = Marke.TextLeise)
                            if (b.verfallen > 0) Text("− ${b.verfallen.tage()} verfallen", color = Marke.Orange)
                            if (b.drohtVerfall > 0) Text("${b.drohtVerfall.tage()} verfallen am ${b.verfallDatum?.kurz()}", color = Marke.Orange)
                            Text("${b.genommen.tage()} genommen · ${b.geplant.tage()} geplant", color = Marke.TextLeise)
                            Text("${b.beantragt.tage()} beantragt", color = Marke.Gelb)
                            if (b.krankGutgeschrieben > 0) Text("+${b.krankGutgeschrieben.tage()} gutgeschrieben (krank im Urlaub)", color = Marke.Gruen)
                            Text("${vm.krankTage(p, jahr)} Krankheitstage", color = Marke.Rot)
                        }
                    }
                    Button(
                        onClick = { navi.oeffnen(Ansicht.Formular(null, p.id)) },
                        colors = ButtonDefaults.buttonColors(containerColor = Marke.Gelb, contentColor = Marke.Navy),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Urlaub eintragen", fontWeight = FontWeight.Bold) }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Abschnitt("Krankmeldungen", Modifier.weight(1f))
                TextButton(onClick = { krankNeu = true }) { Text("+ Eintragen", color = Marke.Rot) }
            }
        }
        val krank = vm.krankVon(p)
        if (krank.isEmpty()) item { Text("Keine Krankmeldungen.", color = Marke.TextLeise) }
        krank.forEach { k -> item(key = "k${k.id}") { KrankZeile(vm, k, null) { krankDetail = k } } }

        item { Abschnitt("Urlaubsanträge") }
        val antraege = vm.antraegeVon(p).sortedByDescending { it.von }
        if (antraege.isEmpty()) item { Text("Keine Anträge.", color = Marke.TextLeise) }
        antraege.forEach { a ->
            item(key = "a${a.id}") {
                AntragKarte(a, null, vm.tageFuer(a)) {
                    TextButton2("PDF") { navi.pdf(a) }
                    when (a.status) {
                        AntragStatus.BEANTRAGT -> {
                            TextButton2("Ablehnen", Marke.Rot) { entscheidung = a to AntragStatus.ABGELEHNT }
                            Button(
                                onClick = { entscheidung = a to AntragStatus.GENEHMIGT },
                                colors = ButtonDefaults.buttonColors(containerColor = Marke.Gruen)
                            ) { Text("Genehmigen") }
                        }
                        AntragStatus.GENEHMIGT -> TextButton2("Stornieren", Marke.Rot) {
                            entscheidung = a to AntragStatus.ZURUECKGEZOGEN
                        }
                        else -> {}
                    }
                }
            }
        }

        if (ich.istAdmin && p.rolle == "chef") {
            item {
                OutlinedButton(onClick = { navi.oeffnen(Ansicht.Chef(p.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Team dieses Chefs ansehen")
                }
            }
        }
        if (p.rolle == "mitarbeiter" && p.gruppeId != null) {
            item {
                TextButton(onClick = { entfernen = true }) { Text("Aus dem Team entfernen", color = Marke.Rot) }
            }
        }
        if (ich.istAdmin) {
            item {
                TextButton(onClick = { vm.kontoAktiv(p, !p.istAktiv) }) {
                    Text(if (p.istAktiv) "Konto sperren (kicken)" else "Konto wieder freigeben", color = if (p.istAktiv) Marke.Rot else Marke.Gruen)
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }

    if (bearbeiten) PersonDialog(vm, p, onClose = { bearbeiten = false })
    if (krankNeu) KrankDialog(vm, p, null, onClose = { krankNeu = false })
    val kd = krankDetail
    if (kd != null) KrankDetailDialog(vm, kd, onClose = { krankDetail = null })
    val e = entscheidung
    if (e != null) EntscheidungDialog(vm, e.first, e.second, onClose = { entscheidung = null })
    if (entfernen) {
        AlertDialog(
            onDismissRequest = { entfernen = false },
            title = { Text("${p.anzeigeName} entfernen?") },
            text = {
                Text(
                    "Die Person ist danach in keinem Team mehr und du siehst ihre Daten nicht mehr. " +
                        "Mit einem neuen Team-Code kann sie wieder beitreten."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        entfernen = false
                        vm.rauswerfen(p, onFertig = navi.zurueck)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Marke.Rot)
                ) { Text("Entfernen") }
            },
            dismissButton = { TextButton(onClick = { entfernen = false }) { Text("Abbrechen") } }
        )
    }
}

/** Urlaubsdaten, Arbeitstage und Gruppe einer Person bearbeiten. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDialog(vm: AppVM, p: Profil, onClose: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var abteilung by remember { mutableStateOf(p.abteilung) }
    var anspruch by remember { mutableStateOf(p.jahresurlaub.toString()) }
    var uebertrag by remember { mutableStateOf(p.uebertrag.toString()) }
    var uebertragJahr by remember { mutableStateOf(p.uebertragJahr.toString()) }
    var tage by remember { mutableStateOf(p.arbeitstage) }
    val gruppen = p.chefId?.let { vm.gruppenVonChef(it) }.orEmpty()
    var gruppeId by remember { mutableStateOf(p.gruppeId) }
    val zahl = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(p.anzeigeName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(abteilung, { abteilung = it }, label = { Text("Abteilung / Position") }, singleLine = true)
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
                if (gruppen.size > 1 && p.rolle == "mitarbeiter") {
                    val aktuell = gruppen.firstOrNull { it.id == gruppeId } ?: gruppen.first()
                    Auswahl("Gruppe", aktuell, gruppen, { "${it.emoji} ${it.name}" }) { gruppeId = it.id }
                }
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
                    val o = JSONObject()
                        .put("name", name.trim())
                        .put("abteilung", abteilung.trim())
                        .put("jahresurlaub", a)
                        .put("uebertrag", u)
                        .put("uebertrag_jahr", uj)
                        .put("arbeitstage", tage.sorted().joinToString(","))
                    val gid = gruppeId
                    if (p.rolle == "mitarbeiter" && gid != null && gid != p.gruppeId) {
                        o.put("gruppe_id", gid).put("chef_id", p.chefId)
                    }
                    vm.personSpeichern(p.id, o)
                    onClose()
                }
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}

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

