package de.urlaubsplaner.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** Bundesland (für Feiertage) und die Wochentage, an denen der Mitarbeiter arbeitet. */
data class RechnerKontext(
    val land: Bundesland,
    val arbeitstage: Set<DayOfWeek>
)

/**
 * Urlaubskonto für ein Jahr (alle Werte in Tagen, halbe Tage möglich).
 * genommen = genehmigte Tage bis heute, geplant = genehmigte Tage ab morgen,
 * beantragt = noch nicht entschiedene Tage (werden getrennt geführt).
 * uebertrag = Resturlaub aus dem Vorjahr, verfallen = davon bereits verfallen,
 * drohtVerfall = davon noch nicht verplant und verfällt am [verfallDatum].
 * krankGutgeschrieben = genehmigte Urlaubstage, an denen eine Krankmeldung mit Nachweis vorliegt.
 */
data class Bilanz(
    val jahr: Int,
    val anspruch: Int,
    val uebertrag: Double,
    val verfallen: Double,
    val drohtVerfall: Double,
    val verfallDatum: LocalDate?,
    val genommen: Double,
    val geplant: Double,
    val beantragt: Double,
    val krankGutgeschrieben: Double
) {
    val gesamt: Double get() = anspruch + uebertrag - verfallen
    val verfuegbar: Double get() = gesamt - genommen - geplant
    val nachOffenen: Double get() = verfuegbar - beantragt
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

    /** Ganze Arbeitstage im Zeitraum (z. B. für Krankmeldungen). */
    fun urlaubstage(von: LocalDate, bis: LocalDate, k: RechnerKontext): Int =
        tage(von, bis).count { istArbeitstag(it, k) }

    /** Wie viel ein Tag eines Antrags zählt: 1 oder 0,5 bei halben Tagen. */
    fun gewicht(von: LocalDate, bis: LocalDate, ersterHalb: Boolean, letzterHalb: Boolean, d: LocalDate): Double = when {
        von == bis -> if (ersterHalb || letzterHalb) 0.5 else 1.0
        d == von && ersterHalb -> 0.5
        d == bis && letzterHalb -> 0.5
        else -> 1.0
    }

    /** Urlaubstage eines Zeitraums mit halben Tagen, optional nur innerhalb eines Jahres. */
    fun antragTage(
        von: LocalDate,
        bis: LocalDate,
        ersterHalb: Boolean,
        letzterHalb: Boolean,
        k: RechnerKontext,
        jahr: Int? = null
    ): Double = tage(von, bis)
        .filter { (jahr == null || it.year == jahr) && istArbeitstag(it, k) }
        .sumOf { gewicht(von, bis, ersterHalb, letzterHalb, it) }

    fun antragTage(a: Antrag, k: RechnerKontext, jahr: Int? = null): Double =
        antragTage(a.von, a.bis, a.ersterHalb, a.letzterHalb, k, jahr)

    /** Ganze Arbeitstage im Jahr (für Krankmeldungen). */
    fun urlaubstageImJahr(von: LocalDate, bis: LocalDate, jahr: Int, k: RechnerKontext): Int =
        tage(von, bis).count { it.year == jahr && istArbeitstag(it, k) }

    /** Alles, was für das Urlaubskonto einer Person nötig ist. */
    class Konto(
        val antraege: List<Antrag>,
        val k: RechnerKontext,
        val anspruch: Int,
        val startUebertrag: Int,
        val startJahr: Int,
        val regeln: Regeln,
        val krank: List<Krankmeldung>
    )

    private fun krankMitNachweis(d: LocalDate, krank: List<Krankmeldung>) =
        krank.any { it.hatNachweis && !d.isBefore(it.von) && !d.isAfter(it.bis) }

    /** Resturlaub, der ins Jahr übertragen wird. */
    fun uebertrag(jahr: Int, konto: Konto, heute: LocalDate): Double = when {
        jahr < konto.startJahr -> 0.0
        jahr == konto.startJahr -> konto.startUebertrag.toDouble()
        !konto.regeln.uebertragAuto -> 0.0
        else -> {
            val rest = bilanz(jahr - 1, konto, heute).verfuegbar.coerceAtLeast(0.0)
            konto.regeln.maxUebertrag?.let { minOf(rest, it.toDouble()) } ?: rest
        }
    }

    fun bilanz(jahr: Int, konto: Konto, heute: LocalDate = LocalDate.now(), ohneId: Long? = null): Bilanz {
        val k = konto.k
        var genommen = 0.0
        var geplant = 0.0
        var beantragt = 0.0
        var gutgeschrieben = 0.0
        val rest = uebertrag(jahr, konto, heute)
        val verfallDatum = if (rest > 0) konto.regeln.verfall(jahr) else null
        var vorVerfall = 0.0

        for (a in konto.antraege) {
            if (a.id == ohneId) continue
            if (!a.typ.zaehltGegenAnspruch) continue
            if (a.status != AntragStatus.GENEHMIGT && a.status != AntragStatus.BEANTRAGT) continue
            for (d in tage(a.von, a.bis)) {
                if (d.year != jahr || !istArbeitstag(d, k)) continue
                val g = gewicht(a.von, a.bis, a.ersterHalb, a.letzterHalb, d)
                if (a.status == AntragStatus.BEANTRAGT) {
                    beantragt += g
                    continue
                }
                if (krankMitNachweis(d, konto.krank)) {
                    gutgeschrieben += g
                    continue
                }
                if (d.isAfter(heute)) geplant += g else genommen += g
                if (verfallDatum != null && !d.isAfter(verfallDatum)) vorVerfall += g
            }
        }
        val ungenutzt = (rest - vorVerfall).coerceAtLeast(0.0)
        val vorbei = verfallDatum != null && heute.isAfter(verfallDatum)
        return Bilanz(
            jahr = jahr,
            anspruch = konto.anspruch,
            uebertrag = rest,
            verfallen = if (vorbei) ungenutzt else 0.0,
            drohtVerfall = if (!vorbei && verfallDatum != null) ungenutzt else 0.0,
            verfallDatum = verfallDatum,
            genommen = genommen,
            geplant = geplant,
            beantragt = beantragt,
            krankGutgeschrieben = gutgeschrieben
        )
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

