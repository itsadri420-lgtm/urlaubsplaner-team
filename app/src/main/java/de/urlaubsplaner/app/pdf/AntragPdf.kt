package de.urlaubsplaner.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import de.urlaubsplaner.app.domain.Antrag
import de.urlaubsplaner.app.domain.Profil
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Erstellt den Urlaubsantrag als A4-PDF:
 * eigenes Hintergrundbild über die ganze Seite, links eine halbdurchsichtige Spalte
 * mit den Angaben als Tabelle, darunter Unterschrift und Genehmigungsfeld.
 * Die rechte Bildhälfte bleibt frei.
 */
object AntragPdf {

    private const val B = 595
    private const val H = 842
    private val DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun hintergrundDatei(c: Context) = File(c.filesDir, "pdf_hintergrund.jpg")

    fun hintergrundSpeichern(c: Context, uri: Uri) {
        val ein = c.contentResolver.openInputStream(uri) ?: throw IOException("Bild konnte nicht gelesen werden")
        ein.use { input -> hintergrundDatei(c).outputStream().use { input.copyTo(it) } }
    }

    fun hintergrundEntfernen(c: Context) {
        hintergrundDatei(c).delete()
    }

    fun erstellen(c: Context, a: Antrag, p: Profil, tage: Int, mitBild: Boolean, team: String): File {
        val doc = PdfDocument()
        val seite = doc.startPage(PdfDocument.PageInfo.Builder(B, H, 1).create())
        val cv = seite.canvas
        zeichneHintergrund(c, cv, mitBild)
        zeichneSpalte(cv, a, p, tage, team)
        doc.finishPage(seite)
        val ordner = File(c.cacheDir, "pdf").apply { mkdirs() }
        val sauber = p.anzeigeName.replace(Regex("[^A-Za-z0-9ÄÖÜäöüß]+"), "_").trim('_')
        val datei = File(ordner, "Urlaubsantrag_${sauber}_${a.von}.pdf")
        try {
            datei.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return datei
    }

    private fun ladeBild(datei: File): Bitmap? {
        if (!datei.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(datei.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= B * 2 && o.outHeight / (s * 2) >= H * 2) s *= 2
        return BitmapFactory.decodeFile(datei.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun zeichneHintergrund(c: Context, cv: Canvas, mitBild: Boolean) {
        val bmp = if (mitBild) ladeBild(hintergrundDatei(c)) else null
        if (bmp != null) {
            val ziel = B.toFloat() / H
            val quelle = bmp.width.toFloat() / bmp.height
            val src = if (quelle > ziel) {
                val w = (bmp.height * ziel).toInt()
                val x = (bmp.width - w) / 2
                Rect(x, 0, x + w, bmp.height)
            } else {
                val h = (bmp.width / ziel).toInt()
                val y = (bmp.height - h) / 2
                Rect(0, y, bmp.width, y + h)
            }
            cv.drawBitmap(bmp, src, Rect(0, 0, B, H), Paint(Paint.FILTER_BITMAP_FLAG))
            bmp.recycle()
        } else {
            val p = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, B.toFloat(), H.toFloat(),
                    Color.rgb(37, 99, 235), Color.rgb(15, 23, 42), Shader.TileMode.CLAMP
                )
            }
            cv.drawRect(0f, 0f, B.toFloat(), H.toFloat(), p)
        }
    }

    private fun schrift(groesse: Float, fett: Boolean, farbe: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = groesse
        color = farbe
        typeface = Typeface.create(Typeface.SANS_SERIF, if (fett) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun datumLang(d: LocalDate): String =
        d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN) + ", " + d.format(DATUM)

    private fun kuerze(text: String, p: Paint, breite: Float): String {
        if (p.measureText(text) <= breite) return text
        var t = text
        while (t.isNotEmpty() && p.measureText("$t…") > breite) t = t.dropLast(1)
        return "$t…"
    }

    private fun umbruch(text: String, p: Paint, breite: Float): List<String> {
        val zeilen = mutableListOf<String>()
        for (absatz in text.lines()) {
            var zeile = ""
            for (wort in absatz.split(" ")) {
                val probe = if (zeile.isEmpty()) wort else "$zeile $wort"
                if (p.measureText(probe) <= breite) {
                    zeile = probe
                } else {
                    if (zeile.isNotEmpty()) zeilen += zeile
                    zeile = kuerze(wort, p, breite)
                }
            }
            if (zeile.isNotEmpty()) zeilen += zeile
        }
        return zeilen
    }

    private fun kaestchen(cv: Canvas, x: Float, y: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 1.2f
        }
        cv.drawRect(x, y, x + 10f, y + 10f, p)
    }

    private fun zeichneSpalte(cv: Canvas, a: Antrag, p: Profil, tage: Int, team: String) {
        val links = 28f
        val rechts = 298f
        val innen = links + 20f
        val breite = rechts - links - 40f

        val flaeche = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 8, 15, 30) }
        cv.drawRoundRect(RectF(links, 28f, rechts, H - 28f), 18f, 18f, flaeche)

        val titel = schrift(22f, true, Color.WHITE)
        val label = schrift(8.5f, false, Color.argb(210, 255, 255, 255))
        val wert = schrift(11.5f, true, Color.WHITE)
        val normal = schrift(9.5f, false, Color.WHITE)
        val linie = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            strokeWidth = 0.8f
        }

        var y = 72f
        cv.drawText("Urlaubsantrag", innen, y, titel)
        y += 18f
        cv.drawText("Urlaubsjahr ${a.von.year}", innen, y, label)
        y += 24f

        val zeilen = listOf(
            "Mitarbeiter" to p.anzeigeName,
            "Team / Abteilung" to listOf(team, p.abteilung).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "–" },
            "Urlaubsbeginn" to datumLang(a.von),
            "Urlaubsende" to datumLang(a.bis),
            "Urlaubstage" to "$tage Arbeitstage",
            "Urlaubsart" to a.typ.anzeige,
            "Antragsdatum" to a.erstellt.format(DATUM)
        )
        for ((k, v) in zeilen) {
            cv.drawText(k.uppercase(Locale.GERMAN), innen, y, label)
            y += 15f
            cv.drawText(kuerze(v, wert, breite), innen, y, wert)
            y += 9f
            cv.drawLine(innen, y, innen + breite, y, linie)
            y += 15f
        }

        if (a.nachricht.isNotBlank()) {
            cv.drawText("NACHRICHT", innen, y, label)
            y += 14f
            for (z in umbruch(a.nachricht, normal, breite).take(3)) {
                cv.drawText(z, innen, y, normal)
                y += 13f
            }
            y += 8f
        }

        cv.drawText("BEMERKUNGEN", innen, y, label)
        y += 4f
        repeat(3) {
            y += 20f
            cv.drawLine(innen, y, innen + breite, y, linie)
        }

        y += 40f
        cv.drawLine(innen, y, innen + 80f, y, linie)
        cv.drawLine(innen + 95f, y, innen + breite, y, linie)
        y += 12f
        cv.drawText("Datum", innen, y, label)
        cv.drawText("Unterschrift Mitarbeiter/in", innen + 95f, y, label)

        val boxOben = y + 22f
        val boxUnten = H - 62f
        val rahmen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(180, 255, 255, 255)
            strokeWidth = 1f
        }
        cv.drawRoundRect(RectF(innen - 8f, boxOben, innen + breite + 8f, boxUnten), 10f, 10f, rahmen)
        var by = boxOben + 20f
        cv.drawText("GENEHMIGUNG VORGESETZTE/R", innen, by, label)
        by += 24f
        kaestchen(cv, innen, by - 9f)
        cv.drawText("genehmigt", innen + 16f, by, normal)
        kaestchen(cv, innen + 100f, by - 9f)
        cv.drawText("abgelehnt", innen + 116f, by, normal)

        val sy = boxUnten - 26f
        cv.drawLine(innen, sy, innen + 80f, sy, linie)
        cv.drawLine(innen + 95f, sy, innen + breite, sy, linie)
        cv.drawText("Datum", innen, sy + 12f, label)
        cv.drawText("Unterschrift Vorgesetzte/r", innen + 95f, sy + 12f, label)

        cv.drawText(
            "Status in der App: ${a.status.anzeige}",
            innen, H - 42f, schrift(7.5f, false, Color.argb(170, 255, 255, 255))
        )
    }
}


