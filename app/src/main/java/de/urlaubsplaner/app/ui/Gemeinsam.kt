package de.urlaubsplaner.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.urlaubsplaner.app.domain.AntragStatus
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val DATUM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private const val MS_PRO_TAG = 86_400_000L

fun LocalDate.kurz(): String = format(DATUM)

fun LocalDate.mitTag(): String =
    dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN) + ", " + format(DATUM)

fun zeitraum(von: LocalDate, bis: LocalDate): String =
    if (von == bis) von.mitTag() else "${von.mitTag()} – ${bis.mitTag()}"

val WOCHENTAGE = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

@Composable
fun Karte(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    inhalt: @Composable ColumnScope.() -> Unit
) {
    val m = modifier.fillMaxWidth()
    val innen: @Composable () -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = inhalt)
    }
    if (onClick != null) {
        ElevatedCard(onClick = onClick, modifier = m) { innen() }
    } else {
        ElevatedCard(modifier = m) { innen() }
    }
}

@Composable
fun StatusChip(s: AntragStatus) {
    Surface(color = Color(s.farbe).copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
        Text(
            s.anzeige,
            color = Color(s.farbe),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun Warnung(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Warning, contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp)
            )
            Text(
                text, color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

@Composable
fun Hinweis(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Info, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp)
            )
            Text(
                text, color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatumDialog(start: LocalDate?, onOk: (LocalDate) -> Unit, onAbbruch: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (start ?: LocalDate.now()).toEpochDay() * MS_PRO_TAG
    )
    DatePickerDialog(
        onDismissRequest = onAbbruch,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) onOk(LocalDate.ofEpochDay(Math.floorDiv(ms, MS_PRO_TAG)))
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onAbbruch) { Text("Abbrechen") } }
    ) {
        DatePicker(state = state)
    }
}

@Composable
fun <T> Auswahl(label: String, wert: T, optionen: List<T>, text: (T) -> String, onWahl: (T) -> Unit) {
    var offen by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { offen = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${text(wert)}")
        }
        DropdownMenu(expanded = offen, onDismissRequest = { offen = false }) {
            optionen.forEach { o ->
                DropdownMenuItem(text = { Text(text(o)) }, onClick = {
                    onWahl(o)
                    offen = false
                })
            }
        }
    }
}

// ------------------------------------------------------------ Teilen, E-Mail, Dateien

fun mailSchreiben(c: Context, an: String, betreff: String, text: String) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(an))
        .putExtra(Intent.EXTRA_SUBJECT, betreff)
        .putExtra(Intent.EXTRA_TEXT, text)
    try {
        c.startActivity(i)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(c, "Keine E-Mail-App gefunden", Toast.LENGTH_LONG).show()
    }
}

fun textTeilen(c: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    c.startActivity(Intent.createChooser(i, "Teilen"))
}

fun kopieren(c: Context, text: String) {
    val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Text", text))
    Toast.makeText(c, "Kopiert", Toast.LENGTH_SHORT).show()
}

private fun dateiUri(c: Context, f: File): Uri =
    FileProvider.getUriForFile(c, c.packageName + ".fileprovider", f)

fun dateiTeilen(c: Context, f: File, mime: String, titel: String) {
    val i = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, dateiUri(c, f))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    c.startActivity(Intent.createChooser(i, titel))
}

fun dateiOeffnen(c: Context, f: File, mime: String) {
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(dateiUri(c, f), mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        c.startActivity(i)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(c, "Keine App zum Öffnen gefunden – bitte Teilen nutzen", Toast.LENGTH_LONG).show()
    }
}

