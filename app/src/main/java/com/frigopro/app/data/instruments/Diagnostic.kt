package com.frigopro.app.data.instruments

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Le détendeur de la machine : c'est lui qui décide de la surchauffe visée.
 *
 * Un détendeur électronique tient une surchauffe serrée, un thermostatique une
 * plage plus large, et un capillaire ne régule rien du tout : sa surchauffe
 * dépend de la charge et des conditions, et juger un capillaire sur la plage d'un
 * électronique ferait conclure à tort à un défaut de charge.
 */
enum class Detendeur(val libelle: String, val surchauffe: Plage, val sousRefroidissement: Plage) {
    THERMOSTATIQUE("Thermostatique", Plage(4.0, 8.0), Plage(3.0, 8.0)),
    ELECTRONIQUE("Électronique", Plage(3.0, 6.0), Plage(3.0, 8.0)),
    CAPILLAIRE("Capillaire", Plage(5.0, 12.0), Plage(2.0, 10.0)),
}

/**
 * Ce que fait la machine, et donc ce qu'on attend de ses échangeurs.
 *
 * Les repères sont ceux d'un échangeur à air, en régime établi. Ce sont des
 * **ordres de grandeur du métier**, pas des valeurs constructeur : une machine
 * qui en sort n'est pas en panne, elle mérite qu'on regarde pourquoi.
 *
 * - **approche évaporateur** : air entrant dans l'évaporateur − température
 *   d'évaporation (rosée) ;
 * - **approche condenseur** : température de condensation (bulle) − air entrant
 *   dans le condenseur ;
 * - **écart d'air** : ce que l'évaporateur retire à l'air qui le traverse ;
 * - **taux de compression** : pressions absolues, refoulement sur aspiration.
 *
 * En pompe à chaleur, les rôles s'inversent : l'évaporateur est dehors, le
 * condenseur dans la pièce.
 */
enum class Application(
    val libelle: String,
    val chauffage: Boolean,
    val approcheEvaporateur: Plage,
    val approcheCondenseur: Plage,
    val ecartAir: Plage,
    val tauxCompression: Plage,
) {
    CLIM("Clim", false, Plage(10.0, 18.0), Plage(8.0, 17.0), Plage(8.0, 14.0), Plage(2.2, 5.0)),
    POSITIF("Froid +", false, Plage(5.0, 10.0), Plage(8.0, 17.0), Plage(3.0, 7.0), Plage(2.5, 7.0)),
    NEGATIF("Froid −", false, Plage(4.0, 8.0), Plage(8.0, 17.0), Plage(2.0, 6.0), Plage(4.0, 10.0)),
    PAC("PAC · chaud", true, Plage(5.0, 12.0), Plage(12.0, 25.0), Plage(10.0, 25.0), Plage(2.2, 6.0)),
}

/** Les plages auxquelles se juge un relevé. */
data class Cibles(
    val surchauffe: Plage,
    val sousRefroidissement: Plage,
    val approcheEvaporateur: Plage,
    val approcheCondenseur: Plage,
    val ecartAir: Plage,
    val tauxCompression: Plage,
) {
    fun plage(i: Indicateur): Plage = when (i) {
        Indicateur.SURCHAUFFE -> surchauffe
        Indicateur.SOUS_REFROIDISSEMENT -> sousRefroidissement
        Indicateur.APPROCHE_EVAPORATEUR -> approcheEvaporateur
        Indicateur.APPROCHE_CONDENSEUR -> approcheCondenseur
        Indicateur.ECART_AIR -> ecartAir
        Indicateur.TAUX_COMPRESSION -> tauxCompression
    }

    companion object {
        fun pour(detendeur: Detendeur, application: Application) = Cibles(
            surchauffe = detendeur.surchauffe,
            sousRefroidissement = detendeur.sousRefroidissement,
            approcheEvaporateur = application.approcheEvaporateur,
            approcheCondenseur = application.approcheCondenseur,
            ecartAir = application.ecartAir,
            tauxCompression = application.tauxCompression,
        )
    }
}

/** Ce que le diagnostic regarde. Chacun peut manquer : il manque alors, sans être deviné. */
enum class Indicateur(
    val libelle: String,
    val court: String,
    val unite: String,
    val decimales: Int = 1,
    /** Pour accorder « haute » ou « haut » : une piste se lit en français, pas en code. */
    val feminin: Boolean = false,
) {
    SURCHAUFFE("Surchauffe", "SH", "K", feminin = true),
    SOUS_REFROIDISSEMENT("Sous-refroidissement", "SC", "K"),
    APPROCHE_EVAPORATEUR("Approche évaporateur", "Appr. évap.", "K", feminin = true),
    APPROCHE_CONDENSEUR("Approche condenseur", "Appr. cond.", "K", feminin = true),
    ECART_AIR("Écart d'air", "ΔT air", "K"),
    TAUX_COMPRESSION("Taux de compression", "Taux", "", 2),
}

/** Les températures d'air que le bilan ne porte pas, et dont les approches ont besoin. */
data class AirsEchangeurs(
    /** L'air qui entre dans l'évaporateur : la reprise en froid, l'air extérieur en PAC. */
    val entreeEvaporateurC: Double? = null,
    /** L'air qui entre dans le condenseur : l'air extérieur en froid, la reprise en PAC. */
    val entreeCondenseurC: Double? = null,
)

/** Un indicateur mesuré, et où il tombe par rapport à sa plage. */
data class Constat(val indicateur: Indicateur, val valeur: Double, val plage: Plage) {
    val position: Position get() = plage.position(valeur)
}

/** Ce que les courbes disent et qu'un relevé seul ne dit pas. */
data class Tendances(
    /** La surchauffe oscille : le détendeur cherche sans trouver. */
    val pompage: Boolean = false,
    /** La haute pression grimpe encore sur la fenêtre observée. */
    val hpMontante: Boolean = false,
)

/** Le degré de confiance d'une piste : combien d'indicateurs la soutiennent, et combien la contredisent. */
enum class Confiance(val libelle: String) { FAIBLE("Piste faible"), MOYENNE("Piste sérieuse"), FORTE("Piste forte") }

/** Une cause possible, avec ce qui la soutient et le contrôle qui la tranche. */
data class Piste(
    val cause: CauseType,
    val score: Double,
    val confiance: Confiance,
    val pour: List<Constat>,
    val contre: List<Constat>,
    val parTendance: Boolean = false,
)

/** Le résultat d'une analyse. */
data class Analyse(
    val constats: List<Constat>,
    val pistes: List<Piste>,
    /** Les indicateurs absents qui départageraient les premières pistes. */
    val manquants: List<Indicateur>,
) {
    /** Assez d'indicateurs, tous dans leur plage : rien ne ressort. */
    val toutDansLesCibles: Boolean
        get() = constats.size >= 2 && constats.all { it.position == Position.DANS_LA_CIBLE } && pistes.isEmpty()
}

/**
 * Le catalogue des causes, chacune décrite par sa **signature** : ce que chaque
 * indicateur devrait montrer si elle était la bonne.
 *
 * La signature ne liste que ce qui discrimine. Un indicateur qui n'y figure pas
 * ne dit rien pour ou contre la cause ; un indicateur attendu **dans la cible**
 * sert à la distinguer d'une voisine — un filtre colmaté et un manque de fluide
 * montrent tous deux une surchauffe haute, et c'est le sous-refroidissement qui
 * les sépare.
 */
enum class CauseType(
    val intitule: String,
    val controle: String,
    val signature: Map<Indicateur, Position>,
) {
    MANQUE_FLUIDE(
        "Manque de fluide",
        "Voyant liquide : des bulles en continu ? Rechercher la fuite au détecteur avant tout complément, et consigner.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.HAUT,
            Indicateur.SOUS_REFROIDISSEMENT to Position.BAS,
            Indicateur.APPROCHE_EVAPORATEUR to Position.HAUT,
            Indicateur.APPROCHE_CONDENSEUR to Position.BAS,
        ),
    ),
    RESTRICTION_LIQUIDE(
        "Restriction sur la ligne liquide",
        "Écart de température entre l'entrée et la sortie du filtre déshydrateur : au-delà de 2 K, il est colmaté. Vérifier aussi l'ouverture de chaque vanne.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.HAUT,
            Indicateur.SOUS_REFROIDISSEMENT to Position.HAUT,
            Indicateur.APPROCHE_EVAPORATEUR to Position.HAUT,
            Indicateur.APPROCHE_CONDENSEUR to Position.DANS_LA_CIBLE,
        ),
    ),
    DETENDEUR_FERME(
        "Détendeur trop fermé",
        "Bulbe serré et isolé, égalisation externe raccordée ? Ouvrir d'un quart de tour : la surchauffe doit descendre dans les dix minutes.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.HAUT,
            Indicateur.SOUS_REFROIDISSEMENT to Position.DANS_LA_CIBLE,
            Indicateur.APPROCHE_EVAPORATEUR to Position.HAUT,
        ),
    ),
    EXCES_CHARGE(
        "Excès de charge",
        "Le condenseur est-il propre et bien ventilé ? Si oui, récupérer par petites quantités en suivant le sous-refroidissement, et consigner.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.BAS,
            Indicateur.SOUS_REFROIDISSEMENT to Position.HAUT,
            Indicateur.APPROCHE_CONDENSEUR to Position.HAUT,
        ),
    ),
    DETENDEUR_OUVERT(
        "Détendeur trop ouvert, ou bulbe mal posé",
        "Bulbe sur une partie horizontale propre de l'aspiration, à 1 h ou 5 h, serré et isolé ? Refermer d'un quart de tour. Carter givré : arrêter, risque de coup de liquide.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.BAS,
            Indicateur.SOUS_REFROIDISSEMENT to Position.DANS_LA_CIBLE,
            Indicateur.APPROCHE_EVAPORATEUR to Position.BAS,
        ),
    ),
    EVAPORATEUR_AIR(
        "Évaporateur : manque d'air, encrassé ou givré",
        "Filtre, ailettes, givre, rotation du ventilateur : l'air passe-t-il ? En froid commercial, vérifier que le dégivrage se déroule et se termine.",
        mapOf(
            Indicateur.SURCHAUFFE to Position.BAS,
            Indicateur.APPROCHE_EVAPORATEUR to Position.HAUT,
            Indicateur.ECART_AIR to Position.HAUT,
        ),
    ),
    CONDENSEUR(
        "Condenseur encrassé ou mal ventilé",
        "Ailettes du condenseur, rotation et sens des ventilateurs, pas de recyclage d'air chaud (groupe en recoin, sous un auvent).",
        mapOf(
            Indicateur.SOUS_REFROIDISSEMENT to Position.DANS_LA_CIBLE,
            Indicateur.APPROCHE_CONDENSEUR to Position.HAUT,
            Indicateur.TAUX_COMPRESSION to Position.HAUT,
        ),
    ),
    INCONDENSABLES(
        "Incondensables dans le circuit",
        "Machine à l'arrêt, ventilateurs tournant jusqu'à stabilisation : une pression supérieure à la saturation à la température ambiante signe des incondensables.",
        mapOf(
            Indicateur.SOUS_REFROIDISSEMENT to Position.HAUT,
            Indicateur.APPROCHE_CONDENSEUR to Position.HAUT,
            Indicateur.TAUX_COMPRESSION to Position.HAUT,
        ),
    ),
    COMPRESSEUR(
        "Compresseur qui ne comprime plus assez",
        "Intensité absorbée sous la nominale, refoulement anormalement froid ? Sur une PAC, une vanne d'inversion qui fuit donne la même image.",
        mapOf(
            Indicateur.APPROCHE_EVAPORATEUR to Position.BAS,
            Indicateur.APPROCHE_CONDENSEUR to Position.BAS,
            Indicateur.TAUX_COMPRESSION to Position.BAS,
        ),
    ),
    POMPAGE(
        "Détendeur qui pompe",
        "Bulbe mal fixé ou mal isolé, détendeur surdimensionné, ou réglage d'un détendeur électronique trop nerveux : stabiliser avant de juger la charge.",
        emptyMap(),
    ),
}

/**
 * L'aide au dépannage, à sept indicateurs et sur les tendances.
 *
 * Elle reprend le parti de [com.frigopro.app.data.Depannage] — **des pistes,
 * jamais un verdict**, et le contrôle qui tranche chacune — en regardant tout ce
 * que les sondes donnent : la surchauffe et le sous-refroidissement ne
 * distinguent pas un évaporateur encrassé d'un détendeur, l'approche
 * évaporateur et l'écart d'air le font.
 *
 * Le score d'une cause est la somme, indicateur par indicateur de sa signature,
 * de ce qui la soutient moins ce qui la contredit, rapportée à ce qui a pu être
 * jugé. Un indicateur absent ne compte **ni pour ni contre** : c'est ce qui
 * permet d'analyser un relevé à deux grandeurs comme un relevé à sept, en le
 * disant moins sûr. Une cause n'est retenue que si au moins un écart hors cible
 * la soutient — une signature faite seulement de « dans la cible » ne désigne
 * pas une panne.
 */
object MoteurDiagnostic {

    /** Pistes retenues au plus : au-delà, on ne lit plus. */
    const val PISTES_MAX = 4

    fun indicateurs(bilan: BilanFrigo, airs: AirsEchangeurs): Map<Indicateur, Double> = buildMap {
        bilan.surchauffeK?.let { put(Indicateur.SURCHAUFFE, it) }
        bilan.sousRefroidissementK?.let { put(Indicateur.SOUS_REFROIDISSEMENT, it) }
        ecart(airs.entreeEvaporateurC, bilan.evaporationC)?.let { put(Indicateur.APPROCHE_EVAPORATEUR, it) }
        ecart(bilan.condensationC, airs.entreeCondenseurC)?.let { put(Indicateur.APPROCHE_CONDENSEUR, it) }
        bilan.ecartAirK?.let { put(Indicateur.ECART_AIR, it) }
        bilan.tauxCompression?.let { put(Indicateur.TAUX_COMPRESSION, it) }
    }

    fun analyser(valeurs: Map<Indicateur, Double>, cibles: Cibles, tendances: Tendances = Tendances()): Analyse {
        val constats = Indicateur.entries.mapNotNull { i -> valeurs[i]?.let { Constat(i, it, cibles.plage(i)) } }
        val parIndicateur = constats.associateBy { it.indicateur }

        val pistes = CauseType.entries.mapNotNull { cause ->
            if (cause == CauseType.POMPAGE) {
                return@mapNotNull if (tendances.pompage) {
                    Piste(cause, 1.0, Confiance.FORTE, pour = emptyList(), contre = emptyList(), parTendance = true)
                } else {
                    null
                }
            }
            noter(cause, parIndicateur, tendances)
        }.sortedWith(compareByDescending<Piste> { it.score }.thenByDescending { it.pour.size })
            .take(PISTES_MAX)

        val tete = pistes.take(3).flatMap { it.cause.signature.keys }.toSet()
        val manquants = Indicateur.entries.filter { it in tete && it !in parIndicateur }
        return Analyse(constats, pistes, manquants)
    }

    private fun noter(cause: CauseType, constats: Map<Indicateur, Constat>, tendances: Tendances): Piste? {
        var points = 0.0
        var possibles = 0.0
        val pour = mutableListOf<Constat>()
        val contre = mutableListOf<Constat>()
        cause.signature.forEach { (indicateur, attendu) ->
            val c = constats[indicateur] ?: return@forEach
            val poids = if (attendu == Position.DANS_LA_CIBLE) 1.0 else 2.0
            possibles += poids
            when {
                c.position == attendu -> { points += poids; pour += c }
                // L'inverse de ce qu'on attend : une surchauffe basse là où la
                // cause la voudrait haute contredit franchement.
                attendu != Position.DANS_LA_CIBLE && c.position != Position.DANS_LA_CIBLE -> { points -= poids; contre += c }
                // Dans la cible là où on attendait un écart, ou l'inverse : à moitié.
                else -> { points -= poids / 2; contre += c }
            }
        }
        if (tendances.hpMontante && (cause == CauseType.CONDENSEUR || cause == CauseType.INCONDENSABLES || cause == CauseType.EXCES_CHARGE)) {
            points += 1.0
            possibles += 1.0
        }
        if (pour.none { it.position != Position.DANS_LA_CIBLE }) return null
        if (possibles == 0.0 || points <= 0.0) return null

        val score = points / possibles
        // Toute la signature jugée compte plus qu'un score parfait sur un seul indicateur.
        val couverture = (pour.size + contre.size).toDouble() / cause.signature.size
        val confiance = when {
            score >= 0.75 && couverture >= 0.75 && pour.size >= 2 -> Confiance.FORTE
            score >= 0.5 && pour.size >= 2 -> Confiance.MOYENNE
            else -> Confiance.FAIBLE
        }
        return Piste(cause, (score * 100).roundToInt() / 100.0, confiance, pour, contre)
    }

    private fun ecart(a: Double?, b: Double?): Double? =
        if (a == null || b == null) null else ((a - b) * 10).roundToInt() / 10.0
}

/** Un instant d'une session de diagnostic. */
data class PointSession(
    val secondes: Double,
    val bpBar: Double? = null,
    val hpBar: Double? = null,
    val surchauffeK: Double? = null,
    val sousRefroidissementK: Double? = null,
    val evaporationC: Double? = null,
    val condensationC: Double? = null,
    val aspirationC: Double? = null,
    val liquideC: Double? = null,
)

/** Où en est la machine : on ne diagnostique pas un régime qui bouge encore. */
enum class EtatStabilite(val libelle: String) {
    RECUL_INSUFFISANT("Pas encore assez de recul"),
    EN_MOUVEMENT("La machine bouge encore"),
    STABLE("Installation stabilisée"),
}

data class Stabilite(
    val etat: EtatStabilite,
    /** Ce qui bouge encore, pour le dire : « BP », « surchauffe ». */
    val bougent: List<String> = emptyList(),
    val tendances: Tendances = Tendances(),
)

/**
 * La stabilisation, jugée sur les trois dernières minutes.
 *
 * Un relevé pris pendant la mise en régime trompe : la surchauffe est haute tant
 * que la chambre n'est pas descendue, la HP monte tant que le condenseur chauffe.
 * C'est la première chose que demande un formateur, et la plus souvent sautée.
 *
 * Les seuils sont ceux d'un manomètre de chantier : 0,15 bar en BP, 0,4 bar en
 * HP (ou 3 % s'ils sont plus larges), 2 K de surchauffe. Une surchauffe qui
 * dépasse 3 K d'amplitude **en traversant sa moyenne** à plusieurs reprises est
 * un pompage, et non une dérive : la distinction compte, puisque l'un se règle au
 * détendeur et l'autre s'attend.
 */
object AnalyseStabilite {

    const val FENETRE_S = 180.0
    private const val RECUL_MIN_S = 150.0
    private const val POINTS_MIN = 6

    fun evaluer(points: List<PointSession>, fenetreS: Double = FENETRE_S): Stabilite {
        if (points.isEmpty()) return Stabilite(EtatStabilite.RECUL_INSUFFISANT)
        val fin = points.last().secondes
        val fenetre = points.filter { it.secondes >= fin - fenetreS }
        if (fenetre.size < POINTS_MIN || fin - fenetre.first().secondes < RECUL_MIN_S) {
            return Stabilite(EtatStabilite.RECUL_INSUFFISANT)
        }

        val sh = fenetre.mapNotNull { it.surchauffeK }
        val pompage = sh.size >= POINTS_MIN && amplitude(sh) >= 3.0 && traversees(sh) >= 3
        val hp = fenetre.mapNotNull { p -> p.hpBar?.let { p.secondes to it } }
        val hpMontante = hp.size >= POINTS_MIN && pente(hp) * fenetreS > maxOf(0.4, moyenne(hp.map { it.second }) * 0.03)

        val bougent = buildList {
            if (bouge(fenetre.mapNotNull { it.bpBar }, 0.15)) add("BP")
            if (bouge(hp.map { it.second }, 0.4)) add("HP")
            if (sh.isNotEmpty() && amplitude(sh) > 2.0) add("surchauffe")
        }
        val tendances = Tendances(pompage = pompage, hpMontante = hpMontante)
        return Stabilite(if (bougent.isEmpty()) EtatStabilite.STABLE else EtatStabilite.EN_MOUVEMENT, bougent, tendances)
    }

    private fun bouge(v: List<Double>, seuil: Double): Boolean =
        v.isNotEmpty() && amplitude(v) > maxOf(seuil, abs(moyenne(v)) * 0.03)

    private fun amplitude(v: List<Double>) = v.max() - v.min()
    private fun moyenne(v: List<Double>) = v.sum() / v.size

    /** Combien de fois la série traverse sa moyenne. */
    private fun traversees(v: List<Double>): Int {
        val m = moyenne(v)
        val signes = v.map { it - m }.filter { abs(it) > 0.3 }.map { it > 0 }
        return signes.zipWithNext().count { (a, b) -> a != b }
    }

    /** La pente des moindres carrés, en unité par seconde. */
    private fun pente(p: List<Pair<Double, Double>>): Double {
        val mx = p.sumOf { it.first } / p.size
        val my = p.sumOf { it.second } / p.size
        val num = p.sumOf { (x, y) -> (x - mx) * (y - my) }
        val den = p.sumOf { (x, _) -> (x - mx) * (x - mx) }
        return if (den == 0.0) 0.0 else num / den
    }
}
