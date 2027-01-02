package com.frigopro.app.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Les deux sondes d'un split Daikin R32, et ce qu'elles lisent.
 *
 * Les valeurs sont celles que Daikin imprime, et non une loi en « B » qu'on
 * aurait ajustée : un technicien doit pouvoir les confronter ligne à ligne au
 * manuel. Groupe extérieur de −20 à 50 °C et unité intérieure : manuel
 * SM-5WMY-A3 (RXC/RXN), p. 72-73. Groupe de 60 à 80 °C : ESIE16-02B (R32 série
 * M), p. 57, dont les lignes de 54 à 58 °C sont décalées à l'impression et **ne
 * sont donc pas reprises**.
 *
 * Aucun de ces manuels n'est celui de l'ARXC35E, introuvable : ce sont des
 * repères, et l'écran le dit.
 */
enum class SondeDaikin(
    val libelle: String,
    val emplacement: String,
    /** Température en °C, résistance en kΩ, de la plus froide à la plus chaude. */
    val points: List<Pair<Int, Double>>,
) {
    GROUPE(
        "Groupe ext. · 20 kΩ",
        "Air extérieur, échangeur et refoulement, sur la fiche S90 de la carte du groupe.",
        listOf(
            -20 to 211.0, -15 to 150.0, -10 to 116.5, -5 to 88.0, 0 to 67.2, 5 to 51.9,
            10 to 40.0, 15 to 31.8, 20 to 25.0, 25 to 20.0, 30 to 16.0, 35 to 13.0,
            40 to 10.6, 45 to 8.7, 50 to 7.2, 60 to 4.87, 70 to 3.44, 80 to 2.47,
        ),
    ),
    INTERIEUR(
        "Unité int. · 10 kΩ",
        "Ambiance et échangeur intérieur. Selon les séries, l'échangeur est parfois en " +
            "20 kΩ : si la valeur lue est à peu près le double, comparez à l'autre table.",
        listOf(
            -10 to 45.3, -5 to 35.7, 0 to 28.4, 5 to 22.7, 10 to 18.3, 15 to 14.9,
            20 to 12.2, 25 to 10.0, 30 to 8.27, 35 to 6.88, 40 to 5.75, 45 to 4.84,
            50 to 4.09, 60 to 2.96, 70 to 2.17, 80 to 1.62, 90 to 1.23,
        ),
    ),
    ;

    /** La résistance attendue, `null` hors de la table : rien n'est extrapolé. */
    fun resistanceA(temperature: Double): Double? {
        val (a, b) = points.zipWithNext()
            .firstOrNull { (a, b) -> temperature >= a.first && temperature <= b.first }
            ?: return null
        val part = (temperature - a.first) / (b.first - a.first)
        // Une CTN est presque une droite en logarithme, pas en kΩ.
        return exp(ln(a.second) + part * (ln(b.second) - ln(a.second)))
    }

    /** La température que la carte croit lire pour cette résistance. */
    fun temperaturePour(resistance: Double): Double? {
        if (resistance <= 0.0) return null
        val (a, b) = points.zipWithNext()
            .firstOrNull { (a, b) -> resistance <= a.second && resistance >= b.second }
            ?: return null
        val part = (ln(resistance) - ln(a.second)) / (ln(b.second) - ln(a.second))
        return a.first + part * (b.first - a.first)
    }
}

/** Ce que dit une sonde comparée à un thermomètre posé à côté d'elle. */
sealed interface LectureSonde {
    /** La température réelle sort de la table : rien à comparer. */
    data object HorsTable : LectureSonde

    data class Coherente(val attendue: Double, val lue: Double) : LectureSonde

    /** [lue] est `null` quand la résistance sort de la table : coupure ou court-circuit. */
    data class Ecart(val attendue: Double, val lue: Double?, val tropChaud: Boolean) : LectureSonde
}

/** Un contrôle du défaut, dans l'ordre où le faire. */
data class ControleDaikin(val titre: String, val detail: String)

object DepannageDaikin {

    /**
     * L'écart toléré, en kelvins. Daikin donne ±5 % sur les sondes du groupe,
     * soit environ 1 K ; le reste couvre le thermomètre et le contact.
     */
    const val ECART_TOLERE_K = 3.0

    const val REPERES =
        "Repères tirés de manuels Daikin de modèles proches (RXC/RXN et série M en R32), " +
            "pas de celui de l'ARXC-E. Le manuel de la machine fait foi."

    const val SECURITE =
        "Coupez au disjoncteur et contrôlez que les condensateurs sont déchargés avant de " +
            "toucher la carte. Le R32 est inflammable : ventilez, aucune flamme."

    const val SEUILS_F3 =
        "F3 : refoulement du compresseur trop chaud. Il ralentit au-dessus de 102 °C, " +
            "s'arrête au-dessus de 110 °C et reprend son régime normal sous 90 °C."

    /** Le F3, dans l'ordre : ce qui se voit sans outil d'abord, la carte en dernier. */
    val CONTROLES_F3 = listOf(
        ControleDaikin(
            "Vannes de service",
            "Liquide et gaz ouvertes à fond. À voir en premier sur une pose récente.",
        ),
        ControleDaikin(
            "Sonde de refoulement",
            "Bien clipsée sur le tube, puis mesurée débranchée (S90). Trop basse en kΩ, " +
                "elle fait croire à un tube trop chaud.",
        ),
        ControleDaikin(
            "Fuite et charge",
            "Cherchez la fuite aux dudgeons. ARXC35E : 0,75 kg de R32 jusqu'à 7,5 m de " +
                "liaison, puis 17 g par mètre. Dans le doute, récupérez et pesez.",
        ),
        ControleDaikin(
            "Détendeur électronique (S20)",
            "Il claque à la remise sous tension. Sinon, continuité débranché : 1-6, 3-6, " +
                "2-5, 4-5 (fiche à 5 fils : 1-6, 2-6, 3-6, 4-6). Pas de continuité : bobine. " +
                "Continuité sans claquement : carte.",
        ),
        ControleDaikin(
            "Vanne 4 voies (S80)",
            "Bobine débranchée : 560 Ω ± 56. En chauffage, compresseur en marche : 180 à " +
                "280 V continu. En froid, elle n'est pas alimentée.",
        ),
        ControleDaikin(
            "Humidité ou air dans le circuit",
            "Récupérez, tirez au vide, rechargez en fluide neuf, à la balance.",
        ),
        ControleDaikin(
            "Carte du groupe",
            "En dernier, quand tout ce qui précède est bon.",
        ),
    )

    fun comparer(sonde: SondeDaikin, temperatureReelle: Double, resistance: Double): LectureSonde {
        val attendue = sonde.resistanceA(temperatureReelle) ?: return LectureSonde.HorsTable
        val lue = sonde.temperaturePour(resistance)
        return if (lue != null && abs(lue - temperatureReelle) <= ECART_TOLERE_K) {
            LectureSonde.Coherente(attendue, lue)
        } else {
            LectureSonde.Ecart(attendue, lue, tropChaud = resistance < attendue)
        }
    }
}
