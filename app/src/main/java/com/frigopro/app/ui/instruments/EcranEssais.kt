package com.frigopro.app.ui.instruments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.instruments.EssaiVide
import com.frigopro.app.data.instruments.ResultatPression
import com.frigopro.app.data.instruments.ResultatRemontee
import com.frigopro.app.ui.Nombres
import com.frigopro.app.ui.composants.BarreActions
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonDiscret
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.ChampChiffre
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.AValider
import com.frigopro.app.ui.theme.BleuClair
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine
import com.frigopro.app.ui.theme.Urgence

/**
 * Le test de pression à l'azote.
 *
 * L'écran juge sur la variation **compensée** — la pression finale ramenée à la
 * température du départ — et le dit. La perte brute reste affichée à côté : c'est
 * elle que voit le manomètre, et un verdict qui la contredirait sans explication
 * ne serait pas cru.
 */
@Composable
internal fun EcranEssaiPression(
    essai: EtatEssaiPression,
    pressionActuelle: Double?,
    temperatureActuelle: Double?,
    onReglage: (seuil: Double?, duree: Int?) -> Unit,
    onDemarrer: () -> Unit,
    onArreter: () -> Unit,
    onReprendre: () -> Unit,
    onJoindre: () -> Unit,
    onPartager: () -> Unit,
    onRetour: () -> Unit,
) {
    val courant = essai.enCoursResultat
    val ecoule = essai.points.lastOrNull()?.secondes ?: 0.0
    CadreInstruments(
        titre = "Test de pression",
        sousTitre = when {
            essai.enCours -> "En cours · ${texteDuree(ecoule)} sur ${essai.dureeMin} min"
            essai.resultat != null -> "Terminé"
            else -> "Azote sec, circuit isolé"
        },
        onRetour = onRetour,
        bas = {
            BarreActions {
                when {
                    essai.enCours -> BoutonPlein(texte = "Arrêter et juger", onClick = onArreter, modifier = Modifier.weight(1f))
                    essai.resultat != null -> {
                        BoutonContour(texte = "Partager", onClick = onPartager, modifier = Modifier.weight(1f))
                        BoutonPlein(texte = "Joindre", onClick = onJoindre, modifier = Modifier.weight(1f))
                    }
                    else -> BoutonPlein(texte = "Démarrer", onClick = onDemarrer, modifier = Modifier.weight(1f), actif = pressionActuelle != null)
                }
            }
        },
    ) {
        Carte(relief = true) {
            Text("PRESSION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(texteValeur(pressionActuelle, 2), style = StyleChiffre.copy(fontSize = StyleChiffre.fontSize * 2f))
                Text("bar", style = StyleChiffrePetit, modifier = Modifier.padding(bottom = 8.dp))
            }
            Text(
                temperatureActuelle?.let { "Tube ${texteValeur(it)} °C · compensation active" }
                    ?: "Pas de sonde de température : la perte brute fera foi",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            courant?.let {
                Text(
                    "Depuis le départ : ${texteSigne(it.perteCompenseeBar)} bar compensés (${texteSigne(it.perteBruteBar)} brut)",
                    style = StyleChiffrePetit,
                )
            }
        }

        if (pressionActuelle == null && !essai.enCours && essai.resultat == null) {
            Encart(texte = "Aucune pression reçue. Connectez le manifold ou un mano depuis l'écran des instruments.", alerte = true)
        }

        if (essai.points.size >= 2) {
            Carte {
                Courbe(
                    series = listOf(essai.points.map { it.secondes / 60 to it.pressionBar } to BleuClair),
                    reperes = listOf(
                        Repere(essai.points.first().pressionBar, MaterialTheme.colorScheme.onSurfaceVariant),
                        Repere(essai.points.first().pressionBar - essai.seuilBar, AValider),
                    ),
                )
                Text("Pointillés : départ, et départ moins le seuil", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        essai.resultat?.let { VerdictPression(it) }

        if (!essai.enCours && essai.resultat == null) {
            Section(intitule = "Réglages") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChampChiffre(libelle = "Seuil de perte", valeur = essai.seuilBar, unite = "bar", onValeur = { onReglage(it, null) }, modifier = Modifier.weight(1f))
                    ChampChiffre(libelle = "Durée", valeur = essai.dureeMin.toDouble(), unite = "min", onValeur = { v -> onReglage(null, v?.toInt()?.coerceIn(1, 24 * 60)) }, modifier = Modifier.weight(1f))
                }
                Encart(
                    texte = "Laissez la pression se stabiliser quelques minutes avant de démarrer : l'azote qui vient d'entrer se réchauffe ou se refroidit au contact du tube.",
                    icone = Icons.Filled.Info,
                )
            }
        }
        if (essai.resultat != null) BoutonDiscret(texte = "Nouveau test", onClick = onReprendre, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun VerdictPression(r: ResultatPression) {
    val couleur = if (r.etanche) Termine else Urgence
    Carte(liseré = couleur, relief = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (r.etanche) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null, tint = couleur)
            Text(if (r.etanche) "Étanche" else "Fuite probable", style = MaterialTheme.typography.titleLarge, color = couleur)
        }
        Text(
            if (r.etanche) {
                "Sur ${r.dureeMinutes} min, la pression ramenée à la température du départ a varié de ${texteSigne(r.perteCompenseeBar)} bar, sous le seuil de ${Nombres.enTexte(r.seuilBar)} bar."
            } else {
                "Sur ${r.dureeMinutes} min, la pression a perdu ${Nombres.enTexte(-r.perteCompenseeBar)} bar une fois la température prise en compte : au-delà du seuil de ${Nombres.enTexte(r.seuilBar)} bar."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        LigneValeur("Départ", texteValeur(r.debut.pressionBar, 2), "bar")
        LigneValeur("Fin", texteValeur(r.fin.pressionBar, 2), "bar")
        LigneValeur("Variation brute", texteSigne(r.perteBruteBar), "bar")
        if (r.temperatureCompensee) {
            LigneValeur("Part de la température (${texteValeur(r.debut.temperatureC)} → ${texteValeur(r.fin.temperatureC)} °C)", texteSigne(r.effetTemperatureBar), "bar")
        }
        LigneValeur("Variation compensée", texteSigne(r.perteCompenseeBar), "bar")
    }
}

/**
 * Le tirage au vide, puis la remontée vannes fermées.
 *
 * Deux temps et deux questions. Pendant le tirage : « où en est-on, et pour
 * combien de temps ? ». Pendant la remontée : « est-ce que ça tient, et sinon
 * est-ce de l'eau ou une fuite ? » — la forme de la courbe répond à la seconde.
 */
@Composable
internal fun EcranEssaiVide(
    essai: EtatEssaiVide,
    videActuel: Double?,
    onReglage: (objectif: Double?, limite: Double?, duree: Int?) -> Unit,
    onDemarrer: () -> Unit,
    onIsoler: () -> Unit,
    onTerminer: () -> Unit,
    onReprendre: () -> Unit,
    onJoindre: () -> Unit,
    onPartager: () -> Unit,
    onRetour: () -> Unit,
) {
    val reste = if (essai.phase == PhaseVide.TIRAGE) EssaiVide.secondesRestantes(essai.tirage, essai.objectifMicrons) else null
    val vitesse = if (essai.phase == PhaseVide.TIRAGE) EssaiVide.vitesse(essai.tirage) else null
    val atteint = videActuel != null && videActuel <= essai.objectifMicrons
    CadreInstruments(
        titre = "Tirage au vide",
        sousTitre = when (essai.phase) {
            PhaseVide.ATTENTE -> "Objectif ${Nombres.enTexte(essai.objectifMicrons, 0)} µm"
            PhaseVide.TIRAGE -> "Tirage · ${texteDuree(essai.tirage.lastOrNull()?.secondes ?: 0.0)}"
            PhaseVide.REMONTEE -> "Remontée · ${texteDuree(essai.remontee.lastOrNull()?.secondes ?: 0.0)} sur ${essai.dureeRemonteeMin} min"
            PhaseVide.TERMINE -> "Terminé"
        },
        onRetour = onRetour,
        bas = {
            BarreActions {
                when (essai.phase) {
                    PhaseVide.ATTENTE -> BoutonPlein(texte = "Démarrer le tirage", onClick = onDemarrer, modifier = Modifier.weight(1f), actif = videActuel != null)
                    PhaseVide.TIRAGE -> BoutonPlein(texte = "Vannes fermées : remontée", onClick = onIsoler, modifier = Modifier.weight(1f), couleur = if (atteint) Termine else MaterialTheme.colorScheme.primary)
                    PhaseVide.REMONTEE -> BoutonPlein(texte = "Juger maintenant", onClick = onTerminer, modifier = Modifier.weight(1f))
                    PhaseVide.TERMINE -> {
                        BoutonContour(texte = "Partager", onClick = onPartager, modifier = Modifier.weight(1f))
                        BoutonPlein(texte = "Joindre", onClick = onJoindre, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
    ) {
        Carte(relief = true) {
            Text("VIDE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    videActuel?.let { Nombres.enTexte(it, 0) } ?: "—",
                    style = StyleChiffre.copy(fontSize = StyleChiffre.fontSize * 2f),
                    color = if (atteint) Termine else MaterialTheme.colorScheme.onSurface,
                )
                Text("µm", style = StyleChiffrePetit, modifier = Modifier.padding(bottom = 8.dp))
            }
            videActuel?.let {
                Text(
                    "${Nombres.enTexte(EssaiVide.enMbar(it), 2)} mbar · ${Nombres.enTexte(EssaiVide.enPa(it), 1)} Pa",
                    style = StyleChiffrePetit,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (essai.phase == PhaseVide.TIRAGE) {
                Text(
                    when {
                        atteint -> "Objectif atteint. Fermez les vannes pour la remontée."
                        reste != null -> "Objectif dans ${texteDuree(reste)} environ"
                        else -> "Estimation dès que la descente est régulière"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (atteint) Termine else MaterialTheme.colorScheme.onSurface,
                )
                vitesse?.let { Text("${texteSigne(it, 0)} µm/min", style = StyleChiffrePetit, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }

        if (videActuel == null && essai.phase == PhaseVide.ATTENTE) {
            Encart(texte = "Aucun vacuomètre ne répond. Connectez-le depuis l'écran des instruments — l'EMG-40V Pro porte le sien.", alerte = true)
        }

        val serieTirage = essai.tirage.map { it.secondes / 60 to it.microns }
        val serieRemontee = essai.remontee.map { it.secondes / 60 to it.microns }
        if (serieTirage.size >= 2 && essai.phase == PhaseVide.TIRAGE) {
            Carte {
                Courbe(series = listOf(serieTirage to BleuClair), logarithmique = true, reperes = listOf(Repere(essai.objectifMicrons, Termine)))
                Text("Échelle logarithmique · pointillé : objectif", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (serieRemontee.size >= 2) {
            Carte {
                Courbe(series = listOf(serieRemontee to AValider), reperes = listOf(Repere(essai.limiteMicrons, Urgence)))
                Text("Remontée vannes fermées · pointillé : limite", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        essai.resultat?.let { VerdictVide(it) }

        if (essai.phase == PhaseVide.ATTENTE) {
            Section(intitule = "Réglages") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChampChiffre(libelle = "Objectif", valeur = essai.objectifMicrons, unite = "µm", onValeur = { onReglage(it, null, null) }, modifier = Modifier.weight(1f))
                    ChampChiffre(libelle = "Limite remontée", valeur = essai.limiteMicrons, unite = "µm", onValeur = { onReglage(null, it, null) }, modifier = Modifier.weight(1f))
                }
                ChampChiffre(libelle = "Durée de la remontée", valeur = essai.dureeRemonteeMin.toDouble(), unite = "min", onValeur = { v -> onReglage(null, null, v?.toInt()?.coerceIn(1, 120)) })
            }
        }
        if (essai.phase == PhaseVide.TERMINE) BoutonDiscret(texte = "Nouveau tirage", onClick = onReprendre, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun VerdictVide(r: ResultatRemontee) {
    val couleur: Color = if (r.tenu) Termine else Urgence
    Carte(liseré = couleur, relief = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (r.tenu) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null, tint = couleur)
            Text(if (r.tenu) "Le vide tient" else "Le vide ne tient pas", style = MaterialTheme.typography.titleLarge, color = couleur)
        }
        Text(r.allure.explication, style = MaterialTheme.typography.bodyMedium)
        Column {
            LigneValeur("Début de remontée", Nombres.enTexte(r.departMicrons, 0), "µm")
            LigneValeur("Après ${r.dureeMinutes} min", Nombres.enTexte(r.finMicrons, 0), "µm")
            LigneValeur("Hausse", "+" + Nombres.enTexte(r.hausseMicrons, 0), "µm")
            LigneValeur("Limite", Nombres.enTexte(r.limiteMicrons, 0), "µm")
        }
    }
}
