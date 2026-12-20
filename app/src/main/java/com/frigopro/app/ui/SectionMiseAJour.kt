package com.frigopro.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frigopro.app.BuildConfig
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.data.MiseAJour
import com.frigopro.app.data.VersionPubliee
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Encart
import java.io.File

/**
 * La page « Mise à jour » des Réglages : la version installée, la dernière
 * publiée, et le geste qui passe de l'une à l'autre sans navigateur.
 *
 * L'installation reste celle du système, et c'est voulu : Android montre
 * « Mettre à jour FrigoPro ? » et c'est l'utilisateur qui confirme. Les
 * données ne bougent pas — l'APK est signée par la même clé, elle se pose
 * par-dessus, exactement comme une mise à jour du Play Store.
 */
@Composable
fun SectionMiseAJour(
    modifier: Modifier = Modifier,
    viewModel: MiseAJourViewModel = viewModel(factory = MiseAJourViewModel.Factory),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val installer = rememberInstallation()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Encart(
            texte = "Version installée : ${BuildConfig.VERSION_NAME}. Chaque version publiée " +
                "s'installe par-dessus celle-ci sans rien effacer : tournées, clients, " +
                "factures et réglages restent en place.",
            icone = Icons.Filled.SystemUpdate,
        )

        when (val e = etat) {
            EtatMiseAJour.Inactif -> BoutonPlein(
                texte = "Rechercher une mise à jour",
                onClick = viewModel::onVerifier,
                modifier = Modifier.fillMaxWidth(),
            )

            EtatMiseAJour.Recherche -> {
                Text(text = "Recherche de la dernière version…", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            is EtatMiseAJour.AJour -> {
                Text(
                    text = "FrigoPro est à jour (dernière version publiée : build ${e.numeroPublie}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                BoutonContour(
                    texte = "Rechercher à nouveau",
                    onClick = viewModel::onVerifier,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is EtatMiseAJour.Disponible -> {
                DescriptionVersion(version = e.version)
                BoutonPlein(
                    texte = "Télécharger (${MiseAJour.taille(e.version.tailleOctets)})",
                    onClick = viewModel::onTelecharger,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Le fichier est lourd : en Wi-Fi de préférence.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is EtatMiseAJour.Telechargement -> {
                DescriptionVersion(version = e.version)
                val fraction = e.fraction
                Text(
                    text = "Téléchargement… " + if (fraction != null) {
                        "${(fraction * 100).toInt()} % (${MiseAJour.taille(e.recus)} sur ${MiseAJour.taille(e.total)})"
                    } else {
                        MiseAJour.taille(e.recus)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                BoutonContour(
                    texte = "Annuler",
                    onClick = viewModel::onAnnuler,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is EtatMiseAJour.Prete -> {
                DescriptionVersion(version = e.version)
                BoutonPlein(
                    texte = "Installer le build ${e.version.numero}",
                    onClick = { installer(e.apk) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Android demande de confirmer la mise à jour. La première fois, il " +
                        "demande aussi d'autoriser FrigoPro à installer des applications : " +
                        "activez-le, revenez, et l'installation reprend d'elle-même.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is EtatMiseAJour.Echec -> {
                Text(
                    text = e.raison.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                BoutonPlein(
                    texte = if (e.version != null) "Reprendre le téléchargement" else "Réessayer",
                    onClick = if (e.version != null) viewModel::onTelecharger else viewModel::onVerifier,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DescriptionVersion(version: VersionPubliee) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Nouvelle version : build ${version.numero}",
            style = MaterialTheme.typography.titleMedium,
        )
        version.publieeLe?.let {
            Text(
                text = "Publiée le ${libelleInstant(it)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * La boîte du démarrage : une version plus récente est publiée. Posée par la
 * coquille, une fois par lancement ; « Mettre à jour » mène à la page, où le
 * téléchargement est déjà parti.
 */
@Composable
fun DialogueMiseAJourDisponible(
    version: VersionPubliee,
    onMettreAJour: () -> Unit,
    onPlusTard: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onPlusTard,
        icon = { androidx.compose.material3.Icon(imageVector = Icons.Filled.SystemUpdate, contentDescription = null) },
        title = { Text(text = "Mise à jour disponible") },
        text = {
            Text(
                text = "Le build ${version.numero} est publié (vous avez le ${BuildConfig.VERSION_CODE}). " +
                    "Il se télécharge depuis l'application (${MiseAJour.taille(version.tailleOctets)}) " +
                    "et s'installe par-dessus, sans rien effacer.",
            )
        },
        confirmButton = { TextButton(onClick = onMettreAJour) { Text(text = "Mettre à jour") } },
        dismissButton = { TextButton(onClick = onPlusTard) { Text(text = "Plus tard") } },
    )
}

/**
 * Remettre une APK à l'installateur, en passant d'abord par l'autorisation
 * d'installer si Android ne l'a pas encore donnée — et reprendre seul au
 * retour, une fois l'autorisation accordée : sans cela, il fallait revenir
 * appuyer sur « Installer » sans que rien ne le dise.
 */
@Composable
private fun rememberInstallation(): (File) -> Unit {
    val contexte = LocalContext.current
    var enAttente by remember { mutableStateOf<File?>(null) }
    val installation = remember(contexte) {
        (contexte.applicationContext as FrigoProApplication).conteneur.installationApk
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val apk = enAttente ?: return@LifecycleEventEffect
        enAttente = null
        if (installation.peutInstaller()) contexte.lancer(installation.installer(apk))
    }

    return { apk ->
        if (installation.peutInstaller()) {
            contexte.lancer(installation.installer(apk))
        } else {
            enAttente = apk
            contexte.lancer(installation.reglageAutorisation())
        }
    }
}

private fun Context.lancer(intention: android.content.Intent) {
    try {
        startActivity(intention)
    } catch (_: ActivityNotFoundException) {
        // Un téléphone sans installateur n'existe pas ; un réglage masqué par
        // une surcouche de constructeur, si. Rien à faire de plus ici.
    }
}
