package com.frigopro.app.data

import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * L'enregistrement qui tourne tout seul tant que les sondes parlent.
 *
 * « Enregistrer la mesure » garde un instant choisi ; celui-ci garde **tout ce
 * qui s'est passé entre-temps**, sans qu'on ait eu à y penser. Il produit une
 * [MesureEnregistree] ordinaire — les dernières valeurs, et la courbe qui y mène
 * dans `serie` —, qui se relit, s'exporte et se sauvegarde donc comme les autres.
 *
 * **Un point toutes les cinq secondes, puis de plus en plus espacés.** Une
 * courbe d'une journée au pas de cinq secondes pèserait un demi-mégaoctet par
 * ligne de base ; passé [POINTS_MAXIMUM], un point sur deux est retiré et le pas
 * double. La courbe couvre toujours la mesure entière, avec au moins cent vingt
 * points, et son poids est borné.
 *
 * Un enregistrement **se referme et un autre commence** quand on change de
 * fluide ou de mode — c'est une autre machine, ou une autre façon de la lire —,
 * et quand les sondes se sont tues plus de [SILENCE_MAXIMUM] : relier deux
 * machines par un trait droit inventerait ce qui s'est passé entre elles.
 *
 * Aucune horloge ici : le temps est celui des mesures qu'on lui donne, ce qui
 * laisse tout éprouver sans attendre.
 */
class EnregistrementContinu {

    private var id: String = ""
    private var derniere: MesureEnregistree? = null
    private var points: List<PointSerie> = emptyList()
    private var pas = PAS_INITIAL_S

    var debut: Instant? = null
        private set

    /**
     * Ajoute une mesure. Rend l'enregistrement **précédent** quand celle-ci en
     * ouvre un nouveau, pour qu'il soit écrit une dernière fois.
     */
    fun noter(mesure: MesureEnregistree): MesureEnregistree? {
        val avant = derniere
        val rupture = avant != null && (
            avant.fluide != mesure.fluide ||
                avant.mode != mesure.mode ||
                Duration.between(avant.prisLe, mesure.prisLe) > SILENCE_MAXIMUM
            )
        val clos = if (rupture) clore() else null

        val depart = debut ?: mesure.prisLe.also {
            debut = it
            id = UUID.randomUUID().toString()
        }
        derniere = mesure
        val secondes = Duration.between(depart, mesure.prisLe).toMillis() / 1000.0
        val precedent = points.lastOrNull()
        // La demi-seconde de tolérance : une boucle de cinq secondes n'est jamais
        // exactement à l'heure, et un point sur deux sauterait.
        if (precedent == null || secondes - precedent.s >= pas - TOLERANCE_S) {
            points = points + mesure.enPoint(secondes)
            if (points.size > POINTS_MAXIMUM) {
                points = points.filterIndexed { i, _ -> i % 2 == 0 }
                pas *= 2
            }
        }
        return clos
    }

    /** L'enregistrement tel qu'il est, ou `null` tant qu'il est trop court pour dire quelque chose. */
    fun instantane(): MesureEnregistree? {
        val m = derniere ?: return null
        if (Duration.between(debut ?: return null, m.prisLe) < DUREE_MINIMUM) return null
        return m.copy(id = id, serie = serieEnTexte(points))
    }

    fun clore(): MesureEnregistree? = instantane().also { abandonner() }

    /** Oublie l'enregistrement en cours : l'utilisateur vient de supprimer sa ligne. */
    fun abandonner() {
        id = ""
        debut = null
        derniere = null
        points = emptyList()
        pas = PAS_INITIAL_S
    }

    fun estEnCours(id: String): Boolean = debut != null && this.id == id

    private fun MesureEnregistree.enPoint(secondes: Double) = PointSerie(
        s = secondes,
        bp = bpBar, hp = hpBar,
        sh = surchauffeK, sc = sousRefroidissementK,
        tEvap = evaporationC, tCond = condensationC,
        tAsp = aspirationC, tLiq = liquideC,
        tRep = repriseC, tSouf = soufflageC, tExt = exterieurC,
    )

    companion object {
        const val PAS_INITIAL_S = 5.0
        const val POINTS_MAXIMUM = 240
        private const val TOLERANCE_S = 0.5
        val SILENCE_MAXIMUM: Duration = Duration.ofMinutes(15)

        /** En dessous, c'est une sonde allumée par curiosité, pas une mesure. */
        val DUREE_MINIMUM: Duration = Duration.ofMinutes(1)
    }
}
