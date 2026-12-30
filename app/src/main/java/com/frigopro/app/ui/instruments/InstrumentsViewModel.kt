package com.frigopro.app.ui.instruments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.data.Caloporteur
import com.frigopro.app.data.ClientRepository
import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.EnregistrementContinu
import com.frigopro.app.data.ExportMesures
import com.frigopro.app.data.MesureEnregistree
import com.frigopro.app.data.MesuresRepository
import com.frigopro.app.data.Meteo
import com.frigopro.app.data.PointSerie
import com.frigopro.app.data.Position
import com.frigopro.app.data.serieEnTexte
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import com.frigopro.app.data.Fluides
import com.frigopro.app.data.Intervention
import com.frigopro.app.data.InterventionRepository
import com.frigopro.app.data.Releve
import com.frigopro.app.data.StockageDocuments
import com.frigopro.app.data.SuiviRepository
import android.net.Uri
import com.frigopro.app.data.VerificationFluideRepository
import com.frigopro.app.data.instruments.Affectation
import com.frigopro.app.data.instruments.AirsEchangeurs
import com.frigopro.app.data.instruments.Analyse
import com.frigopro.app.data.instruments.AnalyseEau
import com.frigopro.app.data.instruments.AnalyseStabilite
import com.frigopro.app.data.instruments.Application
import com.frigopro.app.data.instruments.Cibles
import com.frigopro.app.data.instruments.Corrections
import com.frigopro.app.data.instruments.CoteEau
import com.frigopro.app.data.instruments.Detendeur
import com.frigopro.app.data.instruments.EtatStabilite
import com.frigopro.app.data.instruments.MoteurDiagnostic
import com.frigopro.app.data.instruments.MoteurEauGlacee
import com.frigopro.app.data.instruments.ObservationEau
import com.frigopro.app.data.instruments.PointSession
import com.frigopro.app.data.instruments.ReleveEau
import com.frigopro.app.data.instruments.Stabilite
import com.frigopro.app.data.instruments.SymptomeEau
import com.frigopro.app.data.instruments.Tendances
import com.frigopro.app.data.instruments.TypeVanne
import com.frigopro.app.data.instruments.BilanFrigo
import com.frigopro.app.data.instruments.CalculFrigo
import com.frigopro.app.data.instruments.Decouverte
import com.frigopro.app.data.instruments.EntreesFrigo
import com.frigopro.app.data.instruments.EssaiPression
import com.frigopro.app.data.instruments.EssaiVide
import com.frigopro.app.data.instruments.EtatInstrument
import com.frigopro.app.data.instruments.EtatLiaison
import com.frigopro.app.data.instruments.GestionnaireInstruments
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.InstrumentConnu
import com.frigopro.app.data.instruments.InstrumentsConnus
import com.frigopro.app.data.instruments.Lecture
import com.frigopro.app.data.instruments.Plage
import com.frigopro.app.data.instruments.PointPression
import com.frigopro.app.data.instruments.PointVide
import com.frigopro.app.data.instruments.Poste
import com.frigopro.app.data.instruments.ResultatPression
import com.frigopro.app.data.instruments.ResultatRemontee
import com.frigopro.app.data.instruments.Role
import com.frigopro.app.data.instruments.Source
import com.frigopro.app.ui.Nombres
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Froid ou chauffage : qui évapore, et donc où se lit la surchauffe. */
enum class ModeMachine(val libelle: String) { FROID("Froid"), CHAUD("Chaud · PAC") }

/** Un instant de la mesure en direct, pour les courbes. */
data class PointDirect(val secondes: Double, val surchauffeK: Double?, val sousRefroidissementK: Double?)

data class EtatMesure(
    val fluide: String = "R32",
    /** Le fluide vient de l'affichage du manifold et non d'un choix. */
    val fluideAnnonce: Boolean = false,
    val mode: ModeMachine = ModeMachine.FROID,
    val sources: Map<Poste, Source> = emptyMap(),
    val choisies: Map<Poste, Source> = emptyMap(),
    val valeurs: Map<Poste, Double> = emptyMap(),
    val bilan: BilanFrigo = BilanFrigo(),
    val courbeCouverte: Boolean = true,
    /**
     * La courbe a été recoupée par le technicien avec la table de son fournisseur.
     * Comme dans la réglette, c'est une information et non un verrou : les
     * courbes sont calculées par CoolProp, et justes.
     */
    val verifie: Boolean = false,
    val plageSurchauffe: Plage = Plage(4.0, 8.0),
    val plageSousRefroidissement: Plage = Plage(3.0, 8.0),
    val historique: List<PointDirect> = emptyList(),
    /**
     * Ce qui est tapé à la main, poste par poste. Une saisie ne sert que là où
     * aucune sonde ne répond : une sonde qui parle fait foi, et une valeur tapée
     * il y a dix minutes ne doit pas la contredire en silence.
     */
    val saisies: Map<Poste, Double> = emptyMap(),
    /** Les postes dont la valeur vient d'une saisie et non d'une sonde. */
    val manuels: Set<Poste> = emptySet(),
)

/**
 * Le mode Diagnostic : la machine, ses cibles, la session enregistrée et ce
 * qu'en dit l'aide au dépannage.
 */
data class EtatDiagnostic(
    val application: Application = Application.CLIM,
    val detendeur: Detendeur = Detendeur.THERMOSTATIQUE,
    val enregistrement: Boolean = false,
    val points: List<PointSession> = emptyList(),
    val stabilite: Stabilite = Stabilite(EtatStabilite.RECUL_INSUFFISANT),
    val analyse: Analyse = Analyse(emptyList(), emptyList(), emptyList()),
) {
    val cibles: Cibles get() = Cibles.pour(detendeur, application)
    val dureeS: Double get() = points.lastOrNull()?.secondes?.minus(points.first().secondes) ?: 0.0
}

/** Ce qui se tape sur la boucle d'eau et n'est pas un poste du circuit frigorifique. */
enum class ValeurEau(val libelle: String, val unite: String, val decimales: Int = 1) {
    ALLER("Eau, aller", "°C"),
    RETOUR("Eau, retour", "°C"),
    PRESSION("Pression du circuit", "bar"),
    DEBIT("Débit d'eau", "m³/h", 2),
    PUISSANCE("Puissance (plaque)", "kW"),
}

/**
 * Le mode eau glacée : de quel côté on est, ce qu'on constate, ce qu'on mesure.
 *
 * Les pressions, l'air et le fluide ne sont pas ici : ils viennent de
 * [EtatMesure], comme pour le Diagnostic. Une BP tapée dans l'un se retrouve donc
 * dans l'autre, et le groupe se juge sur les mêmes courbes.
 */
data class EtatEauGlacee(
    val symptome: SymptomeEau = SymptomeEau.PUISSANCE,
    val chauffage: Boolean = false,
    val caloporteur: Caloporteur = Caloporteur.EAU,
    val typeVanne: TypeVanne = TypeVanne.ELECTROTHERMIQUE,
    val saisies: Map<ValeurEau, Double> = emptyMap(),
    /** Ce que lisent les sondes nommées « Eau aller » et « Eau retour » : elles font foi. */
    val sondes: Map<ValeurEau, Double> = emptyMap(),
    val observations: Map<ObservationEau, Boolean> = emptyMap(),
    val analyse: AnalyseEau = AnalyseEau(),
) {
    val cote: CoteEau get() = symptome.cote
    val valeurs: Map<ValeurEau, Double> get() = saisies + sondes
}

enum class PhaseVide { ATTENTE, TIRAGE, REMONTEE, TERMINE }

data class EtatEssaiPression(
    val enCours: Boolean = false,
    val points: List<PointPression> = emptyList(),
    val seuilBar: Double = 0.10,
    val dureeMin: Int = 60,
    val debutLe: LocalDateTime? = null,
    val resultat: ResultatPression? = null,
) {
    val enCoursResultat: ResultatPression? get() = EssaiPression.analyser(points, seuilBar)
}

data class EtatEssaiVide(
    val phase: PhaseVide = PhaseVide.ATTENTE,
    val tirage: List<PointVide> = emptyList(),
    val remontee: List<PointVide> = emptyList(),
    val objectifMicrons: Double = 500.0,
    val limiteMicrons: Double = 1000.0,
    val dureeRemonteeMin: Int = 10,
    val debutLe: LocalDateTime? = null,
    val resultat: ResultatRemontee? = null,
)

/** Une ligne de la tournée du jour à laquelle joindre un relevé ou un essai. */
data class Destination(val id: String, val libelle: String)

/**
 * Les instruments connectés : registre, mesure en direct, essais.
 *
 * Tout ce que dit l'écran se recalcule à partir de deux flux — les instruments
 * connus et leurs lectures — une fois par seconde. Tant qu'une sonde parle,
 * l'[EnregistrementContinu] l'écrit en base chaque minute, sans qu'on le demande.
 *
 * Ce ViewModel appartient à **l'application** et non à l'écran (voir
 * `FrigoProApplication`) : quitter l'onglet, ou l'application, n'interrompt ni la
 * mesure ni un essai. Seul le geste de déconnecter les arrête, et il les conclut
 * sur ce qu'ils ont vu plutôt que de les laisser tourner dans le vide.
 */
class InstrumentsViewModel(
    private val bluetooth: GestionnaireInstruments,
    private val connus: InstrumentsConnus,
    private val verifications: VerificationFluideRepository,
    private val interventions: InterventionRepository,
    private val suivi: SuiviRepository,
    private val documents: StockageDocuments,
    private val mesures: MesuresRepository,
    private val clients: ClientRepository,
    /** La position du téléphone, lue au seul geste d'enregistrer (voir `Localisation`). */
    private val positionTelephone: suspend () -> Position?,
) : ViewModel() {

    val instruments: StateFlow<List<InstrumentConnu>> = connus.liste
    val decouvertes: StateFlow<List<Decouverte>> = bluetooth.decouvertes
    val recherche: StateFlow<Boolean> = bluetooth.recherche
    val etats: StateFlow<Map<String, EtatInstrument>> = bluetooth.etats

    val bluetoothDisponible: Boolean get() = bluetooth.disponible
    fun bluetoothActif(): Boolean = bluetooth.active

    private val verifies: StateFlow<Set<String>> = verifications.verifies
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // Le jour est relu à chaque ouverture de l'onglet : ce ViewModel vit aussi
    // longtemps que l'application, et proposerait sinon la tournée d'hier.
    val destinations: StateFlow<List<Destination>> = flow { emitAll(interventions.observerJournee(LocalDate.now())) }
        .map { liste -> liste.map { Destination(it.id, libelle(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Les mesures gardées, la plus récente d'abord. */
    val mesuresEnregistrees: StateFlow<List<MesureEnregistree>> = mesures.toutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Une mesure attend sa position ou sa météo : l'écran le dit, le geste ne se double pas. */
    private val _meteoEnCours = MutableStateFlow(false)
    val meteoEnCours: StateFlow<Boolean> = _meteoEnCours.asStateFlow()

    private val _mesure = MutableStateFlow(EtatMesure())
    val mesure: StateFlow<EtatMesure> = _mesure.asStateFlow()

    private val _pression = MutableStateFlow(EtatEssaiPression())
    val pression: StateFlow<EtatEssaiPression> = _pression.asStateFlow()

    private val _vide = MutableStateFlow(EtatEssaiVide())
    val vide: StateFlow<EtatEssaiVide> = _vide.asStateFlow()

    private val _diagnostic = MutableStateFlow(EtatDiagnostic())
    val diagnostic: StateFlow<EtatDiagnostic> = _diagnostic.asStateFlow()

    private val _eau = MutableStateFlow(EtatEauGlacee())
    val eau: StateFlow<EtatEauGlacee> = _eau.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var fluideChoisi: String? = null
    private val debut = System.currentTimeMillis()
    private var essaiPression: Job? = null
    private var essaiVide: Job? = null
    private var session: Job? = null
    private val continu = EnregistrementContinu()

    /** Depuis quand la mesure s'enregistre toute seule ; `null` si rien ne s'enregistre. */
    private val _enregistreDepuis = MutableStateFlow<Instant?>(null)
    val enregistreDepuis: StateFlow<Instant?> = _enregistreDepuis.asStateFlow()

    init {
        viewModelScope.launch {
            var tours = 0
            while (isActive) {
                delay(CONTINU_PAS_MS)
                noterEnContinu()
                if (++tours % CONTINU_ECRITURE_TOURS == 0) continu.instantane()?.let { garder(it) }
            }
        }
        viewModelScope.launch {
            // Plus aucun instrument suivi : on vient de déconnecter, ici ou
            // depuis la notification. Tout ce qui tournait se conclut.
            bluetooth.etats.map { it.isEmpty() }.distinctUntilChanged().collect { vide -> if (vide) conclure() }
        }
        viewModelScope.launch {
            combine(connus.liste, bluetooth.etats, verifies) { a, b, c -> Triple(a, b, c) }.collect { (liste, etats, ver) ->
                recalculer(liste, etats.mapValues { it.value.lectureUtile }, ver)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(2_000)
                val m = _mesure.value
                if (m.bilan.surchauffeK != null || m.bilan.sousRefroidissementK != null) {
                    val point = PointDirect(maintenant(), m.bilan.surchauffeK, m.bilan.sousRefroidissementK)
                    _mesure.update { it.copy(historique = (it.historique + point).takeLast(HISTORIQUE_MAX)) }
                }
            }
        }
    }

    private fun maintenant() = (System.currentTimeMillis() - debut) / 1000.0

    private fun recalculer(liste: List<InstrumentConnu>, lectures: Map<String, Lecture>, ver: Set<String>) {
        _mesure.update { m ->
            val auto = Affectation.automatique(liste, lectures)
            val choisies = m.choisies.filterValues { s -> liste.any { it.adresse == s.adresse } }
            val sources = auto + choisies
            val sondes = sources.mapNotNull { (poste, source) ->
                Affectation.valeur(source, lectures)?.let { poste to it }
            }.toMap()
            val manuels = m.saisies.keys - sondes.keys
            val valeurs = m.saisies.filterKeys { it in manuels } + sondes
            val annonce = sources[Poste.BP]?.let { lectures[it.adresse]?.fluide }
                ?.let { Fluides.normaliser(it) }?.takeIf { CourbesSaturation.couvert(it) }
            val fluide = fluideChoisi ?: annonce ?: m.fluide
            val froid = m.mode == ModeMachine.FROID
            val entrees = EntreesFrigo(
                fluide = fluide,
                bpBar = valeurs[Poste.BP],
                hpBar = valeurs[Poste.HP],
                aspirationC = valeurs[Poste.ASPIRATION],
                liquideC = valeurs[Poste.LIQUIDE],
                repriseC = if (froid) valeurs[Poste.REPRISE] else valeurs[Poste.SOUFFLAGE],
                soufflageC = if (froid) valeurs[Poste.SOUFFLAGE] else valeurs[Poste.REPRISE],
            )
            m.copy(
                fluide = fluide,
                fluideAnnonce = fluideChoisi == null && annonce != null,
                sources = sources,
                choisies = choisies,
                valeurs = valeurs,
                manuels = manuels,
                bilan = CalculFrigo.bilan(entrees),
                courbeCouverte = CourbesSaturation.couvert(fluide),
                verifie = Fluides.normaliser(fluide) in ver,
            )
        }
        rafraichirDiagnostic()
        _eau.update { e ->
            e.copy(
                sondes = buildMap {
                    Affectation.temperatureParRole(Role.EAU_ALLER, liste, lectures)?.let { put(ValeurEau.ALLER, it) }
                    Affectation.temperatureParRole(Role.EAU_RETOUR, liste, lectures)?.let { put(ValeurEau.RETOUR, it) }
                },
            )
        }
        rafraichirEau()
    }

    /** Seulement si une sonde parle : recopier des valeurs tapées ferait une courbe plate et fausse. */
    private suspend fun noterEnContinu() {
        val m = _mesure.value
        if ((m.valeurs.keys - m.manuels).isEmpty()) return
        val clos = continu.noter(photo(Instant.now()))
        _enregistreDepuis.value = continu.debut
        clos?.let { garder(it) }
    }

    /** Sans météo : elle demanderait la position en tâche de fond, ce que l'application ne fait pas. */
    private suspend fun garder(m: MesureEnregistree) {
        mesures.enregistrer(m, meteo = false, position = null, adresseRepli = "")
    }

    private suspend fun conclure() {
        if (_pression.value.enCours) arreterPression()
        if (_vide.value.phase == PhaseVide.TIRAGE || _vide.value.phase == PhaseVide.REMONTEE) terminerVide()
        if (_diagnostic.value.enregistrement) arreterSession()
        val clos = continu.clore()
        _enregistreDepuis.value = null
        clos?.let { garder(it) }
    }

    /** Un réglage — fluide, mode, source — ne passe par aucun flux : on recalcule à la main. */
    private fun relancerCalcul() = recalculer(
        connus.liste.value,
        bluetooth.etats.value.mapValues { it.value.lectureUtile },
        verifies.value,
    )

    // — Registre ———————————————————————————————————————————————————————————

    fun chercher() = bluetooth.chercher()
    fun arreterRecherche() = bluetooth.arreterRecherche()
    fun connecterTous() = bluetooth.connecterTous()

    /** Le geste de l'utilisateur, et lui seul : quitter l'écran ne déconnecte plus rien. */
    fun deconnecterTous() = bluetooth.deconnecterTous()

    fun nomPropose(modele: String) = connus.nomPropose(modele)
    fun couleurProposee() = connus.couleurProposee()

    fun ajouter(d: Decouverte, nom: String, role: Role, couleur: Int) {
        connus.enregistrer(
            InstrumentConnu(
                adresse = d.adresse,
                marque = d.identite.marque,
                famille = d.identite.famille,
                modele = d.identite.modele,
                categorie = d.identite.categorie,
                codeType = d.identite.codeType,
                nom = nom,
                role = role,
                couleur = couleur,
                vuLe = System.currentTimeMillis(),
            ),
        )
        bluetooth.connecter(d.adresse)
    }

    fun modifier(instrument: InstrumentConnu) = connus.enregistrer(instrument)

    /** Décale une grandeur d'une sonde ; zéro rend la valeur lue. */
    fun decaler(adresse: String, grandeur: Grandeur, decalage: Double) {
        if (essaiEnCours()) return
        connus.decaler(adresse, mapOf(grandeur to decalage))
    }

    /** Fait le zéro des pressions de ces instruments, et nomme celles qui ne sont pas à l'air libre. */
    fun remettreAZero(adresses: Collection<String>) {
        if (essaiEnCours()) return
        val zeros = adresses.distinct().mapNotNull { a ->
            bluetooth.etats.value[a]?.takeIf { it.liaison == EtatLiaison.CONNECTE }?.let { a to Corrections.zero(it.brute) }
        }
        zeros.forEach { (a, z) -> if (z.decalages.isNotEmpty()) connus.decaler(a, z.decalages) }
        _message.value = messageZero(zeros.sumOf { it.second.decalages.size }, zeros.flatMap { it.second.refusees })
    }

    /** Un cran de décalage au milieu d'un test se lirait comme une fuite, ou en cacherait une. */
    private fun essaiEnCours(): Boolean = _pression.value.enCours.also {
        if (it) _message.value = "Un test de pression est en cours : réglez les sondes une fois qu'il est terminé."
    }

    fun oublier(adresse: String) {
        bluetooth.deconnecter(adresse)
        connus.oublier(adresse)
    }

    // — Mesure en direct ——————————————————————————————————————————————————

    fun choisirFluide(fluide: String) {
        fluideChoisi = Fluides.normaliser(fluide)
        _mesure.update { it.copy(fluide = fluideChoisi!!) }
        // Un manifold Elitech affiche le fluide lui-même : on le lui dit, pour que
        // son écran et celui du téléphone ne se contredisent pas.
        _mesure.value.sources[Poste.BP]?.let { bluetooth.envoyerFluide(it.adresse, Fluides.afficher(fluide)) }
        relancerCalcul()
    }

    fun choisirMode(mode: ModeMachine) {
        _mesure.update { it.copy(mode = mode) }
        val chaud = mode == ModeMachine.CHAUD
        _diagnostic.update { d ->
            if (d.application.chauffage == chaud) d else d.copy(application = if (chaud) Application.PAC else Application.CLIM)
        }
        relancerCalcul()
    }

    fun choisirSource(poste: Poste, source: Source?) {
        _mesure.update { m -> m.copy(choisies = if (source == null) m.choisies - poste else m.choisies + (poste to source)) }
        relancerCalcul()
    }

    fun candidates(poste: Poste): List<Source> =
        Affectation.candidates(poste, connus.liste.value, bluetooth.etats.value.mapValues { it.value.lectureUtile })

    /** Une valeur tapée pour un poste ; `null` l'efface. */
    fun saisir(poste: Poste, valeur: Double?) {
        _mesure.update { m -> m.copy(saisies = if (valeur == null) m.saisies - poste else m.saisies + (poste to valeur)) }
        relancerCalcul()
    }

    // — Diagnostic ————————————————————————————————————————————————————————

    /** La PAC chauffe : c'est le mode de la mesure qui suit, pour que les deux écrans disent la même chose. */
    fun choisirApplication(application: Application) {
        _diagnostic.update { it.copy(application = application) }
        val mode = if (application.chauffage) ModeMachine.CHAUD else ModeMachine.FROID
        if (_mesure.value.mode != mode) choisirMode(mode) else rafraichirDiagnostic()
    }

    fun choisirDetendeur(detendeur: Detendeur) {
        _diagnostic.update { it.copy(detendeur = detendeur) }
        rafraichirDiagnostic()
        rafraichirEau()
    }

    /**
     * Une session repart toujours de zéro : mêler les points d'une autre machine
     * — ou de la même avant un réglage — ferait juger la stabilité sur un régime
     * qui n'existe plus.
     */
    fun demarrerSession() {
        session?.cancel()
        _diagnostic.update { it.copy(enregistrement = true, points = emptyList()) }
        val depart = System.currentTimeMillis()
        session = viewModelScope.launch {
            while (isActive) {
                val m = _mesure.value
                val b = m.bilan
                val point = PointSession(
                    secondes = (System.currentTimeMillis() - depart) / 1000.0,
                    bpBar = m.valeurs[Poste.BP],
                    hpBar = m.valeurs[Poste.HP],
                    surchauffeK = b.surchauffeK,
                    sousRefroidissementK = b.sousRefroidissementK,
                    evaporationC = b.evaporationC,
                    condensationC = b.condensationC,
                    aspirationC = m.valeurs[Poste.ASPIRATION],
                    liquideC = m.valeurs[Poste.LIQUIDE],
                )
                _diagnostic.update { it.copy(points = (it.points + point).takeLast(SESSION_MAX)) }
                rafraichirDiagnostic()
                delay(SESSION_PAS_MS)
            }
        }
    }

    fun arreterSession() {
        session?.cancel()
        session = null
        _diagnostic.update { it.copy(enregistrement = false) }
        rafraichirDiagnostic()
    }

    private fun rafraichirDiagnostic() {
        val m = _mesure.value
        _diagnostic.update { d ->
            val chaud = d.application.chauffage
            val airs = AirsEchangeurs(
                entreeEvaporateurC = if (chaud) m.valeurs[Poste.EXTERIEUR] else m.valeurs[Poste.REPRISE],
                entreeCondenseurC = if (chaud) m.valeurs[Poste.REPRISE] else m.valeurs[Poste.EXTERIEUR],
            )
            val stabilite = AnalyseStabilite.evaluer(d.points)
            // Une tendance ne se lit que sur une fenêtre complète.
            val tendances = if (stabilite.etat == EtatStabilite.RECUL_INSUFFISANT) Tendances() else stabilite.tendances
            d.copy(
                stabilite = stabilite,
                analyse = MoteurDiagnostic.analyser(MoteurDiagnostic.indicateurs(m.bilan, airs), d.cibles, tendances),
            )
        }
    }

    /** Le diagnostic en clair, pour les notes d'une intervention. */
    fun resumeDiagnostic(): String? {
        val d = _diagnostic.value
        val a = d.analyse
        if (a.constats.isEmpty()) return null
        val quand = LocalDateTime.now().format(FORMAT_HORODATAGE)
        val constats = a.constats.joinToString(", ") { c ->
            "${c.indicateur.court} ${Nombres.enTexte(c.valeur, c.indicateur.decimales)}${if (c.indicateur.unite.isEmpty()) "" else " " + c.indicateur.unite}"
        }
        val regime = when (d.stabilite.etat) {
            EtatStabilite.STABLE -> "régime stabilisé"
            EtatStabilite.EN_MOUVEMENT -> "régime non stabilisé"
            EtatStabilite.RECUL_INSUFFISANT -> "relevé ponctuel"
        }
        val pistes = when {
            a.pistes.isNotEmpty() -> a.pistes.joinToString("; ") { "${it.cause.intitule} (${it.confiance.libelle.lowercase()})" }
            a.toutDansLesCibles -> "tout dans les cibles"
            else -> "aucune piste"
        }
        return "Diagnostic $quand — ${Fluides.afficher(_mesure.value.fluide)}, ${d.application.libelle}, détendeur ${d.detendeur.libelle.lowercase()}, $regime : $constats. Pistes : $pistes."
    }

    // — Eau glacée ————————————————————————————————————————————————————————

    private fun modifierEau(f: (EtatEauGlacee) -> EtatEauGlacee) {
        _eau.update(f)
        rafraichirEau()
    }

    /** Changer de côté repart du premier symptôme de l'autre : les deux listes n'ont rien en commun. */
    fun choisirCoteEau(cote: CoteEau) = modifierEau {
        if (it.cote == cote) {
            it
        } else {
            // L'écart d'eau d'une unité n'est pas celui du groupe : garder ses
            // températures ferait juger l'un sur les mesures de l'autre.
            it.copy(symptome = SymptomeEau.de(cote).first(), saisies = it.saisies - ValeurEau.ALLER - ValeurEau.RETOUR)
        }
    }

    fun choisirSymptomeEau(symptome: SymptomeEau) = modifierEau { it.copy(symptome = symptome) }

    fun choisirChauffageEau(chauffage: Boolean) = modifierEau { it.copy(chauffage = chauffage) }

    fun choisirCaloporteur(caloporteur: Caloporteur) = modifierEau { it.copy(caloporteur = caloporteur) }

    fun choisirTypeVanne(type: TypeVanne) = modifierEau { it.copy(typeVanne = type) }

    fun saisirEau(valeur: ValeurEau, v: Double?) = modifierEau {
        it.copy(saisies = if (v == null) it.saisies - valeur else it.saisies + (valeur to v))
    }

    /** `null` : pas vérifié, ce qui n'est ni oui ni non. */
    fun observerEau(observation: ObservationEau, reponse: Boolean?) = modifierEau {
        it.copy(observations = if (reponse == null) it.observations - observation else it.observations + (observation to reponse))
    }

    /**
     * L'unité suivante du couloir, ou le groupe suivant : mêmes réglages, relevé vierge.
     *
     * Côté groupe, les pressions tapées partent aussi : gardées, elles feraient
     * juger la machine suivante sur le circuit de la précédente.
     */
    fun effacerReleveEau() {
        val groupe = _eau.value.cote == CoteEau.GROUPE
        _eau.update { it.copy(saisies = emptyMap(), observations = emptyMap()) }
        _mesure.update { it.copy(saisies = if (groupe) emptyMap() else it.saisies - Poste.REPRISE - Poste.SOUFFLAGE) }
        relancerCalcul()
    }

    private fun rafraichirEau() {
        val m = _mesure.value
        val detendeur = _diagnostic.value.detendeur
        // L'air de la mesure en direct est rangé par sens de marche ; ici on veut
        // les deux sondes telles quelles, le moteur sait dans quel sens les lire.
        _eau.update { e ->
            val v = e.valeurs
            e.copy(
                analyse = MoteurEauGlacee.analyser(
                    ReleveEau(
                        symptome = e.symptome,
                        chauffage = e.chauffage,
                        caloporteur = e.caloporteur,
                        detendeur = detendeur,
                        allerC = v[ValeurEau.ALLER],
                        retourC = v[ValeurEau.RETOUR],
                        repriseC = m.valeurs[Poste.REPRISE],
                        soufflageC = m.valeurs[Poste.SOUFFLAGE],
                        exterieurC = m.valeurs[Poste.EXTERIEUR],
                        pressionEauBar = v[ValeurEau.PRESSION],
                        debitM3h = v[ValeurEau.DEBIT],
                        puissancePlaqueKw = v[ValeurEau.PUISSANCE],
                        bilan = m.bilan,
                        observations = e.observations,
                    ),
                ),
            )
        }
    }

    /** Le dépannage eau glacée en clair, pour les notes d'une intervention. */
    fun resumeEau(): String? {
        val e = _eau.value
        val a = e.analyse
        val vues = ObservationEau.pour(e.symptome).filter { it in e.observations }
        if (a.constats.isEmpty() && vues.isEmpty()) return null
        val quand = LocalDateTime.now().format(FORMAT_HORODATAGE)
        val ou = if (e.cote == CoteEau.GROUPE) "groupe" else "unité intérieure, " + if (e.chauffage) "chauffage" else "froid"
        val mesures = a.constats.joinToString(", ") {
            "${it.indicateur.court} ${Nombres.enTexte(it.valeur, if (it.indicateur.unite == "%") 0 else 1)} ${it.indicateur.unite}"
        }
        val controles = vues.joinToString(" ; ") { "${it.question.removeSuffix("?").trim()} : ${if (e.observations.getValue(it)) "oui" else "non"}" }
        val pistes = a.pistes.joinToString(" ; ") { "${it.cause.intitule} (${it.confiance.libelle.lowercase()})" }.ifEmpty { "aucune" }
        return listOfNotNull(
            "Eau glacée $quand — $ou, « ${e.symptome.libelle} ».",
            mesures.takeIf { it.isNotEmpty() }?.let { "Mesures : $it." },
            controles.takeIf { it.isNotEmpty() }?.let { "Contrôles : $it." },
            "Pistes : $pistes.",
        ).joinToString(" ")
    }

    fun nomDe(adresse: String): String = connus.trouver(adresse)?.nom ?: adresse

    /**
     * Le relevé du moment, dans une intervention du jour.
     *
     * Les pressions partent toujours : ce sont celles qu'on lit. Surchauffe et
     * sous-refroidissement partent dès qu'ils existent — c'est-à-dire dès que le
     * fluide a une courbe et que la pression y tombe : même règle que la réglette.
     */
    fun enregistrerReleve(destination: Destination) {
        val m = _mesure.value
        viewModelScope.launch {
            val intervention = interventions.observer(destination.id).first() ?: return@launch
            suivi.enregistrerReleve(
                Releve(
                    interventionId = intervention.id,
                    equipementId = intervention.equipementId,
                    bpBar = m.valeurs[Poste.BP]?.arrondi(),
                    hpBar = m.valeurs[Poste.HP]?.arrondi(),
                    surchauffeK = m.bilan.surchauffeK,
                    sousRefroidissementK = m.bilan.sousRefroidissementK,
                ),
            )
            _message.value = "Relevé enregistré dans ${destination.libelle}"
        }
    }

    /** Ce que disent les instruments à l'instant, prêt à être gardé. */
    private fun photo(prisLe: Instant): MesureEnregistree {
        val m = _mesure.value
        return MesureEnregistree(
            prisLe = prisLe,
            fluide = Fluides.afficher(m.fluide),
            mode = m.mode.libelle,
            bpBar = m.valeurs[Poste.BP]?.arrondi(),
            hpBar = m.valeurs[Poste.HP]?.arrondi(),
            aspirationC = m.valeurs[Poste.ASPIRATION]?.arrondi(),
            liquideC = m.valeurs[Poste.LIQUIDE]?.arrondi(),
            repriseC = m.valeurs[Poste.REPRISE]?.arrondi(),
            soufflageC = m.valeurs[Poste.SOUFFLAGE]?.arrondi(),
            exterieurC = m.valeurs[Poste.EXTERIEUR]?.arrondi(),
            evaporationC = m.bilan.evaporationC?.arrondi(),
            condensationC = m.bilan.condensationC?.arrondi(),
            surchauffeK = m.bilan.surchauffeK?.arrondi(),
            sousRefroidissementK = m.bilan.sousRefroidissementK?.arrondi(),
            saisiesManuelles = m.manuels.sortedBy { it.ordinal }.joinToString(",") { it.name },
        )
    }

    /**
     * Garde la mesure du moment, avec son lieu et la météo extérieure.
     *
     * La mesure est **prise au toucher** : les valeurs sont figées avant toute
     * attente — la position peut demander quelques secondes, et une HP qui
     * bouge pendant ce temps ne doit pas remplacer celle qu'on a vue. Depuis le
     * diagnostic, la session qui a précédé part avec ([avecSession]) : c'est elle
     * qui dit si le régime était établi.
     *
     * Choisir une intervention du jour y écrit aussi le relevé, comme avant :
     * le compte-rendu garde ses quatre chiffres, la mesure garde tout le reste.
     */
    fun enregistrerMesure(destination: Destination?, notes: String, avecMeteo: Boolean, avecSession: Boolean) {
        val d = _diagnostic.value
        val prisLe = Instant.now()
        val serie = if (avecSession) d.points.map {
            PointSerie(it.secondes, it.bpBar, it.hpBar, it.surchauffeK, it.sousRefroidissementK, it.evaporationC, it.condensationC, it.aspirationC, it.liquideC)
        } else emptyList()
        val base = photo(prisLe).copy(
            application = if (avecSession) d.application.libelle else "",
            detendeur = if (avecSession) d.detendeur.libelle else "",
            notes = notes.trim(),
            serie = serieEnTexte(serie),
        )
        _meteoEnCours.value = avecMeteo
        viewModelScope.launch {
            try {
                val intervention = destination?.let { interventions.observer(it.id).first() }
                val adresse = intervention?.let { i ->
                    val fiche = i.clientId?.let { id -> clients.clients.first().firstOrNull { it.id == id } }
                    fiche?.adresseComplete?.takeIf { it.isNotBlank() } ?: i.ville
                }.orEmpty()
                val mesure = base.copy(
                    interventionId = intervention?.id,
                    interventionLibelle = destination?.libelle.orEmpty(),
                    equipementId = intervention?.equipementId,
                    equipementNom = intervention?.equipementNom.orEmpty(),
                    clientNom = intervention?.client.orEmpty(),
                )
                if (intervention != null) {
                    suivi.enregistrerReleve(
                        Releve(
                            interventionId = intervention.id,
                            equipementId = intervention.equipementId,
                            bpBar = mesure.bpBar,
                            hpBar = mesure.hpBar,
                            surchauffeK = mesure.surchauffeK,
                            sousRefroidissementK = mesure.sousRefroidissementK,
                        ),
                    )
                }
                val position = if (avecMeteo) runCatching { positionTelephone() }.getOrNull() else null
                val r = mesures.enregistrer(mesure, avecMeteo, position, adresse)
                _message.value = messageMesure(r.mesure, r.raisonSansMeteo, intervention != null)
            } finally {
                _meteoEnCours.value = false
            }
        }
    }

    fun reessayerMeteo(id: String) {
        _meteoEnCours.value = true
        viewModelScope.launch {
            try {
                val r = mesures.reessayerMeteo(id) ?: return@launch
                _message.value = r.raisonSansMeteo?.message ?: ("Météo ajoutée : " + resumeMeteo(r.mesure))
            } finally {
                _meteoEnCours.value = false
            }
        }
    }

    fun supprimerMesure(id: String) {
        // Supprimer l'enregistrement en cours en commence un autre, sans quoi la
        // ligne reviendrait à la minute suivante.
        if (continu.estEnCours(id)) {
            continu.abandonner()
            _enregistreDepuis.value = null
        }
        viewModelScope.launch { mesures.supprimer(id) }
    }

    /** Les mesures en fichier, pour une IA ou un tableur ; `null` s'il n'y a rien. */
    suspend fun exporterMesures(json: Boolean): Uri? {
        val liste = mesuresEnregistrees.value.ifEmpty { mesures.toutes.first() }
        if (liste.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            val fichier = documents.fichier(ExportMesures.nomFichier(if (json) "json" else "csv"))
            fichier.writeText(if (json) ExportMesures.json(liste) else ExportMesures.csv(liste), Charsets.UTF_8)
            documents.uri(fichier)
        }
    }

    private fun messageMesure(m: MesureEnregistree, raison: com.frigopro.app.data.RaisonMeteo?, releve: Boolean): String {
        val ou = if (releve) " et relevé ajouté à ${m.interventionLibelle}" else ""
        return when {
            m.aMeteo -> "Mesure enregistrée$ou · ${resumeMeteo(m)}"
            raison != null -> "Mesure enregistrée$ou, sans météo. ${raison.message}"
            else -> "Mesure enregistrée$ou"
        }
    }

    fun messageLu() {
        _message.value = null
    }

    // — Test de pression ——————————————————————————————————————————————————

    /** La pression la plus haute en vue : un test à l'azote se lit sur le manomètre HP. */
    private fun pressionTest(): Double? = _mesure.value.valeurs[Poste.HP] ?: _mesure.value.valeurs[Poste.BP]

    /** La température du tube, si une sonde la mesure, pour compenser. */
    private fun temperatureTest(): Double? {
        val lectures = bluetooth.etats.value.mapValues { it.value.lectureUtile }
        val ambiance = connus.liste.value.firstOrNull { it.role == Role.AMBIANCE || it.role == Role.EXTERIEUR }
            ?.let { i ->
                listOf(Grandeur.TEMPERATURE_AIR, Grandeur.TEMPERATURE, Grandeur.TEMPERATURE_SURFACE)
                    .firstNotNullOfOrNull { lectures[i.adresse]?.valeur(it) }
            }
        return ambiance ?: _mesure.value.valeurs[Poste.ASPIRATION] ?: _mesure.value.valeurs[Poste.LIQUIDE]
    }

    fun reglerPression(seuilBar: Double? = null, dureeMin: Int? = null) {
        _pression.update { it.copy(seuilBar = seuilBar ?: it.seuilBar, dureeMin = dureeMin ?: it.dureeMin) }
    }

    fun demarrerPression() {
        val depart = maintenant()
        _pression.update { it.copy(enCours = true, points = emptyList(), resultat = null, debutLe = LocalDateTime.now()) }
        essaiPression?.cancel()
        essaiPression = viewModelScope.launch {
            while (isActive) {
                pressionTest()?.let { p ->
                    _pression.update { it.copy(points = it.points + PointPression(maintenant() - depart, p, temperatureTest())) }
                }
                if (maintenant() - depart >= _pression.value.dureeMin * 60) {
                    arreterPression()
                    break
                }
                delay(PAS_PRESSION_MS)
            }
        }
    }

    fun arreterPression() {
        essaiPression?.cancel()
        _pression.update { it.copy(enCours = false, resultat = EssaiPression.analyser(it.points, it.seuilBar)) }
    }

    fun reprendrePression() {
        essaiPression?.cancel()
        _pression.update { EtatEssaiPression(seuilBar = it.seuilBar, dureeMin = it.dureeMin) }
    }

    // — Tirage au vide —————————————————————————————————————————————————————

    private fun videActuel(): Double? {
        val lectures = bluetooth.etats.value.mapValues { it.value.lectureUtile }
        return connus.liste.value.firstNotNullOfOrNull { lectures[it.adresse]?.valeur(Grandeur.VIDE) }
    }

    fun videDisponible(): Boolean = videActuel() != null

    fun reglerVide(objectif: Double? = null, limite: Double? = null, dureeMin: Int? = null) {
        _vide.update {
            it.copy(
                objectifMicrons = objectif ?: it.objectifMicrons,
                limiteMicrons = limite ?: it.limiteMicrons,
                dureeRemonteeMin = dureeMin ?: it.dureeRemonteeMin,
            )
        }
    }

    fun demarrerTirage() {
        val depart = maintenant()
        _vide.update { it.copy(phase = PhaseVide.TIRAGE, tirage = emptyList(), remontee = emptyList(), resultat = null, debutLe = LocalDateTime.now()) }
        essaiVide?.cancel()
        essaiVide = viewModelScope.launch {
            while (isActive) {
                videActuel()?.let { v -> _vide.update { it.copy(tirage = (it.tirage + PointVide(maintenant() - depart, v)).takeLast(POINTS_MAX)) } }
                delay(PAS_VIDE_MS)
            }
        }
    }

    /** Vannes fermées, pompe arrêtée : on regarde si le vide tient. */
    fun isoler() {
        val depart = maintenant()
        _vide.update { it.copy(phase = PhaseVide.REMONTEE, remontee = emptyList()) }
        essaiVide?.cancel()
        essaiVide = viewModelScope.launch {
            while (isActive) {
                videActuel()?.let { v -> _vide.update { it.copy(remontee = it.remontee + PointVide(maintenant() - depart, v)) } }
                if (maintenant() - depart >= _vide.value.dureeRemonteeMin * 60) {
                    terminerVide()
                    break
                }
                delay(PAS_VIDE_MS)
            }
        }
    }

    fun terminerVide() {
        essaiVide?.cancel()
        _vide.update { it.copy(phase = PhaseVide.TERMINE, resultat = EssaiVide.analyserRemontee(it.remontee, it.limiteMicrons)) }
    }

    fun reprendreVide() {
        essaiVide?.cancel()
        _vide.update { EtatEssaiVide(objectifMicrons = it.objectifMicrons, limiteMicrons = it.limiteMicrons, dureeRemonteeMin = it.dureeRemonteeMin) }
    }

    // — Joindre un essai ————————————————————————————————————————————————————

    fun resumePression(): String? {
        val e = _pression.value
        val r = e.resultat ?: return null
        val quand = e.debutLe?.format(FORMAT_HORODATAGE).orEmpty()
        val verdict = if (r.etanche) "étanche" else "FUITE"
        val compensation = if (r.temperatureCompensee) "compensée en température" else "sans compensation de température"
        return "Test de pression $quand : ${Nombres.enTexte(r.debut.pressionBar, 1)} bar pendant ${r.dureeMinutes} min, " +
            "variation ${signe(r.perteCompenseeBar)} bar ($compensation, brute ${signe(r.perteBruteBar)} bar), " +
            "seuil ${Nombres.enTexte(r.seuilBar)} bar → $verdict."
    }

    fun resumeVide(): String? {
        val e = _vide.value
        val r = e.resultat ?: return null
        val quand = e.debutLe?.format(FORMAT_HORODATAGE).orEmpty()
        val atteint = e.tirage.minOfOrNull { it.microns }
        val verdict = if (r.tenu) "vide tenu" else "vide non tenu"
        return "Tirage au vide $quand : ${atteint?.let { Nombres.enTexte(it, 0) + " µm atteints, " }.orEmpty()}" +
            "remontée ${Nombres.enTexte(r.departMicrons, 0)} → ${Nombres.enTexte(r.finMicrons, 0)} µm en ${r.dureeMinutes} min " +
            "(limite ${Nombres.enTexte(r.limiteMicrons, 0)} µm) → $verdict. ${r.allure.explication}"
    }

    /** Ajoute le résumé d'un essai aux notes d'une intervention du jour. */
    fun joindre(destination: Destination, resume: String) {
        viewModelScope.launch {
            val intervention = interventions.observer(destination.id).first() ?: return@launch
            val notes = listOf(intervention.notes.trim(), resume).filter { it.isNotEmpty() }.joinToString("\n")
            interventions.enregistrer(intervention.copy(notes = notes))
            _message.value = "Ajouté aux notes de ${destination.libelle}"
        }
    }

    // — Partager un essai ————————————————————————————————————————————————————

    suspend fun pdfPression(): Uri? {
        val e = _pression.value
        val resume = resumePression() ?: return null
        val fichier = PdfEssai.ecrire(
            documents = documents,
            nomFichier = "Test-pression-${horodatageFichier(e.debutLe)}.pdf",
            titre = "Test de pression",
            lignes = listOf(resume),
            courbe = e.points.map { it.secondes / 60 to it.pressionBar },
            logarithmique = false,
            legendeCourbe = "Pression relative (bar) en fonction du temps (min)",
        )
        return fichier?.let(documents::uri)
    }

    suspend fun pdfVide(): Uri? {
        val e = _vide.value
        val resume = resumeVide() ?: return null
        val fichier = PdfEssai.ecrire(
            documents = documents,
            nomFichier = "Tirage-vide-${horodatageFichier(e.debutLe)}.pdf",
            titre = "Tirage au vide",
            lignes = listOf(resume),
            courbe = e.remontee.map { it.secondes / 60 to it.microns },
            logarithmique = false,
            legendeCourbe = "Remontée vannes fermées : vide (µm) en fonction du temps (min)",
        )
        return fichier?.let(documents::uri)
    }

    private fun horodatageFichier(t: LocalDateTime?) =
        (t ?: LocalDateTime.now()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))

    override fun onCleared() {
        bluetooth.arreterRecherche()
        bluetooth.deconnecterTous()
    }

    private fun Double.arrondi() = (this * 100).let { Math.round(it) / 100.0 }

    private fun signe(v: Double) = (if (v > 0) "+" else if (v < 0) "−" else "") + Nombres.enTexte(kotlin.math.abs(v))

    companion object {
        private const val HISTORIQUE_MAX = 300
        /** Un point toutes les cinq secondes, vingt minutes au plus. */
        private const val SESSION_PAS_MS = 5_000L
        private const val SESSION_MAX = 240
        private const val CONTINU_PAS_MS = 5_000L
        /** Une écriture par minute : c'est ce qu'on perdrait au pire si Android tuait l'application. */
        private const val CONTINU_ECRITURE_TOURS = 12
        private const val POINTS_MAX = 3_600
        private const val PAS_PRESSION_MS = 10_000L
        private const val PAS_VIDE_MS = 2_000L
        private val FORMAT_HORODATAGE = DateTimeFormatter.ofPattern("dd/MM HH:mm")

        /** « 8,0 °C · 82 % HR · couvert » : ce qu'on lit d'un coup d'œil. */
        fun resumeMeteo(m: MesureEnregistree): String = listOfNotNull(
            m.meteoTemperatureC?.let { Nombres.enTexte(it, 1) + " °C" },
            m.meteoHumiditePourcent?.let { Nombres.enTexte(it, 0) + " % HR" },
            Meteo.ciel(m.meteoSymbole).lowercase().takeIf { it.isNotBlank() },
        ).joinToString(" · ")

        private fun libelle(i: Intervention): String =
            listOf(i.heure.toString().take(5), i.client, i.equipementNom).filter { it.isNotBlank() }.joinToString(" · ")

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                val conteneur = (application as FrigoProApplication).conteneur
                InstrumentsViewModel(
                    conteneur.instruments,
                    conteneur.instrumentsConnus,
                    conteneur.verificationsFluide,
                    conteneur.interventions,
                    conteneur.suivi,
                    conteneur.documents,
                    conteneur.mesures,
                    conteneur.clients,
                    conteneur.localisation::position,
                )
            }
        }
    }
}
