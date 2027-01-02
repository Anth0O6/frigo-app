package com.frigopro.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frigopro.app.ui.composants.IntituleSection
import com.frigopro.app.ui.theme.LocalCibles

/**
 * Les raccourcis de l'accueil : six destinations, et les outils de calcul qu'on
 * ouvre le plus.
 *
 * Ce ne sont pas des destinations nouvelles — chacune mène là où mène déjà la
 * barre du bas, ou un outil de l'Atelier —, mais les outils frigorifiques
 * étaient à trois touchers (Atelier, Outils, l'outil) et c'est la réglette qu'on
 * ouvre manomètres en main. Ils viennent **après** ce qui demande une action
 * (la carte du moment, la journée, « À traiter ») : l'accueil répond d'abord à
 * « et maintenant ? », et un raccourci n'est pas une réponse.
 *
 * Chaque geste passe par la coquille, comme le reste de l'accueil : le
 * `ViewModel` partagé de l'onglet visé reçoit ce qu'il faut ouvrir, puis
 * l'onglet change.
 */
class AccesRapides(
    val onClients: () -> Unit = {},
    val onPlanning: () -> Unit = {},
    val onDevis: () -> Unit = {},
    val onFactures: () -> Unit = {},
    val onMagasin: () -> Unit = {},
    val onMesures: () -> Unit = {},
    val onOutil: (Outil) -> Unit = {},
)

/** Les outils proposés en tête de l'accueil, dans l'ordre où on les ouvre. */
private val OutilsRapides = listOf(Outil.REGLETTE, Outil.CONVERTISSEUR, Outil.BILAN, Outil.FICHE_FLUIDE)

/** Le libellé court d'un outil, sous sa tuile : quatre tuiles sur la largeur. */
private fun Outil.court(): String = when (this) {
    Outil.REGLETTE -> "P / T"
    Outil.DAIKIN -> "Daikin"
    Outil.CONVERTISSEUR -> "Conversion"
    Outil.BILAN -> "Puissance"
    Outil.FGAS -> "F-Gas"
    Outil.FICHE_FLUIDE -> "Fluides"
    Outil.SUBSTITUTION -> "Substitution"
    Outil.CHAMP_MAGNETIQUE -> "Champ magn."
}

@Composable
internal fun BlocAccesRapides(actions: AccesRapides, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IntituleSection(texte = "Accès rapides")
        val destinations = listOf(
            Triple("Clients", Icons.Filled.Contacts, actions.onClients),
            Triple("Planning", Icons.Filled.DateRange, actions.onPlanning),
            Triple("Devis", Icons.Filled.Description, actions.onDevis),
            Triple("Factures", Icons.Filled.RequestQuote, actions.onFactures),
            Triple("Magasin", Icons.Filled.Inventory2, actions.onMagasin),
            Triple("Mesures", Icons.Filled.Speed, actions.onMesures),
        )
        destinations.chunked(3).forEach { rangee ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rangee.forEach { (libelle, icone, geste) ->
                    TuileRaccourci(libelle, icone, geste, Modifier.weight(1f))
                }
            }
        }
        IntituleSection(texte = "Outils frigorifiques", modifier = Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutilsRapides.forEach { outil ->
                TuileRaccourci(outil.court(), outil.icone, { actions.onOutil(outil) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TuileRaccourci(
    libelle: String,
    icone: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.heightIn(min = LocalCibles.current.action + 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = libelle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
