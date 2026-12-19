package com.frigopro.app.ui.composants

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frigopro.app.R
import com.frigopro.app.ui.theme.LocalCibles

/**
 * Le logo FrigoPro, **tel qu'il est** : l'emblème d'origine posé sur le fond de
 * l'icône de lanceur.
 *
 * Rien n'est redessiné — ni le flocon, ni la flamme, ni l'anneau. Les deux
 * couches sont celles que `design/genere-icones.py` tire du logo source
 * (`drawable/ic_launcher_background.xml` et `logo_demarrage.png`), si bien que
 * la tuile de l'en-tête et l'icône du téléphone sont la même image.
 */
@Composable
fun LogoFrigoPro(modifier: Modifier = Modifier, taille: Dp = 36.dp) {
    Box(
        modifier = modifier
            .size(taille)
            .clip(RoundedCornerShape(taille * 0.26f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.logo_demarrage),
            contentDescription = "FrigoPro",
            modifier = Modifier
                .fillMaxSize()
                .padding(taille * 0.10f),
        )
    }
}

/**
 * La barre de marque, en tête de chaque onglet : le logo, le nom, le métier,
 * et la roue des Réglages.
 *
 * Elle est posée **une fois, par la coquille**, et non par chaque écran : six
 * copies du même en-tête auraient divergé au premier ajustement. La roue y a
 * rejoint le logo — elle n'était qu'en tête d'« Aujourd'hui », si bien que les
 * Réglages ne s'ouvraient que depuis un onglet sur six.
 */
@Composable
fun BarreMarque(
    onReglages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = MargeEcran, end = MargeEcran - 8.dp, top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoFrigoPro(taille = 34.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "FrigoPro",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "Froid · Climatisation · PAC",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onReglages,
            modifier = Modifier.size(LocalCibles.current.carre),
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Réglages",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
