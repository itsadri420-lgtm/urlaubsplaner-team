package de.urlaubsplaner.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Feiertage
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun Dashboard(vm: AppVM, navi: Navi, onTeam: () -> Unit, onAntraege: () -> Unit) {
    val p = vm.profil ?: return
    val jahr = vm.jahr
    val b = vm.bilanz(p, jahr)
    val heute = LocalDate.now()
    val land = vm.einstellungen.bundesland

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Erscheinen(0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hallo ${p.anzeigeName.substringBefore(' ')}", style = MaterialTheme.typography.headlineSmall)
                        val unter = when {
                            p.istAdmin -> "Admin"
                            p.istChef -> "Chef · ${vm.gruppenVonChef(p.id).size} Gruppen"
                            else -> vm.gruppeInfo?.let { "${it.emoji} ${it.name}" } ?: "Mitarbeiter"
                        }
                        Text(unter, color = Marke.TextLeise)
                    }
                    IconButton(onClick = { vm.neuLaden() }) { Icon(Icons.Default.Refresh, "Aktualisieren") }
                }
            }
        }

        item {
            Erscheinen(1) {
                Karte(akzent = Marke.Gelb) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                            UrlaubsRing(b.verfuegbar, b.gesamt, Modifier.size(132.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AnimierteTage(b.verfuegbar, MaterialTheme.typography.displaySmall)
                                Text("Tage frei", style = MaterialTheme.typography.labelMedium, color = Marke.TextLeise)
                            }
                        }
                        Column(Modifier.padding(start = 16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { vm.jahr = jahr - 1 }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.KeyboardArrowLeft, "Vorjahr")
                                }
                                Text("$jahr", style = MaterialTheme.typography.titleLarge, color = Marke.Gelb)
                                IconButton(onClick = { vm.jahr = jahr + 1 }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.KeyboardArrowRight, "Folgejahr")
                                }
                            }
                            Text("von ${b.gesamt.tage()} Tagen", color = Marke.TextLeise)
                            if (b.uebertrag > 0) Text("inkl. ${b.uebertrag.tage()} Resturlaub", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                            if (b.krankGutgeschrieben > 0) {
                                Text("+${b.krankGutgeschrieben.tage()} gutgeschrieben (krank im Urlaub)", style = MaterialTheme.typography.bodySmall, color = Marke.Gruen)
                            }
                            if (b.beantragt > 0) {
                                Text(
                                    "Nach offenen Anträgen: ${b.nachOffenen.tage()}",
                                    style = MaterialTheme.typography.bodySmall, color = Marke.Gelb
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Erscheinen(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kachel("Genommen", b.genommen, Marke.Cyan, Modifier.weight(1f))
                    Kachel("Geplant", b.geplant, Marke.Gruen, Modifier.weight(1f))
                    Kachel("Beantragt", b.beantragt, Marke.Gelb, Modifier.weight(1f))
                    Kachel("Krank", vm.krankTage(p, jahr), Marke.Rot, Modifier.weight(1f))
                }
            }
        }
        if (b.nachOffenen < 0) {
            item { Warnung("Deine offenen Anträge übersteigen die verfügbaren Tage um ${(-b.nachOffenen).tage()}.") }
        }
        val vd = b.verfallDatum
        if (b.drohtVerfall > 0 && vd != null) {
            item {
                Warnung(
                    "${b.drohtVerfall.tage()} Tage Resturlaub sind noch nicht verplant und verfallen am ${vd.kurz()}. " +
                        "Plane sie vorher ein!"
                )
            }
        }
        if (b.verfallen > 0 && vd != null) {
            item { Hinweis("${b.verfallen.tage()} Tage Resturlaub sind am ${vd.kurz()} verfallen.") }
        }

        if (p.istChef || p.istAdmin) {
            val leute = if (p.istAdmin) vm.personen.filter { it.istAktiv } else vm.mitarbeiterVonChef(p.id)
            val urlaubHeute = leute.filter { vm.istImUrlaubAm(it, heute) }
            val krankHeute = leute.filter { vm.istKrankAm(it, heute) }
            val offen = vm.verwalteteAntraege.count { it.status == AntragStatus.BEANTRAGT }
            item {
                Erscheinen(3) {
                    Karte(onClick = onTeam, akzent = Marke.Cyan) {
                        Abschnitt("Team heute")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Kachel("Im Team", leute.size, Marke.BlauHell, Modifier.weight(1f))
                            Kachel("Urlaub", urlaubHeute.size, Marke.Gruen, Modifier.weight(1f))
                            Kachel("Krank", krankHeute.size, Marke.Rot, Modifier.weight(1f))
                            Kachel("Offen", offen, Marke.Gelb, Modifier.weight(1f))
                        }
                        (urlaubHeute.map { it to "Urlaub" } + krankHeute.map { it to "Krank" }).forEach { (person, grund) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Avatar(person.anzeigeName, groesse = 32.dp)
                                Text(person.anzeigeName, Modifier.padding(start = 10.dp).weight(1f))
                                Plakette(grund, if (grund == "Krank") Marke.Rot else Marke.Gruen)
                            }
                        }
                        if (offen > 0) Text("$offen Anträge warten auf deine Entscheidung →", color = Marke.Gelb)
                    }
                }
            }
        }

        val neu = vm.antraege.filter {
            val e = it.entschiedenAm
            e != null && !e.isBefore(heute.minusDays(14)) &&
                (it.status == AntragStatus.GENEHMIGT || it.status == AntragStatus.ABGELEHNT || it.status == AntragStatus.ZURUECKGEZOGEN)
        }
        if (neu.isNotEmpty()) {
            item {
                Erscheinen(4) {
                    Karte(onClick = onAntraege, akzent = Marke.Gelb) {
                        Abschnitt("Neuigkeiten")
                        neu.forEach { a ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(zeitraum(a.von, a.bis), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                StatusChip(a.status)
                            }
                        }
                    }
                }
            }
        }

        item {
            val naechster = vm.antraege
                .filter { it.status == AntragStatus.GENEHMIGT && !it.bis.isBefore(heute) }
                .minByOrNull { it.von }
            Erscheinen(5) {
                Karte {
                    Abschnitt("Nächster Urlaub")
                    if (naechster == null) {
                        Text("Noch kein genehmigter Urlaub geplant.", color = Marke.TextLeise)
                    } else {
                        Text(zeitraum(naechster.von, naechster.bis), style = MaterialTheme.typography.titleMedium)
                        if (naechster.von.isAfter(heute)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                AnimierteZahl(
                                    ChronoUnit.DAYS.between(heute, naechster.von).toInt(),
                                    MaterialTheme.typography.headlineMedium, farbe = Marke.Gelb
                                )
                                Text(" Tage noch", Modifier.padding(bottom = 4.dp), color = Marke.TextLeise)
                            }
                        } else {
                            Text("Du bist gerade im Urlaub. Erhol dich gut!", color = Marke.Gruen)
                        }
                    }
                }
            }
        }

        val offeneEigene = vm.antraege.filter { it.status == AntragStatus.BEANTRAGT }
        if (offeneEigene.isNotEmpty()) {
            item {
                Erscheinen(6) {
                    Karte(onClick = onAntraege) {
                        Abschnitt("Deine offenen Anträge")
                        offeneEigene.forEach { Text("• ${zeitraum(it.von, it.bis)}") }
                    }
                }
            }
        }

        if (!p.istChef && !p.istAdmin) {
            item {
                val bald = vm.abwesenheiten.filter {
                    it.userId != p.id && !it.bis.isBefore(heute) && !it.von.isAfter(heute.plusDays(30))
                }
                Erscheinen(7) {
                    Karte {
                        Abschnitt("Kollegen weg (30 Tage)")
                        if (bald.isEmpty()) {
                            Text("Niemand.", color = Marke.TextLeise)
                        } else {
                            bald.forEach { a ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(a.name, groesse = 32.dp)
                                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                        Text(a.name, fontWeight = FontWeight.SemiBold)
                                        Text("${a.von.kurz()} – ${a.bis.kurz()}", style = MaterialTheme.typography.bodySmall, color = Marke.TextLeise)
                                    }
                                    StatusChip(a.status)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            val feiertage = (Feiertage.fuer(heute.year, land) + Feiertage.fuer(heute.year + 1, land))
                .entries.filter { !it.key.isBefore(heute) }.sortedBy { it.key }.take(3)
            Erscheinen(8) {
                Karte(akzent = Marke.Lila) {
                    Abschnitt("Nächste Feiertage · ${land.kuerzel}")
                    feiertage.forEach {
                        Row {
                            Text(it.value, Modifier.weight(1f))
                            Text(it.key.mitTag(), color = Marke.TextLeise)
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = { navi.oeffnen(Ansicht.Formular(null, null)) },
                colors = ButtonDefaults.buttonColors(containerColor = Marke.Gelb, contentColor = Marke.Navy),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Urlaub beantragen", Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Kachel(titel: String, wert: Double, farbe: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(farbe.copy(alpha = 0.10f))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimierteTage(wert, MaterialTheme.typography.titleLarge, farbe = farbe)
        Text(titel, style = MaterialTheme.typography.labelSmall, color = Marke.TextLeise, maxLines = 1)
    }
}

@Composable
fun Kachel(titel: String, wert: Int, farbe: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(farbe.copy(alpha = 0.10f))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimierteZahl(wert, MaterialTheme.typography.titleLarge, farbe = farbe)
        Text(titel, style = MaterialTheme.typography.labelSmall, color = Marke.TextLeise, maxLines = 1)
    }
}


