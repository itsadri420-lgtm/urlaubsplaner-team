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

/** Wie der Antrag auf den Hintergrund gelegt wird. */
enum class PdfStil(val anzeige: String) {
    AUTO("Automatisch"),
    BRIEF("Briefbogen (heller Hintergrund)"),
    FOTO("Foto (Spalte links)")
}

/**
 * Erstellt den Urlaubsantrag als A4-PDF.
 * Heller Hintergrund (z. B. Firmen-Briefbogen): Formular in dunkler Schrift unterhalb des Briefkopfs.
 * Dunkler Hintergrund / Foto: halbdurchsichtige Spalte links, rechte Bildhälfte bleibt frei.
 */
object AntragPdf {

    private const val B = 595
    private const val H = 842
    private val DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val NAVY = Color.rgb(11, 31, 77)
    private val TEXT = Color.rgb(17, 24, 39)
    private val GRAU = Color.rgb(91, 100, 117)
    private val LINIE = Color.rgb(205, 211, 222)

    fun hintergrundDatei(c: Context) = File(c.filesDir, "pdf_hintergrund.jpg")

    fun hintergrundSpeichern(c: Context, uri: Uri) {
        val ein = c.contentResolver.openInputStream(uri) ?: throw IOException("Bild konnte nicht gelesen werden")
        ein.use { input -> hintergrundDatei(c).outputStream().use { input.copyTo(it) } }
    }

    fun hintergrundEntfernen(c: Context) {
        hintergrundDatei(c).delete()
    }

    fun erstellen(
        c: Context,
        a: Antrag,
        p: Profil,
        tage: Double,
        mitBild: Boolean,
        team: String,
        stil: PdfStil = PdfStil.AUTO
    ): File {
        val doc = PdfDocument()
        val seite = doc.startPage(PdfDocument.PageInfo.Builder(B, H, 1).create())
        val cv = seite.canvas

        val bmp = if (mitBild) ladeBild(hintergrundDatei(c)) else null
        var analyse: Analyse? = null
        if (bmp != null) {
            val src = zuschnitt(bmp)
            cv.drawBitmap(bmp, src, Rect(0, 0, B, H), Paint(Paint.FILTER_BITMAP_FLAG))
            analyse = analysieren(bmp, src)
            bmp.recycle()
        } else {
            val verlauf = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, B.toFloat(), H.toFloat(),
                    Color.rgb(37, 99, 235), Color.rgb(15, 23, 42), Shader.TileMode.CLAMP
                )
            }
            cv.drawRect(0f, 0f, B.toFloat(), H.toFloat(), verlauf)
        }

        val hell = when (stil) {
            PdfStil.BRIEF -> true
            PdfStil.FOTO -> false
            PdfStil.AUTO -> analyse?.hell ?: false
        }
        if (hell) {
            zeichneBrief(cv, a, p, tage, team, analyse ?: Analyse(true, 60f, H - 50f, Color.rgb(255, 210, 0)))
        } else {
            zeichneSpalte(cv, a, p, tage, team)
        }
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

    // ------------------------------------------------------------ Bild laden und auswerten

    private fun ladeBild(datei: File): Bitmap? {
        if (!datei.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(datei.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= B * 2 && o.outHeight / (s * 2) >= H * 2) s *= 2
        return BitmapFactory.decodeFile(datei.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Ausschnitt des Bildes, der die A4-Seite füllt (mittig zugeschnitten). */
    private fun zuschnitt(bmp: Bitmap): Rect {
        val ziel = B.toFloat() / H
        val quelle = bmp.width.toFloat() / bmp.height
        return if (quelle > ziel) {
            val w = (bmp.height * ziel).toInt()
            val x = (bmp.width - w) / 2
            Rect(x, 0, x + w, bmp.height)
        } else {
            val h = (bmp.width / ziel).toInt()
            val y = (bmp.height - h) / 2
            Rect(0, y, bmp.width, y + h)
        }
    }

    /** hell = heller Hintergrund; obenFrei/untenFrei = freier Bereich zwischen Briefkopf und Fußzeile. */
    private class Analyse(val hell: Boolean, val obenFrei: Float, val untenFrei: Float, val akzent: Int)

    private fun analysieren(bmp: Bitmap, src: Rect): Analyse {
        val w = 119
        val h = 168
        val klein = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(klein).drawBitmap(bmp, src, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h)
        klein.getPixels(px, 0, w, 0, 0, w, h)
        klein.recycle()

        val hsv = FloatArray(3)
        val tinte = IntArray(h)
        var summe = 0.0
        var akzent = Color.rgb(255, 210, 0)
        var besteSaettigung = 0.35f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = px[y * w + x]
                val l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
                summe += l
                Color.colorToHSV(c, hsv)
                if (l < 0.88 || hsv[1] > 0.3f) tinte[y]++
                if (y < h * 0.3 && hsv[1] > besteSaettigung && hsv[2] > 0.5f) {
                    besteSaettigung = hsv[1]
                    akzent = c
                }
            }
        }
        val hell = summe / (w * h) > 0.72
        val schwelle = maxOf(2, w / 40)
        var oben = 0
        for (y in 0 until (h * 0.4).toInt()) if (tinte[y] >= schwelle) oben = y + 1
        var unten = h
        for (y in h - 1 downTo (h * 0.75).toInt()) if (tinte[y] >= schwelle) unten = y
        val f = H.toFloat() / h
        val obenPt = if (oben == 0) 56f else oben * f + 30f
        val untenPt = if (unten == h) H - 44f else unten * f - 18f
        return Analyse(hell, obenPt, untenPt, akzent)
    }

    // ------------------------------------------------------------ Hilfen

    private fun schrift(groesse: Float, fett: Boolean, farbe: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = groesse
        color = farbe
        typeface = Typeface.create(Typeface.SANS_SERIF, if (fett) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun linie(farbe: Int, breite: Float = 0.8f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = farbe
        strokeWidth = breite
    }

    private fun flaeche(farbe: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = farbe }

    private fun rahmen(farbe: Int, breite: Float = 0.9f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = farbe
        strokeWidth = breite
    }

    private fun datumLang(d: LocalDate): String =
        d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN) + ", " + d.format(DATUM)

    private fun tageText(tage: Double, a: Antrag): String {
        val zahl = if (tage % 1.0 == 0.0) tage.toLong().toString() else String.format(Locale.GERMAN, "%.1f", tage)
        val wort = if (tage == 1.0) "Arbeitstag" else "Arbeitstage"
        val halb = when {
            a.von == a.bis && a.hatHalbtag -> " (halber Tag)"
            a.ersterHalb && a.letzterHalb -> " (1. und letzter Tag halb)"
            a.ersterHalb -> " (1. Tag halb)"
            a.letzterHalb -> " (letzter Tag halb)"
            else -> ""
        }
        return "$zahl $wort$halb"
    }

    private fun teamText(team: String, p: Profil) =
        listOf(team, p.abteilung).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "–" }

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

    private fun kaestchen(cv: Canvas, x: Float, y: Float, farbe: Int) {
        cv.drawRoundRect(RectF(x, y, x + 10f, y + 10f), 2f, 2f, rahmen(farbe, 1.1f))
    }

    private fun abstaende(text: String, p: Paint) = text.uppercase(Locale.GERMAN).also { p.letterSpacing = 0.08f }

    // ------------------------------------------------------------ Layout 1: Briefbogen (hell)

    private fun zeichneBrief(cv: Canvas, a: Antrag, p: Profil, tage: Double, team: String, an: Analyse) {
        val links = 56f
        val rechts = B - 56f
        val breite = rechts - links
        val normal = schrift(10f, false, TEXT)
        val nachricht = if (a.nachricht.isBlank()) emptyList() else umbruch(a.nachricht, normal, breite - 24f).take(3)
        val benoetigt = 520f + if (nachricht.isEmpty()) 0f else 30f + nachricht.size * 14f
        val verfuegbar = an.untenFrei - an.obenFrei
        val s = if (verfuegbar < benoetigt) (verfuegbar / benoetigt).coerceAtLeast(0.6f) else 1f

        cv.save()
        cv.translate(0f, an.obenFrei)
        cv.scale(s, s, B / 2f, 0f)

        // Kopf
        val titel = schrift(24f, true, NAVY)
        cv.drawText("Urlaubsantrag", links, 24f, titel)
        val klein = schrift(9.5f, false, GRAU)
        val datumRechts = "Antrag vom ${a.erstellt.format(DATUM)}"
        cv.drawText(datumRechts, rechts - klein.measureText(datumRechts), 24f, klein)
        cv.drawText("Urlaubsjahr ${a.von.year}  ·  Status in der App: ${a.status.anzeige}", links, 41f, klein)
        cv.drawRoundRect(RectF(links, 50f, links + 56f, 53.5f), 2f, 2f, flaeche(an.akzent))

        // Tabelle
        var y = 80f
        val ueberschrift = schrift(8f, true, GRAU)
        cv.drawText(abstaende("Angaben zum Urlaub", ueberschrift), links, y, ueberschrift)
        y += 8f
        val zeilen = listOf(
            "Mitarbeiter/in" to p.anzeigeName,
            "Team / Abteilung" to teamText(team, p),
            "Urlaubsbeginn" to datumLang(a.von),
            "Urlaubsende" to datumLang(a.bis),
            "Urlaubstage" to tageText(tage, a),
            "Urlaubsart" to a.typ.anzeige,
            "Antragsdatum" to a.erstellt.format(DATUM)
        )
        val zeilenHoehe = 26f
        val tabelle = RectF(links, y, rechts, y + zeilen.size * zeilenHoehe)
        cv.drawRoundRect(tabelle, 8f, 8f, flaeche(Color.argb(236, 255, 255, 255)))
        val label = schrift(9f, false, GRAU)
        val wert = schrift(11f, true, TEXT)
        val spalte = links + 150f
        zeilen.forEachIndexed { i, (k, v) ->
            val oben = y + i * zeilenHoehe
            if (i % 2 == 1) cv.drawRect(links + 1f, oben, rechts - 1f, oben + zeilenHoehe, flaeche(Color.argb(150, 238, 242, 248)))
            if (i > 0) cv.drawLine(links, oben, rechts, oben, linie(LINIE, 0.6f))
            cv.drawText(k, links + 12f, oben + 17f, label)
            cv.drawText(kuerze(v, wert, rechts - spalte - 12f), spalte, oben + 17.5f, wert)
        }
        cv.drawLine(spalte - 12f, tabelle.top, spalte - 12f, tabelle.bottom, linie(LINIE, 0.6f))
        cv.drawRoundRect(tabelle, 8f, 8f, rahmen(LINIE))
        y = tabelle.bottom + 22f

        // Nachricht
        if (nachricht.isNotEmpty()) {
            cv.drawText(abstaende("Nachricht", ueberschrift), links, y, ueberschrift)
            y += 8f
            val box = RectF(links, y, rechts, y + 14f + nachricht.size * 14f)
            cv.drawRoundRect(box, 8f, 8f, flaeche(Color.argb(236, 255, 255, 255)))
            cv.drawRoundRect(box, 8f, 8f, rahmen(LINIE))
            var ny = y + 18f
            for (z in nachricht) {
                cv.drawText(z, links + 12f, ny, normal)
                ny += 14f
            }
            y = box.bottom + 22f
        }

        // Bemerkungen
        cv.drawText(abstaende("Bemerkungen", ueberschrift), links, y, ueberschrift)
        y += 8f
        val bem = RectF(links, y, rechts, y + 64f)
        cv.drawRoundRect(bem, 8f, 8f, flaeche(Color.argb(236, 255, 255, 255)))
        cv.drawRoundRect(bem, 8f, 8f, rahmen(LINIE))
        cv.drawLine(links + 12f, y + 24f, rechts - 12f, y + 24f, linie(LINIE, 0.6f))
        cv.drawLine(links + 12f, y + 46f, rechts - 12f, y + 46f, linie(LINIE, 0.6f))
        y = bem.bottom + 24f

        // Unterschriften
        val luecke = 14f
        val kasten = (breite - luecke) / 2f
        val hoehe = 124f
        val l1 = RectF(links, y, links + kasten, y + hoehe)
        val l2 = RectF(links + kasten + luecke, y, rechts, y + hoehe)
        for ((r, titelText) in listOf(l1 to "Mitarbeiter/in", l2 to "Genehmigung Vorgesetzte/r")) {
            cv.drawRoundRect(r, 8f, 8f, flaeche(Color.argb(240, 255, 255, 255)))
            cv.drawRoundRect(r, 8f, 8f, rahmen(LINIE))
            cv.drawRect(r.left, r.top + 10f, r.left + 3f, r.top + 28f, flaeche(an.akzent))
            cv.drawText(abstaende(titelText, ueberschrift), r.left + 12f, r.top + 23f, ueberschrift)
            val ly = r.bottom - 26f
            val mitte = r.left + 12f + (r.width() - 24f) * 0.38f
            cv.drawLine(r.left + 12f, ly, mitte - 8f, ly, linie(GRAU, 0.7f))
            cv.drawLine(mitte + 6f, ly, r.right - 12f, ly, linie(GRAU, 0.7f))
            cv.drawText("Datum", r.left + 12f, ly + 12f, schrift(8f, false, GRAU))
            cv.drawText("Unterschrift", mitte + 6f, ly + 12f, schrift(8f, false, GRAU))
        }
        val kx = l2.left + 12f
        val ky = l2.top + 48f
        kaestchen(cv, kx, ky - 9f, TEXT)
        cv.drawText("genehmigt", kx + 16f, ky, normal)
        kaestchen(cv, kx + 100f, ky - 9f, TEXT)
        cv.drawText("abgelehnt", kx + 116f, ky, normal)
        cv.drawText("Ich beantrage den oben genannten Urlaub.", l1.left + 12f, l1.top + 48f, schrift(9f, false, GRAU))

        cv.restore()
    }

    // ------------------------------------------------------------ Layout 2: Foto (Spalte links)

    private fun zeichneSpalte(cv: Canvas, a: Antrag, p: Profil, tage: Double, team: String) {
        val links = 28f
        val rechts = 298f
        val innen = links + 20f
        val breite = rechts - links - 40f

        cv.drawRoundRect(RectF(links, 28f, rechts, H - 28f), 18f, 18f, flaeche(Color.argb(150, 8, 15, 30)))

        val titel = schrift(22f, true, Color.WHITE)
        val label = schrift(8.5f, false, Color.argb(210, 255, 255, 255))
        val wert = schrift(11.5f, true, Color.WHITE)
        val normal = schrift(9.5f, false, Color.WHITE)
        val weiss = linie(Color.argb(120, 255, 255, 255))

        var y = 72f
        cv.drawText("Urlaubsantrag", innen, y, titel)
        y += 18f
        cv.drawText("Urlaubsjahr ${a.von.year}", innen, y, label)
        y += 24f

        val zeilen = listOf(
            "Mitarbeiter" to p.anzeigeName,
            "Team / Abteilung" to teamText(team, p),
            "Urlaubsbeginn" to datumLang(a.von),
            "Urlaubsende" to datumLang(a.bis),
            "Urlaubstage" to tageText(tage, a),
            "Urlaubsart" to a.typ.anzeige,
            "Antragsdatum" to a.erstellt.format(DATUM)
        )
        for ((k, v) in zeilen) {
            cv.drawText(k.uppercase(Locale.GERMAN), innen, y, label)
            y += 15f
            cv.drawText(kuerze(v, wert, breite), innen, y, wert)
            y += 9f
            cv.drawLine(innen, y, innen + breite, y, weiss)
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
            cv.drawLine(innen, y, innen + breite, y, weiss)
        }

        y += 40f
        cv.drawLine(innen, y, innen + 80f, y, weiss)
        cv.drawLine(innen + 95f, y, innen + breite, y, weiss)
        y += 12f
        cv.drawText("Datum", innen, y, label)
        cv.drawText("Unterschrift Mitarbeiter/in", innen + 95f, y, label)

        val boxOben = y + 22f
        val boxUnten = H - 62f
        cv.drawRoundRect(RectF(innen - 8f, boxOben, innen + breite + 8f, boxUnten), 10f, 10f, rahmen(Color.argb(180, 255, 255, 255), 1f))
        var by = boxOben + 20f
        cv.drawText("GENEHMIGUNG VORGESETZTE/R", innen, by, label)
        by += 24f
        kaestchen(cv, innen, by - 9f, Color.WHITE)
        cv.drawText("genehmigt", innen + 16f, by, normal)
        kaestchen(cv, innen + 100f, by - 9f, Color.WHITE)
        cv.drawText("abgelehnt", innen + 116f, by, normal)

        val sy = boxUnten - 26f
        cv.drawLine(innen, sy, innen + 80f, sy, weiss)
        cv.drawLine(innen + 95f, sy, innen + breite, sy, weiss)
        cv.drawText("Datum", innen, sy + 12f, label)
        cv.drawText("Unterschrift Vorgesetzte/r", innen + 95f, sy + 12f, label)

        cv.drawText(
            "Status in der App: ${a.status.anzeige}",
            innen, H - 42f, schrift(7.5f, false, Color.argb(170, 255, 255, 255))
        )
    }
}


