package com.frigopro.app.ui.instruments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.Fluides
import com.frigopro.app.data.Intervention
import com.frigopro.app.data.InterventionRepository
import com.frigopro.app.data.Releve
import com.frigopro.app.data.StockageDocuments
import com.frigopro.app.data.SuiviRepository
import android.net.Uri
import com.frigopro.app.data.VerificationFluideRepository
import com.frigopro.app.data.instruments.Affectation
import com.frigopro.app.data.instruments.BilanFrigo
import com.frigopro.app.data.instruments.CalculFrigo
import com.frigopro.app.data.instruments.Decouverte
import com.frigopro.app.data.instruments.EntreesFrigo
import com.frigopro.app.data.instruments.EssaiPression
import com.frigopro.app.data.instruments.EssaiVide
import com.frigopro.app.data.instruments.EtatInstrument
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
import kotlinx.coroutines.flow.first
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
    /** La courbe a été vérifiée : surchauffe et sous-refroidissement peuvent entrer dans un relevé. */
    val reportable: Boolean = false,
    val plageSurchauffe: Plage = Plage(4.0, 8.0),
    val plageSousRefroidissement: Plage = Plage(3.0, 8.0),
    val historique: List<PointDirect> = emptyList(),
)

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
 * connus et leurs lectures — une fois par seconde. Rien n'est stocké de la mesure
 * en direct : c'est une vue sur ce que disent les sondes, et elle cesse avec elles.
 * Les essais, eux, accumulent leurs points ici pour toute leur durée ; ils
 * survivent donc à un changement d'onglet, ce qui est indispensable pour un test
 * de pression d'une heure, mais pas à la fermeture de l'application, qu'un
 * technicien ne fait pas au milieu d'un essai.
 */
class InstrumentsViewModel(
    private val bluetooth: GestionnaireInstruments,
    private val connus: InstrumentsConnus,
    private val verifications: VerificationFluideRepository,
    private val interventions: InterventionRepository,
    private val suivi: SuiviRepository,
    private val documents: StockageDocuments,
) : ViewModel() {

    val instruments: StateFlow<List<InstrumentConnu>> = connus.liste
    val decouvertes: StateFlow<List<Decouverte>> = bluetooth.decouvertes
    val recherche: StateFlow<Boolean> = bluetooth.recherche
    val etats: StateFlow<Map<String, EtatInstrument>> = bluetooth.etats

    val bluetoothDisponible: Boolean get() = bluetooth.disponible
    fun bluetoothActif(): Boolean = bluetooth.active

    private val verifies: StateFlow<Set<String>> = verifications.verifies
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val destinations: StateFlow<List<Destination>> = interventions.observerJournee(LocalDate.now())
        .map { liste -> liste.map { Destination(it.id, libelle(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _mesure = MutableStateFlow(EtatMesure())
    val mesure: StateFlow<EtatMesure> = _mesure.asStateFlow()

    private val _pression = MutableStateFlow(EtatEssaiPression())
    val pression: StateFlow<EtatEssaiPression> = _pression.asStateFlow()

    private val _vide = MutableStateFlow(EtatEssaiVide())
    val vide: StateFlow<EtatEssaiVide> = _vide.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var fluideChoisi: String? = null
    private val debut = System.currentTimeMillis()
    private var essaiPression: Job? = null
    private var essaiVide: Job? = null

    init {
        viewModelScope.launch {
            combine(connus.liste, bluetooth.etats, verifies) { a, b, c -> Triple(a, b, c) }.collect { (liste, etats, ver) ->
                recalculer(liste, etats.mapValues { it.value.lecture }, ver)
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
            val valeurs = sources.mapNotNull { (poste, source) ->
                Affectation.valeur(source, lectures)?.let { poste to it }
            }.toMap()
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
                bilan = CalculFrigo.bilan(entrees),
                courbeCouverte = CourbesSaturation.couvert(fluide),
                reportable = Fluides.normaliser(fluide) in ver,
            )
        }
    }

    /** Un réglage — fluide, mode, source — ne passe par aucun flux : on recalcule à la main. */
    private fun relancerCalcul() = recalculer(
        connus.liste.value,
        bluetooth.etats.value.mapValues { it.value.lecture },
        verifies.value,
    )

    // — Registre ———————————————————————————————————————————————————————————

    fun chercher() = bluetooth.chercher()
    fun arreterRecherche() = bluetooth.arreterRecherche()
    fun connecterTous() = bluetooth.connecterTous()
    fun deconnecterTous() {
        if (_pression.value.enCours || _vide.value.phase == PhaseVide.TIRAGE || _vide.value.phase == PhaseVide.REMONTEE) return
        bluetooth.deconnecterTous()
    }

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
        relancerCalcul()
    }

    fun choisirSource(poste: Poste, source: Source?) {
        _mesure.update { m -> m.copy(choisies = if (source == null) m.choisies - poste else m.choisies + (poste to source)) }
        relancerCalcul()
    }

    fun candidates(poste: Poste): List<Source> =
        Affectation.candidates(poste, connus.liste.value, bluetooth.etats.value.mapValues { it.value.lecture })

    fun nomDe(adresse: String): String = connus.trouver(adresse)?.nom ?: adresse

    /**
     * Le relevé du moment, dans une intervention du jour.
     *
     * Les pressions partent toujours : ce sont celles qu'on lit. Surchauffe et
     * sous-refroidissement ne partent que si la courbe du fluide a été vérifiée —
     * même règle que la réglette, et pour la même raison : une fois dans le relevé,
     * le chiffre devient un fait signé par le client.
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
                    surchauffeK = m.bilan.surchauffeK?.takeIf { m.reportable },
                    sousRefroidissementK = m.bilan.sousRefroidissementK?.takeIf { m.reportable },
                ),
            )
            _message.value = if (m.reportable || (m.bilan.surchauffeK == null && m.bilan.sousRefroidissementK == null)) {
                "Relevé enregistré dans ${destination.libelle}"
            } else {
                "Pressions enregistrées. Surchauffe et sous-refroidissement ne partent qu'une fois la courbe ${Fluides.afficher(m.fluide)} vérifiée."
            }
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
        val lectures = bluetooth.etats.value.mapValues { it.value.lecture }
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
        val lectures = bluetooth.etats.value.mapValues { it.value.lecture }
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
        private const val POINTS_MAX = 3_600
        private const val PAS_PRESSION_MS = 10_000L
        private const val PAS_VIDE_MS = 2_000L
        private val FORMAT_HORODATAGE = DateTimeFormatter.ofPattern("dd/MM HH:mm")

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
                )
            }
        }
    }
}
