package com.frigopro.app.data.instruments

import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.enBarAbsolus
import kotlin.math.roundToInt

/** Ce qu'il faut pour calculer un bilan : le fluide, et ce que disent les sondes. */
data class EntreesFrigo(
    val fluide: String,
    val bpBar: Double? = null,
    val hpBar: Double? = null,
    val aspirationC: Double? = null,
    val liquideC: Double? = null,
    val repriseC: Double? = null,
    val soufflageC: Double? = null,
)

/** Où se situe un écart par rapport à la plage visée. */
enum class Position { BAS, DANS_LA_CIBLE, HAUT }

/** Une plage visée, réglable : celle d'un détendeur électronique n'est pas celle d'un capillaire. */
data class Plage(val min: Double, val max: Double) {
    fun position(valeur: Double): Position = when {
        valeur < min -> Position.BAS
        valeur > max -> Position.HAUT
        else -> Position.DANS_LA_CIBLE
    }
}

/**
 * Le bilan frigorifique tiré des sondes.
 *
 * Les saturations sont **toujours celles de FrigoPro**, lues sur ses propres
 * courbes, jamais celles que calcule l'instrument : les courbes de l'application
 * sont celles que le technicien a vérifiées (ou pas, et l'écran le dit), et ce
 * sont elles qui décident de ce qui entre dans un relevé.
 */
data class BilanFrigo(
    val evaporationC: Double? = null,
    val condensationC: Double? = null,
    val surchauffeK: Double? = null,
    val sousRefroidissementK: Double? = null,
    val ecartAirK: Double? = null,
    val tauxCompression: Double? = null,
    /** Une pression est lue mais tombe hors de la courbe saisie : rien n'est extrapolé. */
    val horsCourbe: Boolean = false,
    /** Mélange à glissement : rosée et bulle diffèrent de plus d'un kelvin. */
    val glissementNotable: Boolean = false,
)

object CalculFrigo {

    /**
     * Rosée à l'aspiration pour la surchauffe, bulle au refoulement pour le
     * sous-refroidissement : sur un R-448A, prendre l'une pour l'autre fausse
     * l'écart de tout le glissement, près de 5 K. C'est [CourbesSaturation] qui
     * rend les deux colonnes, l'appelant choisit — ici, une fois pour toutes.
     */
    fun bilan(e: EntreesFrigo): BilanFrigo {
        val basse = e.bpBar?.let { CourbesSaturation.temperatureA(e.fluide, it.enBarAbsolus()) }
        val haute = e.hpBar?.let { CourbesSaturation.temperatureA(e.fluide, it.enBarAbsolus()) }
        val evaporation = basse?.temperatureRoseeC
        val condensation = haute?.temperatureBulleC
        val horsCourbe = (e.bpBar != null && basse == null) || (e.hpBar != null && haute == null)
        val taux = if (e.bpBar != null && e.hpBar != null) {
            val bpAbs = e.bpBar.enBarAbsolus()
            if (bpAbs > 0.05) e.hpBar.enBarAbsolus() / bpAbs else null
        } else {
            null
        }
        return BilanFrigo(
            evaporationC = evaporation,
            condensationC = condensation,
            surchauffeK = ecart(e.aspirationC, evaporation),
            sousRefroidissementK = ecart(condensation, e.liquideC),
            ecartAirK = ecart(e.repriseC, e.soufflageC),
            tauxCompression = taux?.let { (it * 100).roundToInt() / 100.0 },
            horsCourbe = horsCourbe,
            glissementNotable = (basse?.glissementNotable ?: false) || (haute?.glissementNotable ?: false),
        )
    }

    private fun ecart(a: Double?, b: Double?): Double? =
        if (a == null || b == null) null else ((a - b) * 10).roundToInt() / 10.0
}
