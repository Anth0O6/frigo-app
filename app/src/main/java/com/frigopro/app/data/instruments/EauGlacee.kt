package com.frigopro.app.data.instruments

import com.frigopro.app.data.Caloporteur
import com.frigopro.app.data.PuissanceEchangee
import kotlin.math.roundToInt

/**
 * De quel côté de la boucle d'eau on se trouve.
 *
 * Une clim à eau glacée est faite de deux machines qui ne se dépannent pas de la
 * même façon : l'**unité intérieure** — ventilo-convecteur, cassette, gainable —
 * n'a ni fluide ni compresseur, seulement une batterie, un ventilateur et une
 * vanne ; le **groupe** a tout le reste, plus une pompe et un échangeur qui gèle.
 */
enum class CoteEau(val libelle: String) {
    UNITE("Unité intérieure"),
    GROUPE("Groupe"),
}

/** Ce qu'on constate en arrivant. Il trie les causes : une fuite d'eau ne se cherche pas à la sonde. */
enum class SymptomeEau(val libelle: String, val cote: CoteEau) {
    PUISSANCE("Pas assez de froid ou de chaud", CoteEau.UNITE),
    NE_S_ARRETE_PAS("Ne s'arrête pas", CoteEau.UNITE),
    EAU_COULE("De l'eau coule", CoteEau.UNITE),
    EAU_TIEDE("Eau pas assez froide", CoteEau.GROUPE),
    DEFAUT_DEBIT("Défaut débit d'eau", CoteEau.GROUPE),
    DEFAUT_ANTIGEL("Défaut antigel ou BP", CoteEau.GROUPE),
    DEFAUT_HP("Défaut HP", CoteEau.GROUPE),
    COURTS_CYCLES("Courts cycles", CoteEau.GROUPE);

    companion object {
        fun de(cote: CoteEau): List<SymptomeEau> = entries.filter { it.cote == cote }
    }
}

/**
 * Les grandeurs jugées, avec leur plage.
 *
 * Ce sont des **ordres de grandeur** d'un régime 7/12 °C, pas des valeurs
 * constructeur. Les 5 K d'écart d'eau sont le réglage d'usine courant d'un groupe
 * (Aermec ANL, par exemple) et s'entendent **à pleine charge** : à charge partielle
 * l'écart baisse sans que rien ne soit en panne, et l'écran le dit.
 */
enum class IndicateurEau(
    val libelle: String,
    val court: String,
    val unite: String,
    val feminin: Boolean = false,
    /** Ce qu'il faut relever pour l'obtenir. */
    val aide: String,
) {
    EAU_ALLER("Eau à l'aller", "Aller", "°C", true, "la température de l'eau à l'aller"),
    ECART_EAU("Écart d'eau", "ΔT eau", "K", aide = "les températures d'eau aller et retour"),
    ECART_AIR("Écart d'air", "ΔT air", "K", aide = "la reprise et le soufflage"),
    APPROCHE_EVAPORATEUR("Pincement évaporateur", "Pinc. évap.", "K", aide = "la BP et l'eau à l'aller"),
    SURCHAUFFE("Surchauffe", "SH", "K", true, "la BP et la température d'aspiration"),
    SOUS_REFROIDISSEMENT("Sous-refroidissement", "SC", "K", aide = "la HP et la température liquide"),
    APPROCHE_CONDENSEUR("Approche condenseur", "Appr. cond.", "K", true, "la HP et l'air extérieur"),
    PRESSION_EAU("Pression d'eau", "P eau", "bar", true, "la pression du circuit d'eau"),
    DEBIT("Débit d'eau", "Débit", "%", aide = "le débit et la puissance de la plaque"),
    ;

    fun plage(chauffage: Boolean, detendeur: Detendeur): Plage = when (this) {
        EAU_ALLER -> if (chauffage) Plage(38.0, 55.0) else Plage(5.0, 10.0)
        ECART_EAU -> Plage(3.0, 7.0)
        ECART_AIR -> if (chauffage) Plage(10.0, 25.0) else Plage(7.0, 14.0)
        APPROCHE_EVAPORATEUR -> Plage(2.0, 7.0)
        SURCHAUFFE -> detendeur.surchauffe
        SOUS_REFROIDISSEMENT -> detendeur.sousRefroidissement
        APPROCHE_CONDENSEUR -> Application.CLIM.approcheCondenseur
        PRESSION_EAU -> Plage(1.0, 2.5)
        DEBIT -> Plage(80.0, 130.0)
    }
}

/** Ce qu'on contrôle à l'œil, à la main ou au multimètre, et qu'aucune sonde ne dira. */
enum class ObservationEau(val question: String, val cote: CoteEau) {
    DEMANDE("Le thermostat est en demande ?", CoteEau.UNITE),
    VENTILATEUR("Le ventilateur tourne normalement ?", CoteEau.UNITE),
    FILTRE_AIR("Filtre à air et batterie propres ?", CoteEau.UNITE),
    AUTRES_UNITES("Les autres unités marchent bien ?", CoteEau.UNITE),
    VANNE_ALIMENTEE("La vanne reçoit sa tension de commande ?", CoteEau.UNITE),
    MOTEUR_BOUGE("L'index de la vanne bouge (attendre 5 min) ?", CoteEau.UNITE),
    EAU_PASSE("L'eau passe dans la batterie, après la vanne ?", CoteEau.UNITE),
    AIR_BATTERIE("De l'air sort au purgeur ?", CoteEau.UNITE),
    BAC_PLEIN("Le bac à condensats est plein ?", CoteEau.UNITE),
    COULE_A_L_ARRET("Ça coule encore, unité arrêtée et bac vidé ?", CoteEau.UNITE),
    POMPE("La pompe tourne, dans le bon sens ?", CoteEau.GROUPE),
    FILTRE_EAU("Le filtre à eau (tamis) est propre ?", CoteEau.GROUPE),
    AIR_CIRCUIT("De l'air sort aux purgeurs ?", CoteEau.GROUPE),
    COMPRESSEURS("Tous les compresseurs démarrent ?", CoteEau.GROUPE),
    VENTILATEURS_GROUPE("Condenseur propre, ventilateurs en marche ?", CoteEau.GROUPE),
    PEU_D_UNITES("Très peu d'unités en demande ?", CoteEau.GROUPE),
    ;

    companion object {
        /** Celles qui servent au symptôme : poser les seize à chaque fois ferait qu'on n'en remplit aucune. */
        fun pour(symptome: SymptomeEau): List<ObservationEau> {
            val utiles = CauseEau.pour(symptome).flatMap { it.observations.keys }.toSet()
            return entries.filter { it in utiles }
        }
    }
}

private val BAS = Position.BAS
private val HAUT = Position.HAUT
private val CIBLE = Position.DANS_LA_CIBLE

/**
 * Le catalogue des causes.
 *
 * [cles] sont les indices qui **désignent** la cause : il en faut au moins un pour
 * la proposer. Le reste de [mesures] et d'[observations] la renforce ou l'affaiblit
 * sans jamais suffire — « l'eau arrive bien à 7 °C » soutient une vanne en défaut
 * et ne la désigne pas.
 *
 * Les positions sont écrites pour le froid. En chauffage, une eau « pas à
 * température » est trop froide et non trop chaude : [MoteurEauGlacee] retourne
 * le seul indicateur concerné, l'eau à l'aller.
 */
enum class CauseEau(
    val intitule: String,
    val controle: String,
    val symptomes: Set<SymptomeEau>,
    val mesures: Map<IndicateurEau, Position> = emptyMap(),
    val observations: Map<ObservationEau, Boolean> = emptyMap(),
    val cles: Set<Enum<*>>,
) {
    // — L'unité intérieure ————————————————————————————————————————————————

    PAS_DE_DEMANDE(
        "L'unité n'est pas en demande",
        "Consigne, mode été / hiver, contact de fenêtre, programmation, sonde d'ambiance. En 2 tubes, la sonde de change-over peut croire le réseau en chaud : vérifier où elle est posée et ce qu'elle lit.",
        setOf(SymptomeEau.PUISSANCE),
        observations = mapOf(ObservationEau.DEMANDE to false),
        cles = setOf(ObservationEau.DEMANDE),
    ),
    PRODUCTION(
        "L'eau n'arrive pas à température",
        "Relever la température au départ du groupe : si elle est bonne là-bas, chercher sur la distribution (pompe de réseau, by-pass, vanne 3 voies ouverte ailleurs). Sinon passer au côté Groupe.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.EAU_ALLER to HAUT, IndicateurEau.ECART_AIR to BAS),
        observations = mapOf(ObservationEau.AUTRES_UNITES to false),
        cles = setOf(IndicateurEau.EAU_ALLER, ObservationEau.AUTRES_UNITES),
    ),
    VENTILATION(
        "Ventilateur arrêté ou trop lent",
        "Tension au moteur sur chaque vitesse, condensateur, turbine encrassée. Attention : certaines unités attendent l'eau avant de ventiler. Sur des Aermec Omnia, la sonde d'eau bloque le ventilateur au-dessus de 17 °C en froid et sous 39 °C en chaud (réglable) ; le défaut est alors côté eau.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.ECART_AIR to HAUT, IndicateurEau.ECART_EAU to BAS),
        observations = mapOf(ObservationEau.VENTILATEUR to false),
        cles = setOf(ObservationEau.VENTILATEUR, IndicateurEau.ECART_AIR),
    ),
    ENCRASSEMENT_AIR(
        "Filtre à air ou batterie encrassés",
        "Déposer le filtre et mesurer de nouveau : si le soufflage reprend du débit, c'est lui. Regarder ensuite la batterie à la lampe, face reprise.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.ECART_AIR to HAUT, IndicateurEau.ECART_EAU to BAS),
        observations = mapOf(ObservationEau.FILTRE_AIR to false),
        cles = setOf(ObservationEau.FILTRE_AIR, IndicateurEau.ECART_AIR),
    ),
    VANNE_SANS_ORDRE(
        "La vanne ne reçoit pas son ordre",
        "Thermostat en demande, mesurer aux bornes du moteur de vanne puis en sortie de carte : tension en sortie et pas au moteur, c'est le câblage ; rien en sortie, c'est la carte, son fusible ou le thermostat.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.EAU_ALLER to CIBLE, IndicateurEau.ECART_AIR to BAS),
        observations = mapOf(
            ObservationEau.VANNE_ALIMENTEE to false,
            ObservationEau.DEMANDE to true,
            ObservationEau.EAU_PASSE to false,
            ObservationEau.MOTEUR_BOUGE to false,
        ),
        cles = setOf(ObservationEau.VANNE_ALIMENTEE),
    ),
    MOTEUR_VANNE(
        "Moteur de vanne hors service",
        "Tension présente et index immobile après 5 min : couper l'alimentation, déposer la tête et contrôler sa continuité. Vérifier que la tension mesurée est celle de l'étiquette (24 ou 230 V) avant de commander.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.EAU_ALLER to CIBLE, IndicateurEau.ECART_AIR to BAS),
        observations = mapOf(
            ObservationEau.MOTEUR_BOUGE to false,
            ObservationEau.VANNE_ALIMENTEE to true,
            ObservationEau.EAU_PASSE to false,
        ),
        cles = setOf(ObservationEau.MOTEUR_BOUGE),
    ),
    CORPS_VANNE(
        "Corps de vanne grippé ou fermé",
        "Tête déposée, appuyer sur la tige : elle doit s'enfoncer et revenir seule. Bloquée, tenter de la dégripper sans la forcer, puis remplacer le mécanisme. Contrôler aussi les vannes d'isolement de l'unité.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.EAU_ALLER to CIBLE, IndicateurEau.ECART_AIR to BAS),
        observations = mapOf(
            ObservationEau.EAU_PASSE to false,
            ObservationEau.MOTEUR_BOUGE to true,
            ObservationEau.VANNE_ALIMENTEE to true,
        ),
        cles = setOf(ObservationEau.EAU_PASSE),
    ),
    DEBIT_UNITE(
        "Débit d'eau trop faible dans la batterie",
        "Tamis de l'unité, vannes d'isolement grandes ouvertes, vanne d'équilibrage. Si toutes les unités en bout de réseau sont touchées, c'est l'équilibrage ou la pompe, pas cette unité.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.ECART_EAU to HAUT, IndicateurEau.ECART_AIR to BAS, IndicateurEau.EAU_ALLER to CIBLE),
        observations = mapOf(ObservationEau.EAU_PASSE to true),
        cles = setOf(IndicateurEau.ECART_EAU),
    ),
    AIR_UNITE(
        "Air dans la batterie",
        "Purger, ventilateur arrêté, jusqu'à un filet d'eau continu, puis recontrôler la pression du circuit. De l'air qui revient : purgeur automatique, vase d'expansion ou appoint à regarder.",
        setOf(SymptomeEau.PUISSANCE),
        mesures = mapOf(IndicateurEau.ECART_AIR to BAS, IndicateurEau.EAU_ALLER to CIBLE),
        observations = mapOf(ObservationEau.AIR_BATTERIE to true),
        cles = setOf(ObservationEau.AIR_BATTERIE),
    ),
    COMMANDE_COLLEE(
        "La vanne reste commandée",
        "Relais de carte collé, ou thermostat toujours en demande : débrancher le fil de commande de la vanne. L'index doit revenir en quelques minutes.",
        setOf(SymptomeEau.NE_S_ARRETE_PAS),
        observations = mapOf(ObservationEau.VANNE_ALIMENTEE to true, ObservationEau.DEMANDE to false),
        cles = setOf(ObservationEau.VANNE_ALIMENTEE),
    ),
    CONSIGNE_JAMAIS_ATTEINTE(
        "L'unité est toujours en demande",
        "Comparer la sonde d'ambiance à un thermomètre posé à côté. Sonde dans un courant d'air ou derrière un meuble, consigne trop basse, ou charge de la pièce supérieure à l'unité.",
        setOf(SymptomeEau.NE_S_ARRETE_PAS),
        observations = mapOf(ObservationEau.DEMANDE to true),
        cles = setOf(ObservationEau.DEMANDE),
    ),
    VANNE_PASSANTE(
        "La vanne laisse passer sans être commandée",
        "Tige bloquée enfoncée, saleté sur le siège, ou tête normalement ouverte montée à la place d'une normalement fermée. Sur une 3 voies, vérifier le sens de montage : la flèche et le by-pass.",
        setOf(SymptomeEau.NE_S_ARRETE_PAS),
        observations = mapOf(ObservationEau.EAU_PASSE to true, ObservationEau.VANNE_ALIMENTEE to false),
        cles = setOf(ObservationEau.EAU_PASSE),
    ),
    CONDENSATS(
        "Évacuation des condensats bouchée ou pompe en panne",
        "Verser de l'eau dans le bac : elle doit partir. Pente, siphon, flotteur et pompe de relevage. L'alarme de la pompe doit fermer la vanne, sinon l'eau continue de condenser.",
        setOf(SymptomeEau.EAU_COULE),
        observations = mapOf(ObservationEau.BAC_PLEIN to true),
        cles = setOf(ObservationEau.BAC_PLEIN),
    ),
    CALORIFUGE(
        "Condensation sur la vanne ou les tuyaux",
        "Chercher où le calorifuge manque ou bâille : corps de vanne, raccords, purgeur. Vérifier que la vanne est bien au-dessus du bac auxiliaire.",
        setOf(SymptomeEau.EAU_COULE),
        mesures = mapOf(IndicateurEau.EAU_ALLER to BAS),
        observations = mapOf(ObservationEau.BAC_PLEIN to false, ObservationEau.COULE_A_L_ARRET to false),
        cles = setOf(ObservationEau.BAC_PLEIN, IndicateurEau.EAU_ALLER),
    ),
    FUITE_HYDRAULIQUE(
        "Fuite sur le circuit d'eau",
        "Raccords, purgeur, presse-étoupe de la vanne, puis batterie (un gel l'hiver dernier ?). Isoler l'unité et suivre la pression du circuit : si elle ne baisse plus, la fuite est là.",
        setOf(SymptomeEau.EAU_COULE),
        mesures = mapOf(IndicateurEau.PRESSION_EAU to BAS),
        observations = mapOf(ObservationEau.COULE_A_L_ARRET to true),
        cles = setOf(ObservationEau.COULE_A_L_ARRET),
    ),

    // — Le groupe ————————————————————————————————————————————————————————

    POMPE_ARRETEE(
        "Pompe arrêtée, grippée ou à l'envers",
        "Disjoncteur, contacteur, intensité absorbée, sens de rotation après une intervention électrique. Purger le corps de pompe : désamorcée, elle tourne sans débiter.",
        setOf(SymptomeEau.DEFAUT_DEBIT, SymptomeEau.EAU_TIEDE, SymptomeEau.DEFAUT_ANTIGEL),
        observations = mapOf(ObservationEau.POMPE to false),
        cles = setOf(ObservationEau.POMPE),
    ),
    DEBIT_GROUPE(
        "Débit d'eau insuffisant à l'évaporateur",
        "Nettoyer le filtre à tamis, ouvrir toutes les vannes d'isolement, puis comparer la perte de charge de l'échangeur à la courbe constructeur. Vérifier qu'assez d'unités sont ouvertes ou que le by-pass joue.",
        setOf(SymptomeEau.DEFAUT_DEBIT, SymptomeEau.DEFAUT_ANTIGEL, SymptomeEau.EAU_TIEDE),
        mesures = mapOf(IndicateurEau.ECART_EAU to HAUT, IndicateurEau.DEBIT to BAS),
        observations = mapOf(ObservationEau.FILTRE_EAU to false, ObservationEau.POMPE to true),
        cles = setOf(IndicateurEau.ECART_EAU, IndicateurEau.DEBIT, ObservationEau.FILTRE_EAU),
    ),
    MANQUE_EAU(
        "Manque d'eau ou air dans le circuit",
        "Pression à froid au manomètre, prégonflage du vase d'expansion (côté eau à zéro), purgeurs en point haut, remplissage automatique. Chercher la fuite avant de refaire l'appoint, et recontrôler le glycol après.",
        setOf(SymptomeEau.DEFAUT_DEBIT, SymptomeEau.EAU_TIEDE, SymptomeEau.DEFAUT_ANTIGEL),
        mesures = mapOf(IndicateurEau.PRESSION_EAU to BAS),
        observations = mapOf(ObservationEau.AIR_CIRCUIT to true),
        cles = setOf(IndicateurEau.PRESSION_EAU, ObservationEau.AIR_CIRCUIT),
    ),
    CONTROLEUR_DEBIT(
        "Contrôleur de débit ou pressostat différentiel en cause",
        "Le débit semble bon : contrôler la palette, les prises de pression bouchées, le câblage et le réglage. Ne jamais le shunter pour redémarrer : sans débit, l'échangeur gèle et éclate.",
        setOf(SymptomeEau.DEFAUT_DEBIT),
        mesures = mapOf(IndicateurEau.ECART_EAU to CIBLE, IndicateurEau.DEBIT to CIBLE, IndicateurEau.PRESSION_EAU to CIBLE),
        observations = mapOf(ObservationEau.POMPE to true, ObservationEau.FILTRE_EAU to true, ObservationEau.AIR_CIRCUIT to false),
        cles = setOf(IndicateurEau.ECART_EAU, IndicateurEau.DEBIT),
    ),
    ECHANGEUR_ENCRASSE(
        "Évaporateur encrassé ou emboué côté eau",
        "Perte de charge de l'échangeur au-dessus de la courbe constructeur ? Eau noire au filtre ? Désembouage ou détartrage, après avoir écarté un manque de fluide.",
        setOf(SymptomeEau.EAU_TIEDE, SymptomeEau.DEFAUT_ANTIGEL),
        mesures = mapOf(
            IndicateurEau.APPROCHE_EVAPORATEUR to HAUT,
            // Un débit trop faible pince aussi l'évaporateur : il faut l'avoir écarté.
            IndicateurEau.ECART_EAU to CIBLE,
            IndicateurEau.DEBIT to CIBLE,
            IndicateurEau.SURCHAUFFE to CIBLE,
            IndicateurEau.SOUS_REFROIDISSEMENT to CIBLE,
        ),
        cles = setOf(IndicateurEau.APPROCHE_EVAPORATEUR),
    ),
    MANQUE_FLUIDE(
        "Manque de fluide frigorigène",
        "Rechercher la fuite au détecteur avant tout complément, et consigner. Le débit d'eau doit être bon avant de juger la charge.",
        setOf(SymptomeEau.EAU_TIEDE, SymptomeEau.DEFAUT_ANTIGEL),
        mesures = mapOf(
            IndicateurEau.SOUS_REFROIDISSEMENT to BAS,
            IndicateurEau.SURCHAUFFE to HAUT,
            IndicateurEau.APPROCHE_EVAPORATEUR to HAUT,
        ),
        cles = setOf(IndicateurEau.SOUS_REFROIDISSEMENT, IndicateurEau.SURCHAUFFE),
    ),
    ALIMENTATION_EVAPORATEUR(
        "Détendeur trop fermé ou filtre déshydrateur colmaté",
        "Écart de température aux bornes du filtre déshydrateur : au-delà de 2 K, il est colmaté. Détendeur électronique : pourcentage d'ouverture, sonde d'aspiration et capteur BP avant de l'accuser.",
        setOf(SymptomeEau.EAU_TIEDE, SymptomeEau.DEFAUT_ANTIGEL),
        mesures = mapOf(
            IndicateurEau.SURCHAUFFE to HAUT,
            IndicateurEau.SOUS_REFROIDISSEMENT to HAUT,
            IndicateurEau.APPROCHE_EVAPORATEUR to HAUT,
        ),
        cles = setOf(IndicateurEau.SURCHAUFFE),
    ),
    EAU_TROP_FROIDE(
        "Eau réglée trop froide pour ce qu'il y a dans le circuit",
        "Consigne et différentiel, étalonnage de la sonde de départ, puis glycol au réfractomètre. Eau seule : on ne descend pas sous 5 °C au départ. Des groupes se coupent en antigel vers 3 °C (Aermec ANL).",
        setOf(SymptomeEau.DEFAUT_ANTIGEL),
        mesures = mapOf(IndicateurEau.EAU_ALLER to BAS),
        cles = setOf(IndicateurEau.EAU_ALLER),
    ),
    COMPRESSEUR_ABSENT(
        "Un compresseur ou un étage ne démarre pas",
        "Historique des défauts, temporisation anti-court-cycle, contacteur, protection thermique, enroulements. Un écart d'eau deux fois trop petit à pleine demande, c'est souvent un circuit sur deux.",
        setOf(SymptomeEau.EAU_TIEDE),
        mesures = mapOf(IndicateurEau.ECART_EAU to BAS, IndicateurEau.EAU_ALLER to HAUT),
        observations = mapOf(ObservationEau.COMPRESSEURS to false),
        cles = setOf(ObservationEau.COMPRESSEURS, IndicateurEau.ECART_EAU),
    ),
    RECYCLAGE(
        "Débit trop fort, ou eau qui tourne en rond",
        "Vannes 3 voies restées en by-pass, by-pass de réseau ouvert, pompe trop rapide : l'eau revient sans avoir servi. Comparer le retour au groupe et le retour des unités.",
        setOf(SymptomeEau.EAU_TIEDE),
        mesures = mapOf(IndicateurEau.ECART_EAU to BAS, IndicateurEau.DEBIT to HAUT),
        observations = mapOf(ObservationEau.COMPRESSEURS to true),
        cles = setOf(IndicateurEau.ECART_EAU, IndicateurEau.DEBIT),
    ),
    CONDENSEUR_GROUPE(
        "Condenseur encrassé ou mal ventilé",
        "Nettoyer les ailettes, contrôler le sens et la vitesse des ventilateurs, chercher un recyclage d'air chaud. Groupe à condensation par eau : débit et entartrage du condenseur.",
        setOf(SymptomeEau.DEFAUT_HP, SymptomeEau.EAU_TIEDE),
        mesures = mapOf(IndicateurEau.APPROCHE_CONDENSEUR to HAUT, IndicateurEau.SOUS_REFROIDISSEMENT to CIBLE),
        observations = mapOf(ObservationEau.VENTILATEURS_GROUPE to false),
        cles = setOf(IndicateurEau.APPROCHE_CONDENSEUR, ObservationEau.VENTILATEURS_GROUPE),
    ),
    EXCES_CHARGE_GROUPE(
        "Excès de fluide ou incondensables",
        "Condenseur propre et ventilé d'abord. À l'arrêt et à l'équilibre, une pression au-dessus de la saturation à la température ambiante signe des incondensables ; sinon récupérer par petites quantités, et consigner.",
        setOf(SymptomeEau.DEFAUT_HP),
        mesures = mapOf(IndicateurEau.SOUS_REFROIDISSEMENT to HAUT, IndicateurEau.APPROCHE_CONDENSEUR to HAUT),
        observations = mapOf(ObservationEau.VENTILATEURS_GROUPE to true),
        cles = setOf(IndicateurEau.SOUS_REFROIDISSEMENT),
    ),
    VOLUME_EAU(
        "Pas assez d'eau en circulation",
        "Avec peu d'unités ouvertes, le volume d'eau est trop petit : l'eau atteint la consigne en quelques instants. Comparer au volume minimal de la notice ; ballon tampon, ou by-pass en bout de réseau.",
        setOf(SymptomeEau.COURTS_CYCLES),
        mesures = mapOf(IndicateurEau.EAU_ALLER to CIBLE),
        observations = mapOf(ObservationEau.PEU_D_UNITES to true),
        cles = setOf(ObservationEau.PEU_D_UNITES),
    ),
    REGULATION(
        "Différentiel trop serré, ou sonde d'eau mal placée",
        "Élargir le différentiel de régulation, vérifier la sonde d'eau (doigt de gant, pâte, étalonnage) et la temporisation anti-court-cycle.",
        setOf(SymptomeEau.COURTS_CYCLES),
        mesures = mapOf(IndicateurEau.ECART_EAU to CIBLE),
        observations = mapOf(ObservationEau.PEU_D_UNITES to false),
        cles = setOf(ObservationEau.PEU_D_UNITES),
    ),
    COUPURE_DEBIT(
        "Coupures par manque de débit",
        "Lire l'historique : si le défaut débit revient, traiter le filtre à eau et la pompe avant la régulation.",
        setOf(SymptomeEau.COURTS_CYCLES),
        mesures = mapOf(IndicateurEau.ECART_EAU to HAUT, IndicateurEau.DEBIT to BAS),
        observations = mapOf(ObservationEau.FILTRE_EAU to false),
        cles = setOf(IndicateurEau.ECART_EAU, IndicateurEau.DEBIT, ObservationEau.FILTRE_EAU),
    ),
    ;

    companion object {
        fun pour(symptome: SymptomeEau): List<CauseEau> = entries.filter { symptome in it.symptomes }
    }
}

/**
 * Comment se contrôle une vanne, selon ce qui l'actionne.
 *
 * « Électrovanne » désigne sur le terrain quatre mécaniques qui ne se testent pas
 * pareil : une tête électrothermique met plusieurs minutes à bouger, et la
 * condamner au bout de trente secondes fait changer une pièce bonne.
 */
enum class TypeVanne(val libelle: String, val etapes: List<String>) {
    ELECTROTHERMIQUE(
        "Thermique",
        listOf(
            "Lire l'étiquette : 24 ou 230 V, et NF (fermée sans courant) ou NO.",
            "Thermostat en demande, mesurer la tension aux fils de la tête.",
            "Attendre : la cire met environ 3 min à pousser, parfois 5. L'index doit sortir et la tête tiédir.",
            "Rien ne bouge avec la bonne tension : couper le courant, contrôler la continuité. Circuit ouvert, la tête est morte.",
            "Tête déposée, appuyer sur la tige du corps : elle doit revenir seule.",
        ),
    ),
    TROIS_POINTS(
        "3 points",
        listOf(
            "Trois fils : un commun, un ouvre, un ferme. Jamais les deux ordres à la fois.",
            "En demande, tension entre commun et ouverture ; elle doit cesser une fois la course finie.",
            "Débrayer à la main : si la vanne tourne librement, le corps est bon et le moteur en cause.",
            "La vanne va à l'envers : fils ouverture et fermeture croisés.",
        ),
    ),
    PROPORTIONNEL(
        "0-10 V",
        listOf(
            "Deux choses à mesurer : l'alimentation (24 V en général), et le signal entre 0 et 10 V continu.",
            "Forcer la sortie du régulateur à 0, 5 puis 10 V : la vanne doit suivre.",
            "Signal bon et vanne immobile : moteur. Signal bloqué : régulateur, ou masse commune absente.",
            "Vanne inversée : sélecteur de sens sur le moteur.",
        ),
    ),
    BOBINE(
        "Bobine",
        listOf(
            "Alimentée, elle claque aussitôt. L'outil « Champ magnétique » de l'Atelier la détecte sans la démonter.",
            "Tension présente et pas de champ : couper le courant, contrôler la continuité de la bobine.",
            "Champ présent et pas d'eau : noyau collé ou membrane encrassée. Vérifier aussi le sens de la flèche.",
            "Ne jamais laisser une bobine sous tension hors de son noyau : elle grille.",
        ),
    ),
}

/** Ce que l'écran sait de la boucle, au moment de juger. */
data class ReleveEau(
    val symptome: SymptomeEau = SymptomeEau.PUISSANCE,
    /** Ne vaut que pour l'unité : le groupe n'est jugé qu'en production de froid. */
    val chauffage: Boolean = false,
    val caloporteur: Caloporteur = Caloporteur.EAU,
    val detendeur: Detendeur = Detendeur.THERMOSTATIQUE,
    /** L'eau qui part du groupe vers les unités. */
    val allerC: Double? = null,
    /** L'eau qui revient au groupe. */
    val retourC: Double? = null,
    val repriseC: Double? = null,
    val soufflageC: Double? = null,
    val exterieurC: Double? = null,
    val pressionEauBar: Double? = null,
    val debitM3h: Double? = null,
    val puissancePlaqueKw: Double? = null,
    val bilan: BilanFrigo = BilanFrigo(),
    val observations: Map<ObservationEau, Boolean> = emptyMap(),
) {
    val cote: CoteEau get() = symptome.cote
    val enChauffage: Boolean get() = chauffage && cote == CoteEau.UNITE
}

data class ConstatEau(val indicateur: IndicateurEau, val valeur: Double, val plage: Plage) {
    val position: Position get() = plage.position(valeur)
}

data class PisteEau(
    val cause: CauseEau,
    val score: Double,
    val confiance: Confiance,
    val pour: List<ConstatEau>,
    val contre: List<ConstatEau>,
    val vues: List<ObservationEau>,
)

data class AnalyseEau(
    val constats: List<ConstatEau> = emptyList(),
    val pistes: List<PisteEau> = emptyList(),
    /** Les prochains contrôles, du plus utile au moins utile. */
    val aObserver: List<ObservationEau> = emptyList(),
    val aMesurer: List<IndicateurEau> = emptyList(),
    /** Ce qui ne peut pas attendre la fin du diagnostic. */
    val alertes: List<String> = emptyList(),
    /** La puissance que l'eau transporte réellement, si le débit est connu. */
    val puissanceKw: Double? = null,
    /** Le débit attendu pour la puissance de la plaque, à 5 K. */
    val debitAttenduM3h: Double? = null,
)

/**
 * L'aide au dépannage d'une clim à eau glacée.
 *
 * Même parti que [MoteurDiagnostic] — des pistes, jamais un verdict, et le
 * contrôle qui tranche —, avec deux différences qui tiennent au métier.
 *
 * Une clim à eau se dépanne autant **au multimètre et à la main** qu'à la sonde :
 * les observations comptent donc comme les mesures. Et une observation tranche là
 * où une mesure penche : une vanne sous tension **écarte** « la vanne ne reçoit
 * pas son ordre », au lieu d'en baisser seulement le score.
 */
object MoteurEauGlacee {

    const val PISTES_MAX = 4
    private const val CONTROLES_MAX = 3

    /** L'écart d'eau de dimensionnement, qui donne le débit attendu. */
    const val ECART_NOMINAL_K = 5.0

    /** En dessous, une boucle sans glycol approche du gel dans l'échangeur. */
    private const val ALLER_MINI_EAU_C = 4.0

    /** La tolérance de deux sondes de contact, avant de les croire inversées. */
    private const val TOLERANCE_SONDES_K = 1.0

    fun indicateurs(r: ReleveEau): Map<IndicateurEau, Double> = buildMap {
        r.allerC?.let { put(IndicateurEau.EAU_ALLER, it) }
        ecartEau(r)?.takeIf { it >= 0 }?.let { put(IndicateurEau.ECART_EAU, it) }
        r.pressionEauBar?.let { put(IndicateurEau.PRESSION_EAU, it) }
        if (r.cote == CoteEau.UNITE) {
            val air = if (r.enChauffage) ecart(r.soufflageC, r.repriseC) else ecart(r.repriseC, r.soufflageC)
            air?.let { put(IndicateurEau.ECART_AIR, it) }
        } else {
            ecart(r.allerC, r.bilan.evaporationC)?.let { put(IndicateurEau.APPROCHE_EVAPORATEUR, it) }
            r.bilan.surchauffeK?.let { put(IndicateurEau.SURCHAUFFE, it) }
            r.bilan.sousRefroidissementK?.let { put(IndicateurEau.SOUS_REFROIDISSEMENT, it) }
            ecart(r.bilan.condensationC, r.exterieurC)?.let { put(IndicateurEau.APPROCHE_CONDENSEUR, it) }
            val attendu = debitAttendu(r)
            if (r.debitM3h != null && attendu != null && attendu > 0) {
                put(IndicateurEau.DEBIT, (r.debitM3h / attendu * 100).roundToInt().toDouble())
            }
        }
    }

    fun analyser(r: ReleveEau): AnalyseEau {
        val utiles = CauseEau.pour(r.symptome)
        val constats = indicateurs(r).map { (i, v) -> ConstatEau(i, v, i.plage(r.enChauffage, r.detendeur)) }
            .sortedBy { it.indicateur.ordinal }
        val parIndicateur = constats.associateBy { it.indicateur }

        val possibles = utiles.filterNot { c -> c.observations.any { (o, attendu) -> r.observations[o]?.let { it != attendu } == true } }
        val pistes = possibles.mapNotNull { noter(it, parIndicateur, r) }
            .sortedWith(compareByDescending<PisteEau> { it.score }.thenByDescending { it.pour.size + it.vues.size })
            .take(PISTES_MAX)

        // Les contrôles qui restent : ceux des pistes en tête s'il y en a, sinon
        // ceux qui départagent le plus de causes encore possibles.
        val aTrancher = pistes.map { it.cause }.ifEmpty { possibles }
        val aObserver = aTrancher.flatMap { it.observations.keys }.filter { it !in r.observations }.parFrequence()
        val aMesurer = aTrancher.flatMap { it.mesures.keys }.filter { it !in parIndicateur }.parFrequence()

        return AnalyseEau(
            constats = constats,
            pistes = pistes,
            aObserver = aObserver.take(CONTROLES_MAX),
            aMesurer = aMesurer.take(CONTROLES_MAX),
            alertes = alertes(r),
            puissanceKw = ecartEau(r)?.let { PuissanceEchangee.kilowatts(r.debitM3h, it, r.caloporteur) },
            debitAttenduM3h = debitAttendu(r),
        )
    }

    private fun noter(cause: CauseEau, constats: Map<IndicateurEau, ConstatEau>, r: ReleveEau): PisteEau? {
        var points = 0.0
        var juges = 0.0
        var cleTrouvee = false
        val pour = mutableListOf<ConstatEau>()
        val contre = mutableListOf<ConstatEau>()
        cause.mesures.forEach { (indicateur, pourLeFroid) ->
            val c = constats[indicateur] ?: return@forEach
            val attendu = if (r.enChauffage && indicateur == IndicateurEau.EAU_ALLER) pourLeFroid.oppose() else pourLeFroid
            val poids = if (attendu == CIBLE) 1.0 else 2.0
            juges += poids
            when {
                c.position == attendu -> {
                    points += poids
                    pour += c
                    if (indicateur in cause.cles) cleTrouvee = true
                }
                attendu != CIBLE && c.position != CIBLE -> { points -= poids; contre += c }
                else -> { points -= poids / 2; contre += c }
            }
        }
        // Une observation contraire a déjà écarté la cause : il ne reste que celles qui la soutiennent.
        val vues = cause.observations.keys.filter { it in r.observations }
        vues.forEach { o ->
            points += 2.0
            juges += 2.0
            if (o in cause.cles) cleTrouvee = true
        }
        if (!cleTrouvee || points <= 0.0) return null

        val score = points / juges
        val soutiens = pour.size + vues.size
        val couverture = (soutiens + contre.size).toDouble() / (cause.mesures.size + cause.observations.size)
        val confiance = when {
            // Une cause qui tient en un seul constat direct — le bac est plein — n'attend rien d'autre.
            score >= 0.75 && couverture >= 0.6 -> Confiance.FORTE
            score >= 0.5 && soutiens >= 2 -> Confiance.MOYENNE
            else -> Confiance.FAIBLE
        }
        return PisteEau(cause, (score * 100).roundToInt() / 100.0, confiance, pour, contre, vues)
    }

    private fun alertes(r: ReleveEau): List<String> = buildList {
        val sansGlycol = r.caloporteur == Caloporteur.EAU
        val evaporation = r.bilan.evaporationC
        if (r.cote == CoteEau.GROUPE && sansGlycol) {
            if (evaporation != null && evaporation < 0.0) {
                add("Évaporation sous 0 °C avec de l'eau sans glycol : l'échangeur peut geler et éclater. Arrêter les compresseurs, laisser tourner la pompe, et contrôler le débit d'eau avant de relancer.")
            } else if (r.allerC != null && r.allerC < ALLER_MINI_EAU_C) {
                add("Départ d'eau sous 4 °C sans glycol : on approche du gel dans l'échangeur. Remonter la consigne avant de continuer.")
            }
        }
        ecartEau(r)?.takeIf { it < -TOLERANCE_SONDES_K }?.let {
            add(
                if (r.enChauffage) "Le retour est plus chaud que l'aller : sondes inversées, ou réseau encore en eau glacée ?"
                else "Le retour est plus froid que l'aller : sondes inversées, ou réseau resté en chauffage ?",
            )
        }
    }

    /** Positif quand l'eau a travaillé dans le bon sens. */
    private fun ecartEau(r: ReleveEau): Double? =
        if (r.enChauffage) ecart(r.allerC, r.retourC) else ecart(r.retourC, r.allerC)

    private fun debitAttendu(r: ReleveEau): Double? =
        PuissanceEchangee.debitAttenduM3ParHeure(r.puissancePlaqueKw?.takeIf { it > 0 }, ECART_NOMINAL_K, r.caloporteur)

    private fun Position.oppose(): Position = when (this) {
        Position.BAS -> Position.HAUT
        Position.HAUT -> Position.BAS
        Position.DANS_LA_CIBLE -> Position.DANS_LA_CIBLE
    }

    /** Du plus cité au moins cité ; à égalité, l'ordre d'apparition. */
    private fun <T> List<T>.parFrequence(): List<T> =
        groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    private fun ecart(a: Double?, b: Double?): Double? =
        if (a == null || b == null) null else ((a - b) * 10).roundToInt() / 10.0
}
