package de.urlaubsplaner.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Gesetzliche Feiertage pro Bundesland, komplett offline berechnet. */
object Feiertage {

    private val cache = HashMap<Pair<Int, Bundesland>, Map<LocalDate, String>>()

    private val dreiKoenige = setOf(Bundesland.BW, Bundesland.BY, Bundesland.ST)
    private val fronleichnam = setOf(
        Bundesland.BW, Bundesland.BY, Bundesland.HE,
        Bundesland.NW, Bundesland.RP, Bundesland.SL
    )
    private val allerheiligen = setOf(
        Bundesland.BW, Bundesland.BY, Bundesland.NW,
        Bundesland.RP, Bundesland.SL
    )
    private val reformationstag = setOf(
        Bundesland.BB, Bundesland.HB, Bundesland.HH, Bundesland.MV, Bundesland.NI,
        Bundesland.SN, Bundesland.ST, Bundesland.SH, Bundesland.TH
    )

    /** Ostersonntag nach der Gaußschen Osterformel. */
    fun ostersonntag(jahr: Int): LocalDate {
        val a = jahr % 19
        val b = jahr / 100
        val c = jahr % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val monat = (h + l - 7 * m + 114) / 31
        val tag = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(jahr, monat, tag)
    }

    @Synchronized
    fun fuer(jahr: Int, land: Bundesland): Map<LocalDate, String> =
        cache.getOrPut(jahr to land) { berechne(jahr, land) }

    fun istFeiertag(tag: LocalDate, land: Bundesland): Boolean =
        fuer(tag.year, land).containsKey(tag)

    fun name(tag: LocalDate, land: Bundesland): String? =
        fuer(tag.year, land)[tag]

    private fun berechne(jahr: Int, land: Bundesland): Map<LocalDate, String> {
        val m = LinkedHashMap<LocalDate, String>()
        val ostern = ostersonntag(jahr)

        m[LocalDate.of(jahr, 1, 1)] = "Neujahr"
        m[ostern.minusDays(2)] = "Karfreitag"
        m[ostern.plusDays(1)] = "Ostermontag"
        m[LocalDate.of(jahr, 5, 1)] = "Tag der Arbeit"
        m[ostern.plusDays(39)] = "Christi Himmelfahrt"
        m[ostern.plusDays(50)] = "Pfingstmontag"
        m[LocalDate.of(jahr, 10, 3)] = "Tag der Deutschen Einheit"
        m[LocalDate.of(jahr, 12, 25)] = "1. Weihnachtstag"
        m[LocalDate.of(jahr, 12, 26)] = "2. Weihnachtstag"

        if (land in dreiKoenige) m[LocalDate.of(jahr, 1, 6)] = "Heilige Drei Könige"
        if ((land == Bundesland.BE && jahr >= 2019) || (land == Bundesland.MV && jahr >= 2023)) {
            m[LocalDate.of(jahr, 3, 8)] = "Internationaler Frauentag"
        }
        if (land == Bundesland.BB) {
            m[ostern] = "Ostersonntag"
            m[ostern.plusDays(49)] = "Pfingstsonntag"
        }
        if (land in fronleichnam) m[ostern.plusDays(60)] = "Fronleichnam"
        if (land == Bundesland.SL) m[LocalDate.of(jahr, 8, 15)] = "Mariä Himmelfahrt"
        if (land == Bundesland.TH && jahr >= 2019) m[LocalDate.of(jahr, 9, 20)] = "Weltkindertag"
        if (land in reformationstag) m[LocalDate.of(jahr, 10, 31)] = "Reformationstag"
        if (land in allerheiligen) m[LocalDate.of(jahr, 11, 1)] = "Allerheiligen"
        if (land == Bundesland.SN) {
            m[LocalDate.of(jahr, 11, 22).with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY))] =
                "Buß- und Bettag"
        }
        return m
    }
}


