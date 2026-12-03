package de.urlaubsplaner.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Feiertage
import de.urlaubsplaner.app.domain.Profil
import de.urlaubsplaner.app.domain.Regeln
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/** Team-Plan: alle Mitarbeiter untereinander, Tage nebeneinander – wer ist wann weg? */
@Composable
fun TeamPlan(vm: AppVM, leute: List<Profil>) {
    val c = LocalContext.current
    var monat by remember { mutableStateOf(YearMonth.now()) }
    val land = vm.einstellungen.bundesland
    val heute = LocalDate.now()
    val tageImMonat = (1..monat.lengthOfMonth()).map { monat.atDay(it) }
    val zelle = 18.dp
    val quer = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monat = monat.minusMonths(1) }) { Icon(Icons.Default.KeyboardArrowLeft, "Vormonat") }
            Text(
                monat.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN) + " " + monat.year,
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { monat = monat.plusMonths(1) }) { Icon(Icons.Default.KeyboardArrowRight, "Nächster Monat") }
        }
        if (leute.isEmpty()) {
            Hinweis("Noch keine Mitarbeiter im Team.")
        } else {
            Karte(akzent = Marke.Cyan) {
                Row {
                    Column(Modifier.width(96.dp)) {
                        Spacer(Modifier.height(zelle + 4.dp))
                        leute.forEach { p ->
                            Text(
                                p.anzeigeName, maxLines = 1, fontSize = 12.sp,
                                modifier = Modifier
                                    .height(zelle + 4.dp)
                                    .padding(end = 6.dp)
                            )
                        }
                    }
                    Column(Modifier.horizontalScroll(quer)) {
                        Row {
                            tageImMonat.forEach { d ->
                                val wochenende = d.dayOfWeek.value >= 6
                                Text(
                                    "${d.dayOfMonth}", fontSize = 9.sp, textAlign = TextAlign.Center,
                                    color = when {
                                        d == heute -> Marke.Gelb
                                        Feiertage.istFeiertag(d, land) -> Marke.Rot
                                        wochenende -> Marke.TextLeise.copy(alpha = 0.5f)
                                        else -> Marke.TextLeise
                                    },
                                    fontWeight = if (d == heute) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .width(zelle + 2.dp)
                                        .height(zelle + 4.dp)
                                )
                            }
                        }
                        leute.forEach { p ->
                            val k = vm.kontext(p)
                            val antraege = vm.antraegeVon(p).filter {
                                it.status == AntragStatus.GENEHMIGT || it.status == AntragStatus.BEANTRAGT
                            }
                            val krank = vm.krankVon(p)
                            Row(Modifier.height(zelle + 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                tageImMonat.forEach { d ->
                                    val st = antraege.filter { !d.isBefore(it.von) && !d.isAfter(it.bis) }.map { it.status }
                                    val farbe = when {
                                        krank.any { !d.isBefore(it.von) && !d.isAfter(it.bis) } -> Marke.Rot
                                        AntragStatus.GENEHMIGT in st -> Color(AntragStatus.GENEHMIGT.farbe)
                                        AntragStatus.BEANTRAGT in st -> Color(AntragStatus.BEANTRAGT.farbe)
                                        !Urlaubsrechner.istArbeitstag(d, k) -> Color.White.copy(alpha = 0.03f)
                                        else -> Color.White.copy(alpha = 0.10f)
                                    }
                                    Box(
                                        Modifier
                                            .padding(1.dp)
                                            .size(zelle)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(farbe)
                                    )
                                }
                            }
                        }
                        Row {
                            tageImMonat.forEach { d ->
                                val weg = leute.count { p ->
                                    vm.istKrankAm(p, d) || vm.antraegeVon(p).any {
                                        (it.status == AntragStatus.GENEHMIGT || it.status == AntragStatus.BEANTRAGT) &&
                                            !d.isBefore(it.von) && !d.isAfter(it.bis)
                                    }
                                }
                                Text(
                                    if (weg > 0) "$weg" else "", fontSize = 9.sp, textAlign = TextAlign.Center,
                                    color = Marke.Gelb, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(zelle + 2.dp)
                                )
                            }
                        }
                    }
                }
                Text("Unterste Zeile: so viele sind an dem Tag weg.", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Plakette("Urlaub", Color(AntragStatus.GENEHMIGT.farbe))
                Plakette("Beantragt", Color(AntragStatus.BEANTRAGT.farbe))
                Plakette("Krank", Marke.Rot)
            }
        }
        Karte {
            Abschnitt("Export")
            Text(
                "Excel-Datei mit Urlaubskonto, allen Urlauben und Krankmeldungen für ${vm.jahr}.",
                style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
            )
            Button(
                enabled = leute.isNotEmpty(),
                onClick = { vm.excelExport(leute, vm.jahr) { f -> dateiTeilen(c, f, XLSX, "Excel-Liste senden") } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Excel-Liste ${vm.jahr} erstellen") }
        }
    }
}

/** Regeln für Resturlaub einstellen. chefId = null: allgemeine Regeln (Admin, gelten auch für Chefs). */
@Composable
fun RegelnBereich(vm: AppVM, chefId: String?, leute: List<Profil>) {
    val c = LocalContext.current
    val aktuell = if (chefId == null) vm.einstellungen.regeln else vm.chefRegeln[chefId] ?: vm.einstellungen.regeln
    var auto by remember(aktuell) { mutableStateOf(aktuell.uebertragAuto) }
    var tag by remember(aktuell) { mutableStateOf(aktuell.verfallTag.toString()) }
    var monat by remember(aktuell) { mutableStateOf(aktuell.verfallMonat) }
    var max by remember(aktuell) { mutableStateOf(aktuell.maxUebertrag?.toString() ?: "") }
    val darf = vm.profil?.istAdmin == true || vm.profil?.id == chefId
    val jahr = LocalDate.now().year
    val monate = (1..12).toList()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Karte(akzent = Marke.Gelb) {
            Abschnitt(if (chefId == null) "Allgemeine Regeln (auch für Chefs)" else "Regeln für dein Team")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Resturlaub automatisch übertragen", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Nicht genommener Urlaub geht automatisch ins nächste Jahr.",
                        style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                    )
                }
                Switch(checked = auto, onCheckedChange = { auto = it }, enabled = darf)
            }
            if (auto) {
                Text("Resturlaub verfällt am", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        tag, { tag = it.filter(Char::isDigit).take(2) },
                        label = { Text("Tag") }, singleLine = true, enabled = darf,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(90.dp)
                    )
                    Box(Modifier.weight(1f)) {
                        Auswahl("Monat", monat, monate, { java.time.Month.of(it).getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN) }) {
                            monat = it
                        }
                    }
                }
                OutlinedTextField(
                    max, { max = it.filter(Char::isDigit).take(3) },
                    label = { Text("Höchstens übertragbar (Tage, leer = alle)") }, singleLine = true, enabled = darf,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (darf) {
                Button(
                    onClick = {
                        val t = tag.toIntOrNull()
                        if (auto && (t == null || t !in 1..31)) {
                            vm.meldung = "Bitte einen gültigen Tag (1–31) eingeben."
                        } else {
                            vm.regelnSpeichern(chefId, Regeln(auto, monat, t ?: 31, max.toIntOrNull()))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Regeln speichern") }
            }
            if (chefId != null && vm.chefRegeln[chefId] == null) {
                Text(
                    "Noch keine eigenen Regeln gespeichert – es gelten die allgemeinen Regeln vom Admin.",
                    style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
                )
            }
        }
        Karte(akzent = Marke.Cyan) {
            Abschnitt("Gut zu wissen")
            Text(
                "• Gesetzlich (§ 7 Bundesurlaubsgesetz) muss Urlaub im laufenden Jahr genommen werden. " +
                    "Ein Übertrag ist bis zum 31.03. des Folgejahres üblich, Tarif- oder Arbeitsvertrag können anderes regeln.\n" +
                    "• Urlaub verfällt in der Regel nur, wenn der Arbeitgeber rechtzeitig und konkret auf den drohenden Verfall " +
                    "hingewiesen hat (Bundesarbeitsgericht 2019). Die App zeigt Mitarbeitern den Verfall an und erinnert sie " +
                    "30 und 7 Tage vorher. Für einen schriftlichen Hinweis nutze unten „Per E-Mail hinweisen“.\n" +
                    "• Krankheitstage mit Nachweis während eines genehmigten Urlaubs werden automatisch gutgeschrieben (§ 9 BUrlG).\n" +
                    "• Keine Rechtsberatung – im Zweifel Arbeitsvertrag/Tarifvertrag prüfen.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        val gefaehrdet = leute.map { it to vm.bilanz(it, jahr) }.filter { it.second.drohtVerfall > 0 }
        if (leute.isNotEmpty()) {
            Karte(akzent = Marke.Orange) {
                Abschnitt("Resturlaub verfällt bald ($jahr)")
                if (gefaehrdet.isEmpty()) Text("Bei niemandem droht ein Verfall.", color = Marke.TextLeise)
                gefaehrdet.forEach { (p, b) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.anzeigeName, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${b.drohtVerfall.tage()} Tage verfallen am ${b.verfallDatum?.kurz()}",
                                style = MaterialTheme.typography.bodySmall, color = Marke.Orange
                            )
                        }
                        TextButton(onClick = {
                            mailSchreiben(
                                c, p.email, "Hinweis: Resturlaub verfällt am ${b.verfallDatum?.kurz()}",
                                "Hallo ${p.name},\n\ndu hast noch ${b.drohtVerfall.tage()} Tage Resturlaub aus dem Vorjahr, " +
                                    "die noch nicht verplant sind. Diese Tage verfallen am ${b.verfallDatum?.kurz()}, " +
                                    "wenn sie bis dahin nicht genommen werden.\n\nBitte beantrage den Urlaub rechtzeitig im Urlaubsplaner.\n\nViele Grüße"
                            )
                        }) { Text("Per E-Mail hinweisen") }
                    }
                }
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}


