package de.urlaubsplaner.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import de.urlaubsplaner.app.domain.tage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Feiertage
import de.urlaubsplaner.app.domain.Urlaubsrechner
import de.urlaubsplaner.app.ui.theme.Marke
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val FARBE_FEIERTAG = Color(0xFFDC2626)
private val FARBE_KOLLEGEN = Marke.Lila

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Kalender(vm: AppVM) {
    var jahrAnsicht by rememberSaveable { mutableStateOf(false) }
    var monat by remember { mutableStateOf(YearMonth.now()) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = !jahrAnsicht, onClick = { jahrAnsicht = false }, label = { Text("Monat") })
            FilterChip(selected = jahrAnsicht, onClick = { jahrAnsicht = true }, label = { Text("Jahr") })
        }
        Crossfade(targetState = jahrAnsicht, label = "kalenderansicht") { jahr ->
            if (jahr) {
                JahresAnsicht(vm, monat.year, onJahr = { monat = YearMonth.of(it, 1) }) {
                    monat = it
                    jahrAnsicht = false
                }
            } else {
                MonatsAnsicht(vm, monat) { monat = it }
            }
        }
    }
}

@Composable
private fun MonatsAnsicht(vm: AppVM, monat: YearMonth, onWechsel: (YearMonth) -> Unit) {
    val p = vm.profil ?: return
    var gewaehlt by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val land = vm.einstellungen.bundesland
    val k = vm.kontext(p)
    val heute = LocalDate.now()
    val eigene = vm.antraege.filter { it.status == AntragStatus.GENEHMIGT || it.status == AntragStatus.BEANTRAGT }
    val andere = vm.abwesenheiten.filter { it.userId != p.id }
    val krank = vm.meineKrank

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onWechsel(monat.minusMonths(1)) }) { Icon(Icons.Default.KeyboardArrowLeft, "Vormonat") }
                Text(
                    monat.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMAN) + " " + monat.year,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onWechsel(monat.plusMonths(1)) }) { Icon(Icons.Default.KeyboardArrowRight, "Nächster Monat") }
                TextButton(onClick = {
                    onWechsel(YearMonth.now())
                    gewaehlt = heute
                }) { Text("Heute") }
            }
        }
        item {
            Column {
                Row {
                    WOCHENTAGE.forEach {
                        Text(
                            it, style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                        )
                    }
                }
                val versatz = monat.atDay(1).dayOfWeek.value - 1
                val anzahl = monat.lengthOfMonth()
                val wochen = (versatz + anzahl + 6) / 7
                for (w in 0 until wochen) {
                    Row {
                        for (t in 0 until 7) {
                            val idx = w * 7 + t - versatz
                            if (idx < 0 || idx >= anzahl) {
                                Spacer(
                                    Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            } else {
                                val d = monat.atDay(idx + 1)
                                val eigenerStatus = eigene
                                    .filter { !d.isBefore(it.von) && !d.isAfter(it.bis) }
                                    .map { it.status }
                                    .let { s -> if (AntragStatus.GENEHMIGT in s) AntragStatus.GENEHMIGT else s.firstOrNull() }
                                TagZelle(
                                    d = d,
                                    krank = krank.any { !d.isBefore(it.von) && !d.isAfter(it.bis) },
                                    feiertag = Feiertage.istFeiertag(d, land),
                                    arbeitstag = Urlaubsrechner.istArbeitstag(d, k),
                                    eigenerStatus = eigenerStatus,
                                    anzahlAndere = andere.count { !d.isBefore(it.von) && !d.isAfter(it.bis) },
                                    istHeute = d == heute,
                                    istGewaehlt = d == gewaehlt,
                                    modifier = Modifier.weight(1f),
                                    onClick = { gewaehlt = d }
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Legende() }
        val d = gewaehlt
        if (d != null) {
            item {
                Karte {
                    Text(d.mitTag(), style = MaterialTheme.typography.titleMedium)
                    val feiertag = Feiertage.name(d, land)
                    if (feiertag != null) Text("Feiertag: $feiertag", color = FARBE_FEIERTAG)
                    else if (!Urlaubsrechner.istArbeitstag(d, k)) Text("Für dich kein Arbeitstag.")
                    if (krank.any { !d.isBefore(it.von) && !d.isAfter(it.bis) }) Plakette("Du: krank", Marke.Rot)
                    val liste = eigene.filter { !d.isBefore(it.von) && !d.isAfter(it.bis) }.map { "Du" to it.status } +
                        andere.filter { !d.isBefore(it.von) && !d.isAfter(it.bis) }.map { it.name to it.status }
                    if (liste.isEmpty()) {
                        Text("Niemand abwesend.")
                    } else {
                        liste.forEach { (n, s) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(n, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                StatusChip(s)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagZelle(
    d: LocalDate,
    krank: Boolean,
    feiertag: Boolean,
    arbeitstag: Boolean,
    eigenerStatus: AntragStatus?,
    anzahlAndere: Int,
    istHeute: Boolean,
    istGewaehlt: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val form = RoundedCornerShape(10.dp)
    val hintergrund = when {
        eigenerStatus == AntragStatus.GENEHMIGT -> Color(AntragStatus.GENEHMIGT.farbe)
        eigenerStatus != null -> Color(eigenerStatus.farbe).copy(alpha = 0.45f)
        krank -> Marke.Rot.copy(alpha = 0.55f)
        feiertag -> FARBE_FEIERTAG.copy(alpha = 0.15f)
        else -> Color.Transparent
    }
    val textFarbe = when {
        eigenerStatus == AntragStatus.GENEHMIGT -> Color.White
        feiertag -> FARBE_FEIERTAG
        !arbeitstag -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val rahmen = when {
        istGewaehlt -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, form)
        istHeute -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, form)
        else -> Modifier
    }
    Box(
        modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(form)
            .background(hintergrund)
            .then(rahmen)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "${d.dayOfMonth}", color = textFarbe,
            fontWeight = if (istHeute) FontWeight.Bold else FontWeight.Normal
        )
        if (anzahlAndere > 0) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(FARBE_KOLLEGEN),
                contentAlignment = Alignment.Center
            ) {
                Text("$anzahlAndere", color = Color.White, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun Legende() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendenPunkt(Color(AntragStatus.GENEHMIGT.farbe), "Dein Urlaub (genehmigt)")
        LegendenPunkt(Color(AntragStatus.BEANTRAGT.farbe).copy(alpha = 0.45f), "Dein Urlaub (beantragt)")
        LegendenPunkt(FARBE_FEIERTAG.copy(alpha = 0.3f), "Feiertag")
        LegendenPunkt(Marke.Rot.copy(alpha = 0.55f), "Du warst krank")
        LegendenPunkt(FARBE_KOLLEGEN, "Zahl = Kollegen abwesend")
        Text("Graue Zahlen: Tage, an denen du nicht arbeitest.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LegendenPunkt(farbe: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(farbe)
        )
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
    }
}


/** Jahresübersicht: 12 kleine Monate, eigene Urlaube und Krankheitstage farbig, Feiertage rot. */
@Composable
private fun JahresAnsicht(vm: AppVM, jahr: Int, onJahr: (Int) -> Unit, onMonat: (YearMonth) -> Unit) {
    val p = vm.profil ?: return
    val land = vm.einstellungen.bundesland
    val k = vm.kontext(p)
    val eigene = vm.antraege.filter { it.status == AntragStatus.GENEHMIGT || it.status == AntragStatus.BEANTRAGT }
    val andere = vm.abwesenheiten.filter { it.userId != p.id }
    val krank = vm.meineKrank
    val b = vm.bilanz(p, jahr)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onJahr(jahr - 1) }) { Icon(Icons.Default.KeyboardArrowLeft, "Vorjahr") }
                Text("$jahr", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = { onJahr(jahr + 1) }) { Icon(Icons.Default.KeyboardArrowRight, "Folgejahr") }
            }
            Text(
                "${b.genommen.tage()} genommen · ${b.geplant.tage()} geplant · ${b.beantragt.tage()} beantragt · ${b.verfuegbar.tage()} frei",
                style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise
            )
        }
        for (reihe in 0 until 4) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (spalte in 0 until 3) {
                        val m = YearMonth.of(jahr, reihe * 3 + spalte + 1)
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Marke.Flaeche.copy(alpha = 0.7f))
                                .clickable { onMonat(m) }
                                .padding(6.dp)
                        ) {
                            Text(
                                m.month.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.GERMAN),
                                style = MaterialTheme.typography.labelMedium, color = Marke.Gelb
                            )
                            val versatz = m.atDay(1).dayOfWeek.value - 1
                            val anzahl = m.lengthOfMonth()
                            for (w in 0 until (versatz + anzahl + 6) / 7) {
                                Row {
                                    for (t in 0 until 7) {
                                        val idx = w * 7 + t - versatz
                                        val zelle = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(0.5.dp)
                                        if (idx < 0 || idx >= anzahl) {
                                            Spacer(zelle)
                                        } else {
                                            val d = m.atDay(idx + 1)
                                            val st = eigene.filter { !d.isBefore(it.von) && !d.isAfter(it.bis) }.map { it.status }
                                            val farbe = when {
                                                AntragStatus.GENEHMIGT in st -> Color(AntragStatus.GENEHMIGT.farbe)
                                                AntragStatus.BEANTRAGT in st -> Color(AntragStatus.BEANTRAGT.farbe)
                                                krank.any { !d.isBefore(it.von) && !d.isAfter(it.bis) } -> Marke.Rot
                                                Feiertage.istFeiertag(d, land) -> FARBE_FEIERTAG.copy(alpha = 0.45f)
                                                andere.any { !d.isBefore(it.von) && !d.isAfter(it.bis) } -> FARBE_KOLLEGEN.copy(alpha = 0.45f)
                                                !Urlaubsrechner.istArbeitstag(d, k) -> Color.White.copy(alpha = 0.04f)
                                                else -> Color.White.copy(alpha = 0.12f)
                                            }
                                            Box(zelle.clip(RoundedCornerShape(2.dp)).background(farbe))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LegendenPunkt(Color(AntragStatus.GENEHMIGT.farbe), "Urlaub genehmigt")
                LegendenPunkt(Color(AntragStatus.BEANTRAGT.farbe), "Urlaub beantragt")
                LegendenPunkt(Marke.Rot, "Krank")
                LegendenPunkt(FARBE_FEIERTAG.copy(alpha = 0.45f), "Feiertag")
                LegendenPunkt(FARBE_KOLLEGEN.copy(alpha = 0.45f), "Kollegen im Urlaub")
                Text("Tippe auf einen Monat für Details.", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
            }
        }
    }
}


