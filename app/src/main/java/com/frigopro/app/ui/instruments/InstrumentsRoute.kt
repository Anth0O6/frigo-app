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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.Poste
import com.frigopro.app.data.instruments.Role
import com.frigopro.app.ui.envoyerDocument
import kotlinx.coroutines.launch

/** Les écrans des instruments, une seule profondeur à la fois. */
enum class VueInstruments { ACCUEIL, RECHERCHE, FICHE, DIRECT, SOURCES, PRESSION, VIDE }

/** Les permissions Bluetooth, qui ne sont pas les mêmes avant et après Android 12. */
private val PERMISSIONS: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

/**
 * Les instruments connectés, ouverts depuis l'onglet Outils.
 *
 * Même parti que partout ailleurs : un écran **remplace** l'autre, un
 * `BackHandler` remonte d'un cran, et l'accueil rend la main à l'onglet. Les
 * permissions sont demandées à l'entrée, une fois — on ne peut rien faire
 * d'utile ici sans elles, et les demander plus tard, au milieu d'un geste,
 * casserait ce geste.
 */
@Composable
fun InstrumentsRoute(
    onFermer: () -> Unit,
    viewModel: InstrumentsViewModel = viewModel(factory = InstrumentsViewModel.Factory),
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
    val destinations by viewModel.destinations.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var vue by rememberSaveable { mutableStateOf(VueInstruments.ACCUEIL) }
    var ficheAdresse by rememberSaveable { mutableStateOf<String?>(null) }
    var joindre by remember { mutableStateOf<(() -> String?)?>(null) }
    var enregistrer by remember { mutableStateOf(false) }

    fun accordees() = PERMISSIONS.all { ContextCompat.checkSelfPermission(contexte, it) == PackageManager.PERMISSION_GRANTED }
    var permis by remember { mutableStateOf(accordees()) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permis = accordees()
        if (permis) viewModel.connecterTous()
    }

    LaunchedEffect(Unit) {
        if (!permis) demande.launch(PERMISSIONS) else viewModel.connecterTous()
    }
    DisposableEffect(Unit) { onDispose { viewModel.deconnecterTous() } }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(contexte, it, Toast.LENGTH_LONG).show()
            viewModel.messageLu()
        }
    }

    BackHandler(enabled = vue != VueInstruments.ACCUEIL) {
        vue = if (vue == VueInstruments.SOURCES) VueInstruments.DIRECT else VueInstruments.ACCUEIL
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
            onRetour = onFermer,
            onDirect = { vue = VueInstruments.DIRECT },
            onPression = { vue = VueInstruments.PRESSION },
            onVide = { vue = VueInstruments.VIDE },
            onAjouter = { vue = VueInstruments.RECHERCHE },
            onOuvrir = { ficheAdresse = it.adresse; vue = VueInstruments.FICHE },
            onConnecter = viewModel::connecterTous,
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
                    vue = VueInstruments.ACCUEIL
                },
                onRetour = { vue = VueInstruments.ACCUEIL },
            )
        }

        VueInstruments.FICHE -> {
            val instrument = instruments.firstOrNull { it.adresse == ficheAdresse }
            if (instrument == null) {
                // Oublié depuis : la fiche se referme d'elle-même.
                LaunchedEffect(Unit) { vue = VueInstruments.ACCUEIL }
            } else {
                EcranFicheInstrument(
                    instrument = instrument,
                    etat = etats[instrument.adresse],
                    onModifier = viewModel::modifier,
                    onOublier = { viewModel.oublier(instrument.adresse) },
                    onRetour = { vue = VueInstruments.ACCUEIL },
                )
            }
        }

        VueInstruments.DIRECT -> EcranMesureDirect(
            mesure = mesure,
            instruments = instruments,
            onFluide = viewModel::choisirFluide,
            onMode = viewModel::choisirMode,
            onSources = { vue = VueInstruments.SOURCES },
            onEnregistrer = { enregistrer = true },
            onRetour = { vue = VueInstruments.ACCUEIL },
        )

        VueInstruments.SOURCES -> EcranSources(
            mesure = mesure,
            instruments = instruments,
            candidates = viewModel::candidates,
            onChoisir = viewModel::choisirSource,
            onRetour = { vue = VueInstruments.DIRECT },
        )

        VueInstruments.PRESSION -> {
            val actuelle = mesure.valeurs[Poste.HP] ?: mesure.valeurs[Poste.BP]
            val temperature = instruments.firstOrNull { it.role == Role.AMBIANCE || it.role == Role.EXTERIEUR }
                ?.let { i -> etats[i.adresse]?.lecture?.let { it.valeur(Grandeur.TEMPERATURE_AIR) ?: it.valeur(Grandeur.TEMPERATURE) } }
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
                onRetour = { vue = VueInstruments.ACCUEIL },
            )
        }

        VueInstruments.VIDE -> {
            val actuel = instruments.firstNotNullOfOrNull { etats[it.adresse]?.lecture?.valeur(Grandeur.VIDE) }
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
                onRetour = { vue = VueInstruments.ACCUEIL },
            )
        }
    }

    if (enregistrer) {
        DialogueDestination(
            titre = "Enregistrer le relevé dans…",
            destinations = destinations,
            onChoisir = { viewModel.enregistrerReleve(it); enregistrer = false },
            onFermer = { enregistrer = false },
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
