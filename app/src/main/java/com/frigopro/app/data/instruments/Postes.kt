package com.frigopro.app.data.instruments

/**
 * Ce qu'il faut mesurer pour un bilan, indépendamment de l'instrument qui le mesure.
 *
 * Un même poste se remplit de plusieurs façons : la basse pression vient d'un
 * manifold, ou d'un mano posé sur l'aspiration ; la température d'aspiration
 * vient d'une pince testo nommée « Pince aspi », ou de la pince rouge branchée au
 * manifold. Le calcul ne veut connaître que le poste.
 */
enum class Poste(val libelle: String, val court: String) {
    BP("Basse pression", "BP"),
    HP("Haute pression", "HP"),
    ASPIRATION("Température d'aspiration", "T asp."),
    LIQUIDE("Température liquide", "T liq."),
    REPRISE("Reprise d'air", "Reprise"),
    SOUFFLAGE("Soufflage", "Soufflage"),
    /** L'air qui entre dans l'unité extérieure : le condenseur en froid, l'évaporateur en PAC. */
    EXTERIEUR("Air extérieur", "Air ext."),
}

/** Une grandeur d'un instrument précis. */
data class Source(val adresse: String, val grandeur: Grandeur)

object Affectation {

    private val TEMPERATURES = listOf(
        Grandeur.TEMPERATURE,
        Grandeur.TEMPERATURE_SURFACE,
        Grandeur.TEMPERATURE_AIR,
        Grandeur.TEMPERATURE_1,
        Grandeur.TEMPERATURE_2,
    )

    /** Les grandeurs qui peuvent remplir un poste, par ordre de préférence. */
    fun grandeursPour(poste: Poste): List<Grandeur> = when (poste) {
        Poste.BP -> listOf(Grandeur.BASSE_PRESSION, Grandeur.PRESSION)
        Poste.HP -> listOf(Grandeur.HAUTE_PRESSION, Grandeur.PRESSION)
        else -> TEMPERATURES
    }

    /**
     * Qui mesure quoi, quand personne n'a rien choisi.
     *
     * Le **rôle** donné à une sonde l'emporte : une pince nommée pour l'aspiration
     * mesure l'aspiration, même si un manifold a ses propres pinces branchées. À
     * défaut, un manifold remplit ses quatre postes comme le fait son propre écran
     * — pince 1 à l'aspiration, pince 2 au liquide. Un poste qu'aucun instrument ne
     * peut remplir reste vide plutôt que d'être deviné.
     */
    fun automatique(instruments: List<InstrumentConnu>, lectures: Map<String, Lecture>): Map<Poste, Source> {
        val presents = instruments.filter { lectures[it.adresse]?.mesures?.isNotEmpty() == true }
        fun offre(i: InstrumentConnu, g: Grandeur) = lectures[i.adresse]?.valeur(g) != null
        fun temperatureDe(i: InstrumentConnu): Grandeur? = TEMPERATURES.firstOrNull { offre(i, it) }
        fun parRole(vararg roles: Role): Source? = presents
            .filter { it.role in roles && it.categorie != Categorie.MANIFOLD }
            .firstNotNullOfOrNull { i -> temperatureDe(i)?.let { Source(i.adresse, it) } }
        fun parGrandeur(g: Grandeur, filtre: (InstrumentConnu) -> Boolean = { true }): Source? =
            presents.firstOrNull { filtre(it) && offre(it, g) }?.let { Source(it.adresse, g) }

        val resultat = mutableMapOf<Poste, Source>()
        (
            parGrandeur(Grandeur.BASSE_PRESSION)
                ?: parGrandeur(Grandeur.PRESSION) { it.role == Role.ASPIRATION }
            )?.let { resultat[Poste.BP] = it }
        (
            parGrandeur(Grandeur.HAUTE_PRESSION)
                ?: parGrandeur(Grandeur.PRESSION) { it.role == Role.LIQUIDE || it.role == Role.REFOULEMENT }
            )?.let { resultat[Poste.HP] = it }
        (parRole(Role.ASPIRATION) ?: parGrandeur(Grandeur.TEMPERATURE_1) { it.categorie == Categorie.MANIFOLD })
            ?.let { resultat[Poste.ASPIRATION] = it }
        (parRole(Role.LIQUIDE) ?: parGrandeur(Grandeur.TEMPERATURE_2) { it.categorie == Categorie.MANIFOLD })
            ?.let { resultat[Poste.LIQUIDE] = it }
        parRole(Role.REPRISE)?.let { resultat[Poste.REPRISE] = it }
        parRole(Role.SOUFFLAGE)?.let { resultat[Poste.SOUFFLAGE] = it }
        parRole(Role.EXTERIEUR)?.let { resultat[Poste.EXTERIEUR] = it }
        return resultat
    }

    /** Toutes les sources possibles d'un poste, pour le choix à la main. */
    fun candidates(poste: Poste, instruments: List<InstrumentConnu>, lectures: Map<String, Lecture>): List<Source> =
        instruments.flatMap { i ->
            grandeursPour(poste).filter { lectures[i.adresse]?.valeur(it) != null }.map { Source(i.adresse, it) }
        }

    /**
     * La température d'une sonde posée sur un tuyau d'eau.
     *
     * L'eau n'est pas un [Poste] : les postes sont ceux du circuit frigorifique, et
     * la mesure en direct les affiche tous. Y ajouter l'aller et le retour aurait
     * laissé deux cases vides sous les yeux de qui règle un split. Le rôle suffit,
     * et il n'y a rien à deviner sans lui.
     */
    fun temperatureParRole(role: Role, instruments: List<InstrumentConnu>, lectures: Map<String, Lecture>): Double? =
        instruments.filter { it.role == role }.firstNotNullOfOrNull { i ->
            TEMPERATURES.firstNotNullOfOrNull { lectures[i.adresse]?.valeur(it) }
        }

    fun valeur(source: Source?, lectures: Map<String, Lecture>): Double? =
        source?.let { lectures[it.adresse]?.valeur(it.grandeur) }
}
