package de.urlaubsplaner.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.urlaubsplaner.app.domain.Gruppe
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import java.time.LocalDate

val GRUPPEN_FARBEN = listOf("#2F6BFF", "#FFD200", "#22D3EE", "#22C55E", "#8B5CF6", "#F97316", "#EC4899", "#EF4444")
val GRUPPEN_EMOJIS = listOf("🛒", "🥦", "🥖", "🧀", "🥩", "🐟", "🍎", "🧃", "💳", "📦", "🚚", "⭐", "🔥", "🌿", "☕", "🍰")

/** Gruppenseite wie bei WhatsApp: Kopf, Einladungscode und Mitgliederliste. */
@Composable
fun GruppeScreen(vm: AppVM, gid: Long, navi: Navi) {
    val c = LocalContext.current
    val g = vm.gruppen.firstOrNull { it.id == gid }
    if (g == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Diese Gruppe gibt es nicht mehr.")
            TextButton(onClick = navi.zurueck) { Text("Zurück") }
        }
        return
    }
    var bearbeiten by remember { mutableStateOf(false) }
    var codeNeu by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    val farbe = farbeAus(g.farbe)
    val mitglieder = vm.mitglieder(g)
    val heute = LocalDate.now()
    val darfAendern = vm.profil?.id == g.chefId || vm.profil?.istAdmin == true

    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(farbe.copy(alpha = 0.55f), Color.Transparent)))
                    .padding(16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = navi.zurueck) { Icon(Icons.Default.ArrowBack, "Zurück") }
                    Spacer(Modifier.weight(1f))
                    if (darfAendern) IconButton(onClick = { bearbeiten = true }) { Icon(Icons.Default.Edit, "Bearbeiten") }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Erscheinen(0) { Avatar(g.name, farbe, 96.dp, g.emoji) }
                    Spacer(Modifier.height(10.dp))
                    Text(g.name, style = MaterialTheme.typography.headlineMedium)
                    Text("Gruppe · ${mitglieder.size} Mitglieder", color = Marke.TextLeise)
                    if (g.beschreibung.isNotBlank()) {
                        Text(g.beschreibung, color = Marke.TextLeise, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                Erscheinen(1) {
                    Karte(akzent = Marke.Gelb) {
                        Abschnitt("Einladungscode")
                        Text(
                            g.codeAnzeige,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 4.sp,
                            color = Marke.Gelb
                        )
                        Text(
                            "Mit diesem Code registrieren sich neue Mitarbeiter direkt in dieser Gruppe. " +
                                "Höchstens ${g.maxAbwesend} gleichzeitig im Urlaub.",
                            style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = { kopieren(c, g.codeAnzeige) }) { Text("Kopieren") }
                            Button(
                                onClick = {
                                    textTeilen(
                                        c,
                                        "Hallo! Tritt unserem Team „${g.name}“ im Urlaubsplaner bei.\n" +
                                            "Beim Registrieren diesen Code eingeben: ${g.codeAnzeige}"
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Marke.Gruen)
                            ) { Text("Teilen") }
                            if (darfAendern) TextButton(onClick = { codeNeu = true }) { Text("Neuer Code") }
                        }
                    }
                }
            }
        }
        item { Abschnitt("Mitglieder", Modifier.padding(horizontal = 16.dp)) }
        if (mitglieder.isEmpty()) {
            item { Box(Modifier.padding(horizontal = 16.dp)) { Hinweis("Noch niemand in dieser Gruppe. Teile den Code!") } }
        }
        itemsIndexed(mitglieder, key = { _, p -> p.id }) { idx, p ->
            val b = vm.bilanz(p, vm.jahr)
            Erscheinen(idx + 2) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { navi.oeffnen(Ansicht.Person(p.id)) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(p.anzeigeName, groesse = 48.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(p.anzeigeName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${b.verfuegbar.tage()} von ${b.gesamt.tage()} Tagen frei (${vm.jahr})",
                            style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                        )
                    }
                    when {
                        vm.istKrankAm(p, heute) -> Plakette("Krank", Marke.Rot)
                        vm.istImUrlaubAm(p, heute) -> Plakette("Urlaub", Marke.Gruen)
                        else -> {}
                    }
                }
            }
        }
        if (darfAendern) {
            item {
                TextButton(
                    onClick = { loeschen = true },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text("Gruppe löschen", color = Marke.Rot) }
            }
        }
    }

    if (bearbeiten) GruppeDialog(vm, g, onClose = { bearbeiten = false })
    if (codeNeu) {
        AlertDialog(
            onDismissRequest = { codeNeu = false },
            title = { Text("Neuen Code erstellen?") },
            text = { Text("Der alte Code ${g.codeAnzeige} funktioniert danach nicht mehr. Wer schon drin ist, bleibt drin.") },
            confirmButton = { Button(onClick = { vm.gruppeCodeNeu(g); codeNeu = false }) { Text("Neuer Code") } },
            dismissButton = { TextButton(onClick = { codeNeu = false }) { Text("Abbrechen") } }
        )
    }
    if (loeschen) {
        AlertDialog(
            onDismissRequest = { loeschen = false },
            title = { Text("Gruppe löschen?") },
            text = {
                Text(
                    if (mitglieder.isEmpty()) "„${g.name}“ wird gelöscht."
                    else "Die Gruppe hat noch ${mitglieder.size} Mitglieder. Verschiebe oder entferne sie zuerst."
                )
            },
            confirmButton = {
                Button(
                    enabled = mitglieder.isEmpty(),
                    onClick = {
                        loeschen = false
                        vm.gruppeLoeschen(g, onFertig = navi.zurueck)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Marke.Rot)
                ) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { loeschen = false }) { Text("Abbrechen") } }
        )
    }
}

/** Gruppe erstellen oder bearbeiten: Name, Beschreibung, Emoji, Farbe, Mindestbesetzung. */
@Composable
fun GruppeDialog(vm: AppVM, g: Gruppe?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(g?.name ?: "") }
    var beschreibung by remember { mutableStateOf(g?.beschreibung ?: "") }
    var farbe by remember { mutableStateOf(g?.farbe ?: GRUPPEN_FARBEN.first()) }
    var emoji by remember { mutableStateOf(g?.emoji ?: GRUPPEN_EMOJIS.first()) }
    var max by remember { mutableStateOf((g?.maxAbwesend ?: 2).toString()) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (g == null) "Neue Gruppe" else "Gruppe bearbeiten") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name.ifBlank { "?" }, farbeAus(farbe), 56.dp, emoji)
                    Text(
                        name.ifBlank { "Gruppenname" },
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(beschreibung, { beschreibung = it.take(140) }, label = { Text("Beschreibung") }, minLines = 2)
                Text("Bild", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GRUPPEN_EMOJIS.forEach { e ->
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (e == emoji) Marke.Gelb.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.06f))
                                .clickable { emoji = e },
                            contentAlignment = Alignment.Center
                        ) { Text(e, fontSize = 22.sp) }
                    }
                }
                Text("Farbe", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GRUPPEN_FARBEN.forEach { f ->
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(farbeAus(f))
                                .then(if (f == farbe) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                                .clickable { farbe = f }
                        )
                    }
                }
                OutlinedTextField(
                    max, { max = it.filter(Char::isDigit).take(2) },
                    label = { Text("Max. gleichzeitig im Urlaub") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    vm.gruppeSpeichern(g?.id, name, beschreibung, farbe, emoji, max.toIntOrNull() ?: 2, onFertig = onClose)
                }
            ) { Text("Speichern", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}


