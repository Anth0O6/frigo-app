package com.frigopro.app.data.instruments

/**
 * Ce qu'un instrument peut mesurer, dans l'unité où FrigoPro le range.
 *
 * Une seule unité par grandeur, et ce sont celles de l'application : le bar
 * **relatif** pour les pressions, comme sur un manomètre et comme dans
 * [com.frigopro.app.data.Releve] ; le micron pour le vide, parce que c'est
 * l'unité dans laquelle se fixent les objectifs de tirage ; le degré Celsius
 * pour les températures. Chaque pilote convertit à la réception ce que
 * l'instrument envoie — psi × 10 chez Elitech, flottants chez testo — si bien que
 * rien en aval n'a à savoir d'où vient un chiffre.
 */
enum class Grandeur(val libelle: String, val unite: String, val decimales: Int) {
    BASSE_PRESSION("Basse pression", "bar", 2),
    HAUTE_PRESSION("Haute pression", "bar", 2),

    /** La pression d'un mano seul, qui ne sait pas de quel côté on l'a branché. */
    PRESSION("Pression", "bar", 2),
    PRESSION_DIFFERENTIELLE("Pression différentielle", "Pa", 1),
    TEMPERATURE_1("Température 1", "°C", 1),
    TEMPERATURE_2("Température 2", "°C", 1),
    TEMPERATURE("Température", "°C", 1),
    TEMPERATURE_SURFACE("Température de surface", "°C", 1),
    TEMPERATURE_AIR("Température d'air", "°C", 1),
    HUMIDITE("Humidité relative", "%", 1),
    VIDE("Vide", "µm", 0),
    POIDS("Poids", "kg", 3),
    VITESSE_AIR("Vitesse d'air", "m/s", 2),
    FUITE("Détection de fuite", "", 0),

    /**
     * Les saturations que **l'instrument** a calculées, quand il le fait (DMG,
     * MS-200Plus). FrigoPro ne s'en sert pas pour ses propres écarts — il les
     * recalcule sur ses courbes — mais il les compare, et signale un désaccord :
     * un fluide mal choisi sur le manifold se voit d'abord là.
     */
    EVAPORATION_INSTRUMENT("Évaporation (instrument)", "°C", 1),
    CONDENSATION_INSTRUMENT("Condensation (instrument)", "°C", 1),
}

/** Une valeur lue, dans l'unité de sa [grandeur]. */
data class Mesure(val grandeur: Grandeur, val valeur: Double)

/**
 * Une lecture qui n'est pas un nombre : capteur absent, hors gamme.
 *
 * Elle est gardée à part plutôt que codée en `NaN` : « sonde débranchée » et
 * « pression hors gamme » n'appellent pas le même geste, et l'écran doit pouvoir
 * dire lequel.
 */
enum class Anomalie(val libelle: String) {
    ABSENTE("—"),
    HORS_GAMME_HAUT("OH"),
    HORS_GAMME_BAS("OL"),
    ERREUR("Err"),
}

/** Ce qu'un message d'instrument a appris : des mesures, des anomalies, l'état. */
data class Lecture(
    val mesures: List<Mesure> = emptyList(),
    val anomalies: Map<Grandeur, Anomalie> = emptyMap(),
    val batteriePourcent: Int? = null,
    /** Le fluide affiché par un manifold, s'il en annonce un. */
    val fluide: String? = null,
) {
    val vide: Boolean
        get() = mesures.isEmpty() && anomalies.isEmpty() && batteriePourcent == null && fluide == null

    fun valeur(grandeur: Grandeur): Double? = mesures.lastOrNull { it.grandeur == grandeur }?.valeur

    /**
     * Ajoute ce qu'a appris une lecture plus récente.
     *
     * Une sonde testo envoie ses grandeurs une à une ; un manifold les envoie
     * toutes à la fois. Fusionner grandeur par grandeur traite les deux pareil :
     * ce qui arrive remplace, ce qui n'est pas dans le message reste.
     */
    fun fusionner(nouvelle: Lecture): Lecture {
        val arrivees = nouvelle.mesures.map { it.grandeur }.toSet() + nouvelle.anomalies.keys
        return Lecture(
            mesures = mesures.filterNot { it.grandeur in arrivees } + nouvelle.mesures,
            anomalies = anomalies.filterKeys { it !in arrivees } + nouvelle.anomalies,
            batteriePourcent = nouvelle.batteriePourcent ?: batteriePourcent,
            fluide = nouvelle.fluide ?: fluide,
        )
    }

    companion object {
        val RIEN = Lecture()
    }
}

/** Conversions de lecture, aux facteurs exacts des définitions. */
internal object Unites {

    const val BAR_PAR_PSI = 0.0689475729

    fun psiEnBar(psi: Double): Double = psi * BAR_PAR_PSI

    fun paEnBar(pa: Double): Double = pa / 100_000.0
}
