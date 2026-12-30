package com.frigopro.app.ui.instruments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.instruments.Corrections
import com.frigopro.app.data.instruments.EtatInstrument
import com.frigopro.app.data.instruments.EtatLiaison
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.InstrumentConnu
import com.frigopro.app.data.instruments.Mesure
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.ChampChiffre
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit

/** Un décalage arrondi à la dernière décimale réglable, sans traîne binaire. */
internal fun arrondirDecalage(valeur: Double, grandeur: Grandeur): Double {
    val parUnite = if (Corrections.cran(grandeur) < 0.1) 100.0 else 10.0
    return Math.round(valeur * parUnite) / parUnite
}

/** Le compte rendu d'une remise à zéro : ce qui est fait, et ce qui n'était pas à l'air libre. */
internal fun messageZero(faits: Int, refusees: List<Mesure>): String {
    val fait = when (faits) {
        0 -> null
        1 -> "Capteur remis à zéro."
        else -> "$faits capteurs remis à zéro."
    }
    val refus = refusees.takeIf { it.isNotEmpty() }?.joinToString(", ") {
        "${it.grandeur.libelle.lowercase()} à ${texteValeur(it.valeur, it.grandeur.decimales)} ${it.grandeur.unite}"
    }?.let { "Pas de zéro sur : $it. Ouvrez le capteur à l'air libre." }
    return listOfNotNull(fait, refus).joinToString(" ").ifEmpty { "Aucune pression reçue : rien n'a été remis à zéro." }
}

/** Régler la justesse d'un instrument : le zéro des pressions, le décalage de chaque mesure. */
@Composable
internal fun SectionCorrections(
    instrument: InstrumentConnu,
    etat: EtatInstrument?,
    onDecaler: (Grandeur, Double) -> Unit,
    onZero: () -> Unit,
) {
    val connecte = etat?.liaison == EtatLiaison.CONNECTE
    val brute = etat?.brute
    // Un décalage posé reste réglable sonde éteinte : on doit pouvoir le retirer.
    val grandeurs = Grandeur.entries.filter {
        Corrections.corrigeable(it) && (brute?.valeur(it) != null || it in instrument.decalages)
    }
    if (grandeurs.isEmpty()) return
    var reglee by remember { mutableStateOf<Grandeur?>(null) }
    var zero by remember { mutableStateOf(false) }

    Section(intitule = "Zéro et décalage") {
        if (connecte && brute != null && Corrections.pressions(brute).isNotEmpty()) {
            BoutonContour(texte = "Remettre les pressions à zéro", onClick = { zero = true }, modifier = Modifier.fillMaxWidth())
        }
        grandeurs.forEach { g ->
            val decalage = instrument.decalages[g]
            Carte(onClick = { reglee = g }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.libelle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (decalage == null) {
                                "Aucun décalage"
                            } else {
                                "Décalage ${texteSigne(decalage, decimales(g))} ${g.unite}" +
                                    (brute?.valeur(g)?.let { " · la sonde lit ${texteValeur(it, decimales(g))}" } ?: "")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("Régler", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text(
            "Le réglage vaut dans FrigoPro et reste en mémoire ; l'écran de l'instrument ne change pas. " +
                "Si vous refaites le zéro sur l'instrument lui-même, refaites-le aussi ici.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (zero) {
        DialogueZero(listOf(instrument to etat), onConfirmer = { zero = false; onZero() }, onFermer = { zero = false })
    }
    reglee?.let { g ->
        DialogueDecalage(
            grandeur = g,
            brute = brute?.valeur(g).takeIf { connecte },
            decalageInitial = instrument.decalages[g] ?: 0.0,
            onValider = { onDecaler(g, it); reglee = null },
            onFermer = { reglee = null },
        )
    }
}

private fun decimales(g: Grandeur) = if (Corrections.cran(g) < 0.1) 2 else 1

/** Confirmer un zéro, en montrant ce que lit chaque capteur au moment de le faire. */
@Composable
internal fun DialogueZero(
    capteurs: List<Pair<InstrumentConnu, EtatInstrument?>>,
    onConfirmer: () -> Unit,
    onFermer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Remettre les pressions à zéro ?") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Débranchez les flexibles, ou ouvrez-les à l'air libre, et attendez que la valeur se stabilise.")
                capteurs.forEach { (instrument, etat) ->
                    if (capteurs.size > 1) Text(instrument.nom, style = MaterialTheme.typography.labelLarge)
                    etat?.lectureUtile?.let(Corrections::pressions).orEmpty().forEach {
                        LigneValeur(it.grandeur.libelle, texteValeur(it.valeur, it.grandeur.decimales), it.grandeur.unite)
                    }
                }
                Text(
                    "Un capteur qui lit plus de ${texteValeur(Corrections.limiteZero(Grandeur.PRESSION))} bar ne sera pas remis à zéro : il est encore sous pression.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirmer) { Text("Remettre à zéro") } },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/**
 * Décaler une mesure, de deux façons : par crans, ou en donnant la valeur juste.
 *
 * La seconde est le geste réel — la sonde dans la glace fondante, ou à côté d'un
 * thermomètre de confiance — et elle évite de se tromper de signe.
 */
@Composable
internal fun DialogueDecalage(
    grandeur: Grandeur,
    /** Ce que lit la sonde, sans décalage ; `null` si elle ne répond pas. */
    brute: Double?,
    decalageInitial: Double,
    onValider: (Double) -> Unit,
    onFermer: () -> Unit,
) {
    var decalage by remember { mutableDoubleStateOf(decalageInitial) }
    var reference by remember { mutableStateOf<Double?>(null) }
    val decimales = decimales(grandeur)
    val cran = Corrections.cran(grandeur)
    fun bouger(de: Double) {
        decalage = arrondirDecalage(decalage + de, grandeur)
        reference = null
    }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Décaler : ${grandeur.libelle.lowercase()}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Décalage", style = MaterialTheme.typography.labelLarge)
                Text("${texteSigne(decalage, decimales)} ${grandeur.unite}", style = StyleChiffre)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-10 * cran, -cran, cran, 10 * cran).forEach { pas ->
                        BoutonContour(texte = texteSigne(pas, decimales), onClick = { bouger(pas) }, modifier = Modifier.weight(1f))
                    }
                }
                if (brute != null) {
                    ChampChiffre(
                        libelle = "Ou la valeur juste",
                        valeur = reference,
                        unite = grandeur.unite,
                        onValeur = { v ->
                            reference = v
                            if (v != null) decalage = arrondirDecalage(v - brute, grandeur)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LigneValeur("La sonde lit", texteValeur(brute, decimales), grandeur.unite)
                    LigneValeur("FrigoPro affichera", texteValeur(brute + decalage, decimales), grandeur.unite)
                } else {
                    Text(
                        "La sonde ne répond pas : connectez-la pour donner la valeur juste.",
                        style = StyleChiffrePetit,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (kotlin.math.abs(decalage) > 50 * cran) {
                    Encart(
                        texte = "Un tel écart vient plus souvent d'une sonde mal posée ou abîmée que d'une dérive.",
                        alerte = true,
                        icone = Icons.Filled.Warning,
                    )
                }
                if (decalageInitial != 0.0) {
                    TextButton(onClick = { onValider(0.0) }) { Text("Retirer le décalage") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onValider(decalage) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}
