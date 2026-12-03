package de.urlaubsplaner.app.export

import de.urlaubsplaner.app.domain.Antrag
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Kalenderdatei (iCalendar) mit ganztägigen Urlaubsterminen und Erinnerung am Vortag. */
object Ics {

    private val TAG = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val STEMPEL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    fun erstellen(antraege: List<Antrag>): String {
        val sb = StringBuilder()
        fun z(t: String) = sb.append(t).append("\r\n")
        z("BEGIN:VCALENDAR")
        z("VERSION:2.0")
        z("PRODID:-//Urlaubsplaner//DE")
        z("CALSCALE:GREGORIAN")
        val jetzt = STEMPEL.format(Instant.now())
        for (a in antraege) {
            z("BEGIN:VEVENT")
            z("UID:urlaub-${a.id}@urlaubsplaner")
            z("DTSTAMP:$jetzt")
            z("DTSTART;VALUE=DATE:${a.von.format(TAG)}")
            z("DTEND;VALUE=DATE:${a.bis.plusDays(1).format(TAG)}")
            z("SUMMARY:${esc("Urlaub (${a.typ.anzeige})")}")
            if (a.nachricht.isNotBlank()) z("DESCRIPTION:${esc(a.nachricht)}")
            z("TRANSP:TRANSPARENT")
            z("BEGIN:VALARM")
            z("TRIGGER:-PT12H")
            z("ACTION:DISPLAY")
            z("DESCRIPTION:Morgen beginnt dein Urlaub")
            z("END:VALARM")
            z("END:VEVENT")
        }
        z("END:VCALENDAR")
        return sb.toString()
    }
}


