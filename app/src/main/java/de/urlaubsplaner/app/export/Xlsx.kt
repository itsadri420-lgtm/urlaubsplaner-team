package de.urlaubsplaner.app.export

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Schreibt einfache Excel-Dateien (.xlsx) ohne Zusatzbibliothek. Erste Zeile = fette Überschrift. */
object Xlsx {

    class Blatt(val name: String, val zeilen: List<List<Any?>>)

    private fun esc(s: String): String = buildString {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> if (ch == '\t' || ch == '\n' || ch == '\r' || ch >= ' ') append(ch)
            }
        }
    }

    private fun spalte(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.insert(0, ('A' + r))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun blattName(n: String, i: Int): String =
        n.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Blatt${i + 1}" }

    private fun blattXml(b: Blatt): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        val spalten = b.zeilen.maxOfOrNull { it.size } ?: 1
        sb.append("<cols>")
        for (c in 0 until spalten) {
            val breite = (b.zeilen.maxOfOrNull { (it.getOrNull(c)?.toString()?.length ?: 0) } ?: 10).coerceIn(8, 45) + 2
            sb.append("""<col min="${c + 1}" max="${c + 1}" width="$breite" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        b.zeilen.forEachIndexed { r, zeile ->
            sb.append("""<row r="${r + 1}">""")
            zeile.forEachIndexed { c, wert ->
                val ref = spalte(c) + (r + 1)
                val stil = if (r == 0) """ s="1"""" else ""
                when (wert) {
                    null -> {}
                    is Number -> {
                        val d = wert.toDouble()
                        val text = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
                        sb.append("""<c r="$ref"$stil><v>$text</v></c>""")
                    }
                    else -> sb.append("""<c r="$ref" t="inlineStr"$stil><is><t xml:space="preserve">${esc(wert.toString())}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    fun schreiben(datei: File, blaetter: List<Blatt>) {
        ZipOutputStream(datei.outputStream()).use { z ->
            fun eintrag(name: String, inhalt: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(inhalt.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            val typen = StringBuilder()
            typen.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            typen.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            typen.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
            typen.append("""<Default Extension="xml" ContentType="application/xml"/>""")
            typen.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
            typen.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
            blaetter.indices.forEach {
                typen.append("""<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
            }
            typen.append("</Types>")
            eintrag("[Content_Types].xml", typen.toString())

            eintrag(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
                    "</Relationships>"
            )

            val wb = StringBuilder()
            wb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            wb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            blaetter.forEachIndexed { i, b ->
                wb.append("""<sheet name="${esc(blattName(b.name, i))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
            }
            wb.append("</sheets></workbook>")
            eintrag("xl/workbook.xml", wb.toString())

            val rel = StringBuilder()
            rel.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            rel.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            blaetter.indices.forEach {
                rel.append("""<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""")
            }
            rel.append("""<Relationship Id="rId${blaetter.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
            rel.append("</Relationships>")
            eintrag("xl/_rels/workbook.xml.rels", rel.toString())

            eintrag(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                    """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
                    """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
                    """<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""" +
                    """<fill><patternFill patternType="solid"><fgColor rgb="FFFFD200"/><bgColor indexed="64"/></patternFill></fill></fills>""" +
                    """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
                    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
                    """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
                    """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>""" +
                    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
                    "</styleSheet>"
            )
            blaetter.forEachIndexed { i, b -> eintrag("xl/worksheets/sheet${i + 1}.xml", blattXml(b)) }
        }
    }
}

