package de.urlaubsplaner.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** Bundesland (für Feiertage) und die Wochentage, an denen der Mitarbeiter arbeitet. */
data class RechnerKontext(
    val land: Bundesland,
    val arbeitstage: Set<DayOfWeek>
)

/**
 * Urlaubskonto für ein Jahr.
 * genommen = genehmigte Tage bis heute, geplant = genehmigte Tage ab morgen,
 * beantragt = noch nicht entschiedene Tage (werden getrennt geführt).
 */
data class Bilanz(
    val jahr: Int,
    val anspruch: Int,
    val uebertrag: Int,
    val genommen: Int,
    val geplant: Int,
    val beantragt: Int
) {
    val gesamt: Int get() = anspruch + uebertrag
    val verfuegbar: Int get() = gesamt - genommen - geplant
    val nachOffenen: Int get() = verfuegbar - beantragt
}

data class Spitze(val anzahl: Int, val tag: LocalDate?)

object Urlaubsrechner {

    /** Alle Tage von "von" bis "bis" (einschließlich). */
    fun tage(von: LocalDate, bis: LocalDate): Sequence<LocalDate> {
        if (bis.isBefore(von)) return emptySequence()
        return generateSequence(von) { d ->
            val n = d.plusDays(1)
            if (n.isAfter(bis)) null else n
        }
    }

    /** Arbeitet der Mitarbeiter an diesem Tag normalerweise (und braucht dafür Urlaub)? */
    fun istArbeitstag(tag: LocalDate, k: RechnerKontext): Boolean =
        !Feiertage.istFeiertag(tag, k.land) && tag.dayOfWeek in k.arbeitstage

    fun urlaubstage(von: LocalDate, bis: LocalDate, k: RechnerKontext): Int =
        tage(von, bis).count { istArbeitstag(it, k) }

    private fun spaeter(a: LocalDate, b: LocalDate) = if (a.isAfter(b)) a else b
    private fun frueher(a: LocalDate, b: LocalDate) = if (a.isBefore(b)) a else b

    /** Urlaubstage eines Zeitraums, die in ein bestimmtes Jahr fallen. */
    fun urlaubstageImJahr(von: LocalDate, bis: LocalDate, jahr: Int, k: RechnerKontext): Int {
        val v = spaeter(von, LocalDate.of(jahr, 1, 1))
        val b = frueher(bis, LocalDate.of(jahr, 12, 31))
        return urlaubstage(v, b, k)
    }

    fun bilanz(
        jahr: Int,
        antraege: List<Antrag>,
        k: RechnerKontext,
        anspruch: Int,
        uebertrag: Int,
        heute: LocalDate = LocalDate.now(),
        ohneId: Long? = null
    ): Bilanz {
        var genommen = 0
        var geplant = 0
        var beantragt = 0
        val jahrStart = LocalDate.of(jahr, 1, 1)
        val jahrEnde = LocalDate.of(jahr, 12, 31)
        for (a in antraege) {
            if (a.id == ohneId) continue
            if (!a.typ.zaehltGegenAnspruch) continue
            when (a.status) {
                AntragStatus.GENEHMIGT -> {
                    for (d in tage(spaeter(a.von, jahrStart), frueher(a.bis, jahrEnde))) {
                        if (istArbeitstag(d, k)) {
                            if (d.isAfter(heute)) geplant++ else genommen++
                        }
                    }
                }
                AntragStatus.BEANTRAGT -> beantragt += urlaubstageImJahr(a.von, a.bis, jahr, k)
                else -> {}
            }
        }
        return Bilanz(jahr, anspruch, uebertrag, genommen, geplant, beantragt)
    }

    fun ueberschneidet(aVon: LocalDate, aBis: LocalDate, bVon: LocalDate, bBis: LocalDate): Boolean =
        !aBis.isBefore(bVon) && !bBis.isBefore(aVon)

    /** Höchste Zahl gleichzeitig abwesender Personen (aus der Liste) an einem Arbeitstag im Zeitraum. */
    fun maxGleichzeitig(
        von: LocalDate,
        bis: LocalDate,
        zeitraeume: List<Pair<LocalDate, LocalDate>>,
        k: RechnerKontext
    ): Spitze {
        var best = 0
        var tag: LocalDate? = null
        for (d in tage(von, bis)) {
            if (!istArbeitstag(d, k)) continue
            val n = zeitraeume.count { !d.isBefore(it.first) && !d.isAfter(it.second) }
            if (n > best) {
                best = n
                tag = d
            }
        }
        return Spitze(best, tag)
    }
}

