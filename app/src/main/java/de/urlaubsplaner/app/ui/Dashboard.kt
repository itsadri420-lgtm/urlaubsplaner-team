package de.urlaubsplaner.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.Feiertage
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun Dashboard(vm: AppVM, onNeu: () -> Unit, onAdmin: () -> Unit, onAntraege: () -> Unit) {
    val p = vm.profil ?: return
    val jahr = vm.jahr
    val b = vm.eigeneBilanz(jahr) ?: return
    val heute = LocalDate.now()
    val land = vm.einstellungen.bundesland

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Hallo ${p.anzeigeName.substringBefore(' ')}",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
                    )
                    Text(p.abteilung.ifBlank { "Deine Urlaubsübersicht" }, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = { vm.jahr = jahr - 1 }) { Icon(Icons.Default.KeyboardArrowLeft, "Vorjahr") }
                Text("$jahr", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { vm.jahr = jahr + 1 }) { Icon(Icons.Default.KeyboardArrowRight, "Folgejahr") }
                IconButton(onClick = { vm.neuLaden() }) { Icon(Icons.Default.Refresh, "Aktualisieren") }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Noch verfügbar $jahr", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${b.verfuegbar} Tage",
                        style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold
                    )
                    if (b.beantragt > 0) {
                        Text("Wenn alle offenen Anträge genehmigt werden: ${b.nachOffenen} Tage")
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kachel("Jahresanspruch", "${b.anspruch}", Modifier.weight(1f))
                Kachel("Resturlaub Vorjahr", "${b.uebertrag}", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kachel("Genommen", "${b.genommen}", Modifier.weight(1f))
                Kachel("Genehmigt, geplant", "${b.geplant}", Modifier.weight(1f))
                Kachel("Beantragt (offen)", "${b.beantragt}", Modifier.weight(1f))
            }
        }
        if (b.nachOffenen < 0) {
            item { Warnung("Deine offenen Anträge übersteigen die verfügbaren Tage um ${-b.nachOffenen}.") }
        }

        if (p.istAdmin) {
            val offen = vm.alleAntraege.count { it.status == AntragStatus.BEANTRAGT }
            val wartend = vm.alleProfile.count { it.status == "wartend" || it.status == "freigegeben" }
            if (offen + wartend > 0) {
                item {
                    Karte(onClick = onAdmin) {
                        Text("Admin: Das wartet auf dich", style = MaterialTheme.typography.titleMedium)
                        if (offen > 0) Text("• $offen offene Urlaubsanträge")
                        if (wartend > 0) Text("• $wartend Mitarbeiter warten auf Freigabe")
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
                Karte(onClick = onAntraege) {
                    Text("Neuigkeiten", style = MaterialTheme.typography.titleMedium)
                    neu.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(zeitraum(a.von, a.bis), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            StatusChip(a.status)
                        }
                    }
                }
            }
        }

        item {
            val naechster = vm.antraege
                .filter { it.status == AntragStatus.GENEHMIGT && !it.bis.isBefore(heute) }
                .minByOrNull { it.von }
            Karte {
                Text("Nächster Urlaub", style = MaterialTheme.typography.titleMedium)
                if (naechster == null) {
                    Text("Noch kein genehmigter Urlaub geplant.")
                } else {
                    Text(zeitraum(naechster.von, naechster.bis), fontWeight = FontWeight.SemiBold)
                    if (naechster.von.isAfter(heute)) {
                        Text("in ${ChronoUnit.DAYS.between(heute, naechster.von)} Tagen")
                    } else {
                        Text("Du bist gerade im Urlaub. Erhol dich gut!")
                    }
                }
            }
        }

        val offeneEigene = vm.antraege.filter { it.status == AntragStatus.BEANTRAGT }
        if (offeneEigene.isNotEmpty()) {
            item {
                Karte(onClick = onAntraege) {
                    Text("Deine offenen Anträge", style = MaterialTheme.typography.titleMedium)
                    offeneEigene.forEach { Text("• ${zeitraum(it.von, it.bis)}") }
                }
            }
        }

        item {
            val bald = vm.abwesenheiten.filter {
                it.userId != p.id && !it.bis.isBefore(heute) && !it.von.isAfter(heute.plusDays(30))
            }
            Karte {
                Text("Kollegen abwesend (nächste 30 Tage)", style = MaterialTheme.typography.titleMedium)
                if (bald.isEmpty()) {
                    Text("Niemand.")
                } else {
                    bald.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.name, fontWeight = FontWeight.SemiBold)
                                Text("${a.von.kurz()} – ${a.bis.kurz()}", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusChip(a.status)
                        }
                    }
                }
            }
        }

        item {
            val feiertage = (Feiertage.fuer(heute.year, land) + Feiertage.fuer(heute.year + 1, land))
                .entries.filter { !it.key.isBefore(heute) }.sortedBy { it.key }.take(3)
            Karte {
                Text("Nächste Feiertage (${land.anzeige})", style = MaterialTheme.typography.titleMedium)
                feiertage.forEach { Text("${it.key.mitTag()}: ${it.value}") }
            }
        }

        item {
            Button(onClick = onNeu, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Neuen Urlaub beantragen", Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
fun Kachel(titel: String, wert: String, modifier: Modifier = Modifier) {
    ElevatedCard(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(wert, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(titel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

