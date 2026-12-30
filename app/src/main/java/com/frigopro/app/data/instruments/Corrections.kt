package com.frigopro.app.data.instruments

import kotlin.math.abs

/**
 * Le décalage d'une sonde, et le zéro d'un capteur de pression.
 *
 * Une seule arithmétique pour les deux : ce qu'on affiche est ce que la sonde a
 * lu, plus un décalage. Le zéro n'est que le décalage qui ramène à rien ce que lit
 * un capteur ouvert à l'air libre. Il se garde comme les autres, sonde par sonde
 * et grandeur par grandeur — les deux pinces d'un manifold ne mentent pas du même
 * écart.
 *
 * La correction vit dans FrigoPro et **ne touche pas l'instrument** : son propre
 * écran continue d'afficher ce qu'il lisait. Aucun des deux protocoles relevés ne
 * documente d'ordre de remise à zéro, et en envoyer un au hasard à un appareil de
 * mesure ne s'essaie pas.
 */
object Corrections {

    val PRESSIONS = listOf(
        Grandeur.BASSE_PRESSION,
        Grandeur.HAUTE_PRESSION,
        Grandeur.PRESSION,
        Grandeur.PRESSION_DIFFERENTIELLE,
    )

    /**
     * Ce qui se décale. Le vide n'y est pas : un décalage de quelques microns
     * fausserait la fin du tirage, la seule partie qui compte. Les saturations de
     * l'instrument non plus : elles servent à le comparer, pas à calculer.
     */
    private val CORRIGEABLES = PRESSIONS + listOf(
        Grandeur.TEMPERATURE_1,
        Grandeur.TEMPERATURE_2,
        Grandeur.TEMPERATURE,
        Grandeur.TEMPERATURE_SURFACE,
        Grandeur.TEMPERATURE_AIR,
        Grandeur.HUMIDITE,
    )

    fun corrigeable(grandeur: Grandeur): Boolean = grandeur in CORRIGEABLES

    /** Le plus petit cran de réglage : la dernière décimale affichée. */
    fun cran(grandeur: Grandeur): Double = if (grandeur.decimales >= 2) 0.01 else 0.1

    /**
     * Au-delà, ce n'est plus un capteur qui dérive mais un circuit encore sous
     * pression — ou au vide. En faire le zéro afficherait « 0 bar » sur un
     * flexible plein, ce qui est le seul défaut dangereux de cette fonction.
     */
    fun limiteZero(grandeur: Grandeur): Double = if (grandeur == Grandeur.PRESSION_DIFFERENTIELLE) 100.0 else 0.5

    fun appliquer(brute: Lecture, decalages: Map<Grandeur, Double>): Lecture =
        if (decalages.isEmpty()) {
            brute
        } else {
            brute.copy(mesures = brute.mesures.map { m -> decalages[m.grandeur]?.let { m.copy(valeur = m.valeur + it) } ?: m })
        }

    fun pressions(brute: Lecture): List<Mesure> = PRESSIONS.mapNotNull { g -> brute.valeur(g)?.let { Mesure(g, it) } }

    /**
     * Le zéro de toutes les pressions d'une lecture **brute**, et non corrigée :
     * refaire le zéro remplace le précédent au lieu de s'y ajouter.
     */
    fun zero(brute: Lecture): Zero {
        val (faisables, refusees) = pressions(brute).partition { abs(it.valeur) <= limiteZero(it.grandeur) }
        return Zero(faisables.associate { it.grandeur to -it.valeur }, refusees)
    }
}

/** Les décalages qu'un zéro pose, et les pressions trop loin de zéro pour l'accepter. */
data class Zero(val decalages: Map<Grandeur, Double>, val refusees: List<Mesure>)
