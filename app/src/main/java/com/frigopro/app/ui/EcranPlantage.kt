package com.frigopro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.MargeEcran
import com.frigopro.app.ui.theme.StyleChiffrePetit

/**
 * Ce qu'on montre au lancement qui suit un plantage (voir `RapportPlantage`).
 *
 * L'écran ne touche ni à la base ni au conteneur : si le plantage vient de là,
 * il doit pouvoir s'afficher quand même.
 */
@Composable
fun EcranPlantage(rapport: String, onEnvoyer: () -> Unit, onContinuer: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(MargeEcran),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("FrigoPro s'est fermé", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Voici ce que l'application a noté au moment de se fermer. Envoyez-le à qui la développe : " +
                "il dit exactement où chercher.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Carte(modifier = Modifier.weight(1f)) {
            SelectionContainer {
                Text(
                    rapport,
                    style = StyleChiffrePetit,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoutonContour(texte = "Continuer", onClick = onContinuer, modifier = Modifier.weight(1f))
            BoutonPlein(texte = "Envoyer le rapport", onClick = onEnvoyer, modifier = Modifier.weight(1f))
        }
    }
}
