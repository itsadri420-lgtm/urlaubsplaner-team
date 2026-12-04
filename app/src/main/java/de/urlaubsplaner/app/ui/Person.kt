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


