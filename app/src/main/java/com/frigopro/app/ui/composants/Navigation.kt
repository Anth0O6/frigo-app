package com.frigopro.app.ui.composants

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frigopro.app.ui.theme.FormePilule
import com.frigopro.app.ui.theme.LocalCibles

/**
 * La barre d'onglets du bas : une icône dans sa pastille, et son libellé.
 *
 * Elle remplace la `NavigationBar` de Material, et pour une seule raison : la
 * marge que celle-ci pose entre ses éléments. Six onglets sur un écran de 320
 * points en laissent 53 à chacun, et Material en reprenait huit — « Planning »
 * et « Factures » s'affichaient « Plannin » et « Facture ». Ici chaque onglet
 * prend sa part entière de la largeur, et aucun libellé n'est abrégé.
 *
 * La pastille de l'onglet retenu est celle de la maquette : un bleu très dilué
 * derrière l'icône, l'icône et le libellé en bleu. La hauteur suit le mode
 * gants, comme toute cible : on change d'onglet sans regarder.
 */
@Composable
fun <T> BarreOnglets(
    onglets: List<T>,
    retenu: T,
    libelle: (T) -> String,
    icone: (T) -> ImageVector,
    onChoisir: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .heightIn(min = LocalCibles.current.action + 10.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                onglets.forEach { onglet ->
                    val choisi = onglet == retenu
                    val encre = if (choisi) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .selectable(selected = choisi, role = Role.Tab, onClick = { onChoisir(onglet) })
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(28.dp)
                                .background(
                                    if (choisi) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                    FormePilule,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icone(onglet),
                                contentDescription = null,
                                tint = encre,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = libelle(onglet),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (choisi) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = encre,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
