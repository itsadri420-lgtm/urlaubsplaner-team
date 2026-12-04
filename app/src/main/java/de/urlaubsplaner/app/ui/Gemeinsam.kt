package de.urlaubsplaner.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.AntragStatus
import de.urlaubsplaner.app.domain.tage
import de.urlaubsplaner.app.ui.theme.Marke
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DatumsStil
import java.util.Locale

private val DATUM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private const val MS_PRO_TAG = 86_400_000L

fun LocalDate.kurz(): String = format(DATUM)

fun LocalDate.mitTag(): String =
    dayOfWeek.getDisplayName(DatumsStil.SHORT, Locale.GERMAN) + ", " + format(DATUM)

fun zeitraum(von: LocalDate, bis: LocalDate): String =
    if (von == bis) von.mitTag() else "${von.mitTag()} – ${bis.mitTag()}"

val WOCHENTAGE = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

fun initialen(name: String): String =
    name.trim().split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "?" }

fun farbeAus(hex: String, standard: Color = Marke.Blau): Color =
    try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: Exception) {
        standard
    }

private val AVATAR_FARBEN = listOf(Marke.Blau, Marke.Cyan, Marke.Lila, Marke.Gruen, Marke.Orange, Color(0xFFEC4899))

fun farbeFuerName(name: String): Color = AVATAR_FARBEN[(name.hashCode() and 0x7fffffff) % AVATAR_FARBEN.size]

// ------------------------------------------------------------ Design-Bausteine

/** Dunkler Verlauf mit langsam wandernden Lichtpunkten. */
@Composable
fun Hintergrund(inhalt: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "hintergrund")
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "phase"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Marke.Navy2, Marke.Navy)))
            .drawBehind {
                val w = size.width
                val h = size.height
                val a = Offset(w * (0.1f + 0.3f * phase), h * 0.08f)
                drawCircle(
                    Brush.radialGradient(listOf(Marke.Blau.copy(alpha = 0.32f), Color.Transparent), center = a, radius = w * 0.85f),
                    radius = w * 0.85f, center = a
                )
                val b = Offset(w * (0.95f - 0.3f * phase), h * 0.9f)
                drawCircle(
                    Brush.radialGradient(listOf(Marke.Gelb.copy(alpha = 0.10f), Color.Transparent), center = b, radius = w * 0.7f),
                    radius = w * 0.7f, center = b
                )
            },
        content = inhalt
    )
}

/** Glas-Karte mit leuchtendem Rand. */
@Composable
fun Karte(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    akzent: Color = Marke.Blau,
    inhalt: @Composable ColumnScope.() -> Unit
) {
    val form = RoundedCornerShape(22.dp)
    var m = modifier
        .fillMaxWidth()
        .clip(form)
        .background(Brush.linearGradient(listOf(Marke.Flaeche.copy(alpha = 0.94f), Marke.Navy2.copy(alpha = 0.88f))))
        .border(
            1.dp,
            Brush.linearGradient(listOf(akzent.copy(alpha = 0.6f), Color.White.copy(alpha = 0.05f), akzent.copy(alpha = 0.18f))),
            form
        )
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(
        m
            .padding(16.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = inhalt
    )
}

/** Kleine Überschrift in Gelb. */
@Composable
fun Abschnitt(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(Locale.GERMAN),
        style = MaterialTheme.typography.labelSmall,
        color = Marke.Gelb,
        modifier = modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
fun Avatar(name: String, farbe: Color = farbeFuerName(name), groesse: Dp = 44.dp, emoji: String? = null) {
    Box(
        Modifier
            .size(groesse)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(farbe, farbe.copy(alpha = 0.5f)))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            emoji ?: initialen(name),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (groesse.value * if (emoji != null) 0.5f else 0.38f).sp
        )
    }
}

@Composable
fun Plakette(text: String, farbe: Color) {
    Surface(color = farbe.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
        Text(
            text,
            color = farbe,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun StatusChip(s: AntragStatus) = Plakette(s.anzeige, Color(s.farbe))

/** Zahl, die beim Ändern hoch- oder runterzählt. */
@Composable
fun AnimierteZahl(wert: Int, style: TextStyle, modifier: Modifier = Modifier, farbe: Color = Color.Unspecified) {
    val angezeigt by animateIntAsState(wert, tween(900, easing = FastOutSlowInEasing), label = "zahl")
    Text("$angezeigt", style = style, color = farbe, modifier = modifier)
}

/** Urlaubstage (auch halbe) mit Zähl-Animation, z. B. "7" oder "7,5". */
@Composable
fun AnimierteTage(wert: Double, style: TextStyle, modifier: Modifier = Modifier, farbe: Color = Color.Unspecified) {
    val angezeigt by animateFloatAsState(wert.toFloat(), tween(900, easing = FastOutSlowInEasing), label = "tage")
    val gerundet = Math.round(angezeigt * 2) / 2.0
    Text(gerundet.tage(), style = style, color = farbe, modifier = modifier)
}

/** Ring, der den Anteil der freien Urlaubstage zeigt. */
@Composable
fun UrlaubsRing(verfuegbar: Double, gesamt: Double, modifier: Modifier = Modifier, dicke: Dp = 12.dp) {
    val ziel = if (gesamt <= 0.0) 0f else (verfuegbar / gesamt).toFloat().coerceIn(0f, 1f)
    val anteil by animateFloatAsState(ziel, tween(1300, easing = FastOutSlowInEasing), label = "ring")
    Canvas(modifier) {
        val st = dicke.toPx()
        val d = size.minDimension - st
        val oben = Offset((size.width - d) / 2, (size.height - d) / 2)
        drawArc(
            color = Color.White.copy(alpha = 0.08f), startAngle = -90f, sweepAngle = 360f, useCenter = false,
            topLeft = oben, size = Size(d, d), style = Stroke(st, cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.sweepGradient(listOf(Marke.Cyan, Marke.Blau, Marke.Gelb, Marke.Cyan)),
            startAngle = -90f, sweepAngle = 360f * anteil, useCenter = false,
            topLeft = oben, size = Size(d, d), style = Stroke(st, cap = StrokeCap.Round)
        )
    }
}

/** Blendet Inhalte beim ersten Anzeigen weich ein (gestaffelt nach Index). */
@Composable
fun Erscheinen(index: Int = 0, inhalt: @Composable () -> Unit) {
    val zustand = remember { MutableTransitionState(false).apply { targetState = true } }
    val verzoegerung = index.coerceIn(0, 8) * 45
    AnimatedVisibility(
        visibleState = zustand,
        enter = fadeIn(tween(380, delayMillis = verzoegerung)) +
            slideInVertically(tween(380, delayMillis = verzoegerung)) { it / 5 }
    ) {
        inhalt()
    }
}

@Composable
fun Warnung(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(14.dp),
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
        color = Marke.Blau.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = Marke.BlauHell, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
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

/** Animiertes Logo (drehender Farbring). */
@Composable
fun Logo(groesse: Dp = 96.dp) {
    val t = rememberInfiniteTransition(label = "logo")
    val winkel by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "winkel"
    )
    Box(Modifier.size(groesse), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val st = 6.dp.toPx()
            val d = size.minDimension - st
            drawArc(
                brush = Brush.sweepGradient(listOf(Marke.Blau, Marke.Cyan, Marke.Gelb, Marke.Blau)),
                startAngle = winkel, sweepAngle = 290f, useCenter = false,
                topLeft = Offset(st / 2, st / 2), size = Size(d, d), style = Stroke(st, cap = StrokeCap.Round)
            )
        }
        Text("☀", fontSize = (groesse.value * 0.4f).sp, color = Marke.Gelb)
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

/** Öffnet die Kalender-App mit einem ganztägigen Urlaubstermin zum Speichern. */
fun kalenderEintragen(c: Context, a: Antrag, titel: String = "Urlaub") {
    val start = a.von.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    val ende = a.bis.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    val i = Intent(Intent.ACTION_INSERT)
        .setData(android.provider.CalendarContract.Events.CONTENT_URI)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, ende)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        .putExtra(android.provider.CalendarContract.Events.TITLE, titel)
        .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, a.nachricht)
        .putExtra(android.provider.CalendarContract.Events.AVAILABILITY, android.provider.CalendarContract.Events.AVAILABILITY_FREE)
    try {
        c.startActivity(i)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(c, "Keine Kalender-App gefunden", Toast.LENGTH_LONG).show()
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

fun dateiUri(c: Context, f: File): Uri =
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


