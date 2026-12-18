package com.frigopro.app.data.instruments

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private const val ZERO_ABSOLU = 273.15
private const val ATMOSPHERE_BAR = 1.01325

/** Un instant d'un test de pression : la pression relative, et la température du tube. */
data class PointPression(val secondes: Double, val pressionBar: Double, val temperatureC: Double? = null)

/**
 * Le verdict d'un test de pression à l'azote.
 *
 * La perte **brute** mêle deux choses : ce qui fuit, et ce que le gaz perd en
 * refroidissant. Un circuit à 40 bar sous le soleil de midi, contrôlé une heure
 * plus tard à l'ombre, perd plusieurs dixièmes sans la moindre fuite. La perte
 * **compensée** ramène la pression finale à la température du départ — loi des
 * gaz parfaits, en absolus et en kelvins — et c'est elle seule qui juge.
 */
data class ResultatPression(
    val debut: PointPression,
    val fin: PointPression,
    val perteBruteBar: Double,
    val effetTemperatureBar: Double,
    val perteCompenseeBar: Double,
    val seuilBar: Double,
    val temperatureCompensee: Boolean,
) {
    val etanche: Boolean get() = -perteCompenseeBar <= seuilBar
    val dureeMinutes: Int get() = ((fin.secondes - debut.secondes) / 60).roundToInt()
}

object EssaiPression {

    fun analyser(points: List<PointPression>, seuilBar: Double): ResultatPression? {
        if (points.size < 2) return null
        val debut = points.first()
        val fin = points.last()
        val brute = fin.pressionBar - debut.pressionBar
        val t0 = debut.temperatureC
        val t1 = fin.temperatureC
        val compensee = if (t0 != null && t1 != null) {
            val finRamenee = (fin.pressionBar + ATMOSPHERE_BAR) * (t0 + ZERO_ABSOLU) / (t1 + ZERO_ABSOLU) - ATMOSPHERE_BAR
            finRamenee - debut.pressionBar
        } else {
            brute
        }
        return ResultatPression(
            debut = debut,
            fin = fin,
            perteBruteBar = arrondi(brute),
            effetTemperatureBar = arrondi(brute - compensee),
            perteCompenseeBar = arrondi(compensee),
            seuilBar = seuilBar,
            temperatureCompensee = t0 != null && t1 != null,
        )
    }

    private fun arrondi(v: Double) = (v * 100).roundToInt() / 100.0
}

/** Un instant d'un tirage au vide, en microns. */
data class PointVide(val secondes: Double, val microns: Double)

/** L'allure d'une remontée, vannes fermées. */
enum class Allure(val explication: String) {
    PLATE("Le vide ne bouge pas : circuit sec et étanche."),
    STABILISEE("La courbe se couche : humidité résiduelle ou dégazage de l'huile, pas de fuite."),
    CONTINUE("La remontée continue en ligne droite : signe d'une fuite."),
}

data class ResultatRemontee(
    val departMicrons: Double,
    val finMicrons: Double,
    val limiteMicrons: Double,
    val allure: Allure,
    val dureeMinutes: Int,
) {
    val hausseMicrons: Double get() = finMicrons - departMicrons
    val tenu: Boolean get() = finMicrons <= limiteMicrons && allure != Allure.CONTINUE
}

object EssaiVide {

    /**
     * Le temps restant avant l'objectif, estimé sur la dernière minute et demie.
     *
     * Un tirage suit à peu près une exponentielle : le logarithme du vide descend
     * en ligne droite, et c'est cette droite qu'on prolonge. Rien n'est promis si
     * la courbe ne descend plus — mieux vaut ne rien afficher qu'un compte à
     * rebours qui ne finira jamais.
     */
    fun secondesRestantes(points: List<PointVide>, objectifMicrons: Double): Double? {
        val dernier = points.lastOrNull() ?: return null
        if (dernier.microns <= objectifMicrons) return 0.0
        val fenetre = points.filter { it.secondes >= dernier.secondes - 90 && it.microns > 0 }
        if (fenetre.size < 5) return null
        val pente = pente(fenetre.map { it.secondes }, fenetre.map { ln(it.microns) }) ?: return null
        if (pente >= -1e-5) return null
        return (ln(objectifMicrons) - ln(dernier.microns)) / pente
    }

    /** La vitesse de descente actuelle, en microns par minute. */
    fun vitesse(points: List<PointVide>): Double? {
        val dernier = points.lastOrNull() ?: return null
        val fenetre = points.filter { it.secondes >= dernier.secondes - 60 }
        if (fenetre.size < 3) return null
        return pente(fenetre.map { it.secondes }, fenetre.map { it.microns })?.times(60)
    }

    fun analyserRemontee(points: List<PointVide>, limiteMicrons: Double): ResultatRemontee? {
        if (points.size < 3) return null
        val depart = points.first()
        val fin = points.last()
        val milieuT = (depart.secondes + fin.secondes) / 2
        val milieu = points.minBy { abs(it.secondes - milieuT) }
        val premiereMoitie = milieu.microns - depart.microns
        val secondeMoitie = fin.microns - milieu.microns
        val allure = when {
            fin.microns - depart.microns < 50 -> Allure.PLATE
            secondeMoitie < 0.5 * premiereMoitie -> Allure.STABILISEE
            else -> Allure.CONTINUE
        }
        return ResultatRemontee(
            departMicrons = depart.microns,
            finMicrons = fin.microns,
            limiteMicrons = limiteMicrons,
            allure = allure,
            dureeMinutes = ((fin.secondes - depart.secondes) / 60).roundToInt(),
        )
    }

    /** Équivalences affichées sous le chiffre en microns. */
    fun enMbar(microns: Double): Double = microns * 0.00133322
    fun enPa(microns: Double): Double = microns * 0.133322

    private fun pente(x: List<Double>, y: List<Double>): Double? {
        val n = x.size
        val mx = x.average()
        val my = y.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            num += (x[i] - mx) * (y[i] - my)
            den += (x[i] - mx) * (x[i] - mx)
        }
        return if (den == 0.0) null else num / den
    }

    /** Pour les tests : une descente exponentielle idéale. */
    internal fun descente(depart: Double, constanteSecondes: Double, secondes: Double) =
        depart * exp(-secondes / constanteSecondes)
}
