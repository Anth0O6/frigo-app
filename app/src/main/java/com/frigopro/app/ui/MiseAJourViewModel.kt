package com.frigopro.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.frigopro.app.BuildConfig
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.data.RaisonMiseAJour
import com.frigopro.app.data.ResultatVerification
import com.frigopro.app.data.SourceMiseAJour
import com.frigopro.app.data.VersionPubliee
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Où en est la mise à jour. */
sealed interface EtatMiseAJour {
    /** Rien de demandé encore. */
    data object Inactif : EtatMiseAJour
    data object Recherche : EtatMiseAJour
    data class AJour(val numeroPublie: Int) : EtatMiseAJour
    data class Disponible(val version: VersionPubliee) : EtatMiseAJour
    data class Telechargement(val version: VersionPubliee, val recus: Long, val total: Long) : EtatMiseAJour {
        /** Entre 0 et 1, `null` quand la taille n'est pas connue. */
        val fraction: Float? get() = if (total > 0) (recus.toFloat() / total).coerceIn(0f, 1f) else null
    }

    data class Prete(val version: VersionPubliee, val apk: File) : EtatMiseAJour
    data class Echec(val raison: RaisonMiseAJour, val version: VersionPubliee? = null) : EtatMiseAJour
}

/**
 * La mise à jour depuis l'application : chercher, télécharger, remettre à
 * l'installateur.
 *
 * **Une seule instance pour la coquille et la page des Réglages** — `viewModel()`
 * en rend une par classe —, si bien qu'un téléchargement lancé depuis la boîte
 * du démarrage se poursuit sous les yeux sur la page, et inversement.
 *
 * L'installation elle-même n'est pas ici : elle ouvre une activité du système,
 * ce que l'écran fait (voir `SectionMiseAJour`). Le ViewModel s'arrête à
 * « l'APK est prête », ce qui le laisse éprouvable sans téléphone.
 */
class MiseAJourViewModel(
    private val source: SourceMiseAJour,
    /** Le build installé : `BuildConfig.VERSION_CODE`, qui est le numéro de run de la CI. */
    val installe: Int,
    /** Où écrire l'APK d'un numéro donné. */
    private val fichierPour: (Int) -> File,
    /**
     * Chercher seul au lancement. Faux sur une build locale : elle n'est pas
     * signée par la clé de la CI, et Android refuserait de poser la Release
     * par-dessus — la proposer ferait échouer l'installation à coup sûr.
     */
    private val chercherAuLancement: Boolean,
) : ViewModel() {

    private val _etat = MutableStateFlow<EtatMiseAJour>(EtatMiseAJour.Inactif)
    val etat: StateFlow<EtatMiseAJour> = _etat.asStateFlow()

    private val _proposee = MutableStateFlow<VersionPubliee?>(null)

    /**
     * La version à proposer dans la boîte du démarrage, `null` une fois la
     * boîte refermée. Une seule fois par lancement : redemander à chaque retour
     * sur l'application ferait couper la question, comme une notification qui
     * revient trop souvent.
     */
    val proposee: StateFlow<VersionPubliee?> = _proposee.asStateFlow()

    private var lancementFait = false
    private var travail: Job? = null

    /** Appelé par la coquille au démarrage ; ne fait rien la seconde fois. */
    fun onLancement() {
        if (lancementFait || !chercherAuLancement) return
        lancementFait = true
        chercher(proposer = true)
    }

    fun onVerifier() {
        if (_etat.value is EtatMiseAJour.Telechargement || _etat.value is EtatMiseAJour.Recherche) return
        chercher(proposer = false)
    }

    private fun chercher(proposer: Boolean) {
        travail = viewModelScope.launch {
            _etat.value = EtatMiseAJour.Recherche
            val resultat = source.verifier(installe)
            _etat.value = when (resultat) {
                is ResultatVerification.Disponible ->
                    dejaTelechargee(resultat.version) ?: EtatMiseAJour.Disponible(resultat.version)

                is ResultatVerification.AJour -> EtatMiseAJour.AJour(resultat.numeroPublie)
                // Au lancement, un échec ne se dit pas : l'utilisateur n'a rien
                // demandé, et il est peut-être au fond d'une chambre froide.
                is ResultatVerification.Echec ->
                    if (proposer) EtatMiseAJour.Inactif else EtatMiseAJour.Echec(resultat.raison)
            }
            // Proposée **après** que l'état la porte : « Mettre à jour » dans la
            // boîte télécharge ce que l'état désigne.
            if (proposer && resultat is ResultatVerification.Disponible) _proposee.value = resultat.version
        }
    }

    /** Une APK de cette version déjà écrite : inutile de la retélécharger. */
    private fun dejaTelechargee(version: VersionPubliee): EtatMiseAJour.Prete? {
        val apk = fichierPour(version.numero)
        val complete = apk.exists() && (version.tailleOctets <= 0 || apk.length() == version.tailleOctets)
        return if (complete) EtatMiseAJour.Prete(version, apk) else null
    }

    /** La boîte du démarrage est refermée, quel que soit le choix. */
    fun onProposeeVue() {
        _proposee.value = null
    }

    fun onTelecharger() {
        val version = when (val e = _etat.value) {
            is EtatMiseAJour.Disponible -> e.version
            is EtatMiseAJour.Echec -> e.version
            else -> null
        } ?: return
        dejaTelechargee(version)?.let { _etat.value = it; return }
        travail = viewModelScope.launch {
            _etat.value = EtatMiseAJour.Telechargement(version, 0, version.tailleOctets)
            val apk = fichierPour(version.numero)
            val raison = source.telecharger(version, apk) { recus, total ->
                _etat.value = EtatMiseAJour.Telechargement(version, recus, total)
            }
            _etat.value = if (raison == null) {
                EtatMiseAJour.Prete(version, apk)
            } else {
                EtatMiseAJour.Echec(raison, version)
            }
        }
    }

    /** Arrêter un téléchargement en cours : on revient à « disponible ». */
    fun onAnnuler() {
        val e = _etat.value as? EtatMiseAJour.Telechargement ?: return
        travail?.cancel()
        _etat.value = EtatMiseAJour.Disponible(e.version)
    }

    companion object {

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                val conteneur = (application as FrigoProApplication).conteneur
                val installation = conteneur.installationApk
                // Les APK d'une version déjà posée ne servent plus à rien.
                runCatching { installation.nettoyer(BuildConfig.VERSION_CODE) }
                MiseAJourViewModel(
                    source = conteneur.miseAJour,
                    installe = BuildConfig.VERSION_CODE,
                    fichierPour = installation::fichier,
                    chercherAuLancement = !BuildConfig.DEBUG && BuildConfig.VERSION_CODE > 1,
                )
            }
        }
    }
}
