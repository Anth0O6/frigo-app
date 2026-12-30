package com.frigopro.app.ui.instruments

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.data.RappelsFactures
import com.frigopro.app.data.instruments.EtatLiaison
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.Poste
import com.frigopro.app.data.instruments.Role
import com.frigopro.app.ui.envoyerDocument
import kotlinx.coroutines.launch

/** Les écrans des instruments, une seule profondeur à la fois. */
enum class VueInstruments { ACCUEIL, RECHERCHE, FICHE, DIRECT, SOURCES, PRESSION, VIDE, DIAGNOSTIC, EAU_GLACEE, ENREGISTREES }

/** Les permissions Bluetooth, qui ne sont pas les mêmes avant et après Android 12. */
private val PERMISSIONS: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

/**
 * Empêche la mise en veille tant que ce composable est affiché.
 *
 * On lit ses mesures les deux mains sur les vannes : un écran qui s'éteint
 * oblige à se déganter pour le rallumer. Le drapeau est porté par la **vue** et
 * non par un verrou d'alimentation : aucune permission, le bouton de
 * verrouillage garde la main, et Android l'ignore dès que l'application n'est
 * plus à l'écran. Il est rendu en quittant l'onglet, faute de quoi toute
 * l'application viderait la batterie.
 */
@Composable
internal fun GarderEcranAllume() {
    val vue = LocalView.current
    DisposableEffect(vue) {
        vue.keepScreenOn = true
        onDispose { vue.keepScreenOn = false }
    }
}

/**
 * Le ViewModel des instruments, tenu par l'application et non par l'activité :
 * la mesure et les essais continuent quand l'écran disparaît.
 */
@Composable
private fun instrumentsViewModel(): InstrumentsViewModel {
    val application = LocalContext.current.applicationContext as FrigoProApplication
    return viewModel(
        viewModelStoreOwner = application,
        factory = InstrumentsViewModel.Factory,
        extras = MutableCreationExtras().apply {
            set(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY, application)
        },
    )
}

/**
 * L'onglet Mesures : les instruments connectés et ce qu'on fait avec.
 *
 * Même parti que partout ailleurs : un écran **remplace** l'autre, un
 * `BackHandler` remonte d'un cran. La vue ouverte est tenue par la coquille,
 * comme celles des autres onglets : elle survit à un détour par une
 * intervention, et toucher l'onglet déjà ouvert ramène à son accueil. Les
 * permissions sont demandées à l'entrée, une fois — on ne peut rien faire
 * d'utile ici sans elles, et les demander plus tard, au milieu d'un geste,
 * casserait ce geste.
 */
@Composable
fun InstrumentsRoute(
    vue: VueInstruments,
    onVue: (VueInstruments) -> Unit,
    viewModel: InstrumentsViewModel = instrumentsViewModel(),
) {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    val instruments by viewModel.instruments.collectAsStateWithLifecycle()
    val etats by viewModel.etats.collectAsStateWithLifecycle()
    val decouvertes by viewModel.decouvertes.collectAsStateWithLifecycle()
    val recherche by viewModel.recherche.collectAsStateWithLifecycle()
    val mesure by viewModel.mesure.collectAsStateWithLifecycle()
    val pression by viewModel.pression.collectAsStateWithLifecycle()
    val vide by viewModel.vide.collectAsStateWithLifecycle()
    val diagnostic by viewModel.diagnostic.collectAsStateWithLifecycle()
    val eau by viewModel.eau.collectAsStateWithLifecycle()
    val destinations by viewModel.destinations.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val enregistrees by viewModel.mesuresEnregistrees.collectAsStateWithLifecycle()
    val meteoEnCours by viewModel.meteoEnCours.collectAsStateWithLifecycle()
    val enregistreDepuis by viewModel.enregistreDepuis.collectAsStateWithLifecycle()

    var ficheAdresse by rememberSaveable { mutableStateOf<String?>(null) }
    var joindre by remember { mutableStateOf<(() -> String?)?>(null) }
    /** La boîte d'enregistrement est ouverte ; `true` si elle vient du diagnostic, qui emporte sa session. */
    var enregistrer by remember { mutableStateOf<Boolean?>(null) }
    /** Ce qu'on attend d'enregistrer pendant que le système demande la position. */
    var enAttente by remember { mutableStateOf<(() -> Unit)?>(null) }
    val demandePosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Accordée ou non, la mesure part : refusée, l'adresse du client prend le relais.
        enAttente?.invoke()
        enAttente = null
    }

    fun accordees() = PERMISSIONS.all { ContextCompat.checkSelfPermission(contexte, it) == PackageManager.PERMISSION_GRANTED }
    var permis by remember { mutableStateOf(accordees()) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permis = accordees()
        if (permis) viewModel.connecterTous()
    }

    LaunchedEffect(Unit) {
        if (!permis) demande.launch(PERMISSIONS) else viewModel.connecterTous()
    }
    GarderEcranAllume()

    // La mesure continue une fois l'application quittée, et c'est la notification
    // qui le dit et permet de l'arrêter : on la demande quand elle a un objet, au
    // premier instrument connecté. Refusée, la mesure continue de même.
    val demandeNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val connecte = etats.any { it.value.liaison == EtatLiaison.CONNECTE }
    var notificationDemandee by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(connecte) {
        if (connecte && !notificationDemandee && Build.VERSION.SDK_INT >= 33 && !RappelsFactures.notificationsAutorisees(contexte)) {
            notificationDemandee = true
            demandeNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(contexte, it, Toast.LENGTH_LONG).show()
            viewModel.messageLu()
        }
    }

    BackHandler(enabled = vue != VueInstruments.ACCUEIL) {
        onVue(if (vue == VueInstruments.SOURCES) VueInstruments.DIRECT else VueInstruments.ACCUEIL)
    }

    val alerte: Pair<String, (() -> Unit)?>? = when {
        !viewModel.bluetoothDisponible -> "Ce téléphone n'a pas de Bluetooth." to null
        !permis -> "FrigoPro n'a pas l'autorisation d'utiliser le Bluetooth." to { demande.launch(PERMISSIONS) }
        !viewModel.bluetoothActif() -> "Le Bluetooth est éteint." to {
            contexte.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        else -> null
    }

    when (vue) {
        VueInstruments.ACCUEIL -> EcranAccueilInstruments(
            instruments = instruments,
            etats = etats,
            alerte = alerte?.first,
            onAlerte = alerte?.second,
            onRetour = null,
            onDirect = { onVue(VueInstruments.DIRECT) },
            onDiagnostic = { onVue(VueInstruments.DIAGNOSTIC) },
            onEauGlacee = { onVue(VueInstruments.EAU_GLACEE) },
            onEnregistrees = { onVue(VueInstruments.ENREGISTREES) },
            nombreEnregistrees = enregistrees.size,
            onPression = { onVue(VueInstruments.PRESSION) },
            onVide = { onVue(VueInstruments.VIDE) },
            onAjouter = { onVue(VueInstruments.RECHERCHE) },
            onOuvrir = { ficheAdresse = it.adresse; onVue(VueInstruments.FICHE) },
            onConnecter = viewModel::connecterTous,
            enregistreDepuis = enregistreDepuis,
            onDeconnecter = viewModel::deconnecterTous,
        )

        VueInstruments.RECHERCHE -> {
            DisposableEffect(Unit) {
                if (permis) viewModel.chercher()
                onDispose { viewModel.arreterRecherche() }
            }
            EcranRecherche(
                decouvertes = decouvertes,
                connues = instruments.map { it.adresse }.toSet(),
                enCours = recherche,
                nomPropose = viewModel::nomPropose,
                couleurProposee = viewModel::couleurProposee,
                onChercher = viewModel::chercher,
                onAjouter = { d, nom, role, couleur ->
                    viewModel.ajouter(d, nom, role, couleur)
                    onVue(VueInstruments.ACCUEIL)
                },
                onRetour = { onVue(VueInstruments.ACCUEIL) },
            )
        }

        VueInstruments.FICHE -> {
            val instrument = instruments.firstOrNull { it.adresse == ficheAdresse }
            if (instrument == null) {
                // Oublié depuis : la fiche se referme d'elle-même.
                LaunchedEffect(Unit) { onVue(VueInstruments.ACCUEIL) }
            } else {
                EcranFicheInstrument(
                    instrument = instrument,
                    etat = etats[instrument.adresse],
                    onModifier = viewModel::modifier,
                    onDecaler = { grandeur, decalage -> viewModel.decaler(instrument.adresse, grandeur, decalage) },
                    onZero = { viewModel.remettreAZero(listOf(instrument.adresse)) },
                    onOublier = { viewModel.oublier(instrument.adresse) },
                    onRetour = { onVue(VueInstruments.ACCUEIL) },
                )
            }
        }

        VueInstruments.DIRECT -> EcranMesureDirect(
            mesure = mesure,
            instruments = instruments,
            onFluide = viewModel::choisirFluide,
            onMode = viewModel::choisirMode,
            onSources = { onVue(VueInstruments.SOURCES) },
            etats = etats,
            onZero = viewModel::remettreAZero,
            onEnregistrer = { enregistrer = false },
            onRetour = { onVue(VueInstruments.ACCUEIL) },
        )

        VueInstruments.DIAGNOSTIC -> EcranDiagnostic(
            mesure = mesure,
            diagnostic = diagnostic,
            onFluide = viewModel::choisirFluide,
            onApplication = viewModel::choisirApplication,
            onDetendeur = viewModel::choisirDetendeur,
            onSaisir = viewModel::saisir,
            onDemarrer = viewModel::demarrerSession,
            onArreter = viewModel::arreterSession,
            onJoindre = { joindre = viewModel::resumeDiagnostic },
            onEnregistrerMesure = { enregistrer = true },
            onRetour = { onVue(VueInstruments.ACCUEIL) },
        )

        VueInstruments.EAU_GLACEE -> EcranEauGlacee(
            etat = eau,
            mesure = mesure,
            detendeur = diagnostic.detendeur,
            actions = ActionsEauGlacee(
                onCote = viewModel::choisirCoteEau,
                onSymptome = viewModel::choisirSymptomeEau,
                onChauffage = viewModel::choisirChauffageEau,
                onCaloporteur = viewModel::choisirCaloporteur,
                onTypeVanne = viewModel::choisirTypeVanne,
                onSaisirEau = viewModel::saisirEau,
                onSaisirPoste = viewModel::saisir,
                onObserver = viewModel::observerEau,
                onFluide = viewModel::choisirFluide,
                onDetendeur = viewModel::choisirDetendeur,
                onEffacer = viewModel::effacerReleveEau,
                onJoindre = { joindre = viewModel::resumeEau },
                onRetour = { onVue(VueInstruments.ACCUEIL) },
            ),
        )

        VueInstruments.ENREGISTREES -> EcranMesuresEnregistrees(
            mesures = enregistrees,
            meteoEnCours = meteoEnCours,
            onReessayer = viewModel::reessayerMeteo,
            onSupprimer = viewModel::supprimerMesure,
            onExporter = { json ->
                portee.launch {
                    viewModel.exporterMesures(json)?.let {
                        contexte.envoyerDocument(it, "Mesures FrigoPro", "Mesures de pression et de température, avec la météo extérieure.")
                    }
                }
            },
            onRetour = { onVue(VueInstruments.ACCUEIL) },
        )

        VueInstruments.SOURCES -> EcranSources(
            mesure = mesure,
            instruments = instruments,
            candidates = viewModel::candidates,
            onChoisir = viewModel::choisirSource,
            onRetour = { onVue(VueInstruments.DIRECT) },
        )

        VueInstruments.PRESSION -> {
            val actuelle = mesure.valeurs[Poste.HP] ?: mesure.valeurs[Poste.BP]
            val temperature = instruments.firstOrNull { it.role == Role.AMBIANCE || it.role == Role.EXTERIEUR }
                ?.let { i -> etats[i.adresse]?.lectureUtile?.let { it.valeur(Grandeur.TEMPERATURE_AIR) ?: it.valeur(Grandeur.TEMPERATURE) } }
                ?: mesure.valeurs[Poste.ASPIRATION] ?: mesure.valeurs[Poste.LIQUIDE]
            EcranEssaiPression(
                essai = pression,
                pressionActuelle = actuelle,
                temperatureActuelle = temperature,
                onReglage = { seuil, duree -> viewModel.reglerPression(seuil, duree) },
                onDemarrer = viewModel::demarrerPression,
                onArreter = viewModel::arreterPression,
                onReprendre = viewModel::reprendrePression,
                onJoindre = { joindre = viewModel::resumePression },
                onPartager = {
                    portee.launch {
                        viewModel.pdfPression()?.let { contexte.envoyerDocument(it, "Test de pression", viewModel.resumePression().orEmpty()) }
                    }
                },
                onRetour = { onVue(VueInstruments.ACCUEIL) },
            )
        }

        VueInstruments.VIDE -> {
            val actuel = instruments.firstNotNullOfOrNull { etats[it.adresse]?.lectureUtile?.valeur(Grandeur.VIDE) }
            EcranEssaiVide(
                essai = vide,
                videActuel = actuel,
                onReglage = { o, l, d -> viewModel.reglerVide(o, l, d) },
                onDemarrer = viewModel::demarrerTirage,
                onIsoler = viewModel::isoler,
                onTerminer = viewModel::terminerVide,
                onReprendre = viewModel::reprendreVide,
                onJoindre = { joindre = viewModel::resumeVide },
                onPartager = {
                    portee.launch {
                        viewModel.pdfVide()?.let { contexte.envoyerDocument(it, "Tirage au vide", viewModel.resumeVide().orEmpty()) }
                    }
                },
                onRetour = { onVue(VueInstruments.ACCUEIL) },
            )
        }
    }

    enregistrer?.let { depuisDiagnostic ->
        DialogueEnregistrerMesure(
            destinations = destinations,
            onEnregistrer = { destination, notes, meteo ->
                enregistrer = null
                val geste = { viewModel.enregistrerMesure(destination, notes, meteo, avecSession = depuisDiagnostic) }
                val positionPermise = ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (meteo && !positionPermise) {
                    enAttente = geste
                    demandePosition.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                } else {
                    geste()
                }
            },
            onFermer = { enregistrer = null },
        )
    }
    joindre?.let { resume ->
        DialogueDestination(
            titre = "Joindre aux notes de…",
            destinations = destinations,
            onChoisir = { d -> resume()?.let { viewModel.joindre(d, it) }; joindre = null },
            onFermer = { joindre = null },
        )
    }
}
