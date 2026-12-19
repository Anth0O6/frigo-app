package com.frigopro.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SchemaSombre = darkColorScheme(
    primary = BleuNuit,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF13305E),
    onPrimaryContainer = BleuNuitClair,
    secondary = Ardoise400,
    onSecondary = Ardoise900,
    secondaryContainer = Ardoise750,
    onSecondaryContainer = Ardoise100,
    tertiary = AccentNuit,
    onTertiary = Color(0xFF2A1500),
    tertiaryContainer = Color(0xFF3A2410),
    onTertiaryContainer = Color(0xFFFFC58A),
    background = FondSombre,
    onBackground = Ardoise100,
    surface = FondSombre,
    onSurface = Ardoise100,
    surfaceVariant = Ardoise800,
    onSurfaceVariant = Ardoise400,
    surfaceContainerLowest = Ardoise950,
    surfaceContainerLow = Ardoise850,
    surfaceContainer = Ardoise800,
    surfaceContainerHigh = Ardoise750,
    surfaceContainerHighest = Ardoise700,
    inverseSurface = Ardoise100,
    inverseOnSurface = Ardoise900,
    inversePrimary = BleuPrincipal,
    outline = Ardoise700,
    outlineVariant = Ardoise750,
    error = ErreurNuit,
    onError = Color.White,
    errorContainer = Color(0xFF4A1518),
    onErrorContainer = Color(0xFFFFB4B4),
    scrim = Color.Black,
)

private val SchemaClair = lightColorScheme(
    primary = BleuPrincipal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0ECFF),
    onPrimaryContainer = Color(0xFF0A3E8F),
    secondary = Ardoise600,
    onSecondary = Color.White,
    secondaryContainer = Ardoise100,
    onSecondaryContainer = Ardoise900,
    tertiary = AccentJour,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF7C2D12),
    background = FondClair,
    onBackground = Ardoise900,
    surface = FondClair,
    onSurface = Ardoise900,
    surfaceVariant = Ardoise100,
    onSurfaceVariant = Ardoise600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Ardoise50,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Ardoise100,
    surfaceContainerHighest = Ardoise200,
    inverseSurface = Ardoise800,
    inverseOnSurface = Ardoise100,
    inversePrimary = BleuNuitClair,
    outline = Ardoise300,
    outlineVariant = Ardoise200,
    error = ErreurJour,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    scrim = Color.Black,
)

/**
 * Les teintes de signal, et rien d'autre en couleur sur un écran.
 *
 * Elles vivent dans le thème et non dans les écrans parce qu'elles changent
 * avec le mode clair : les teintes vives de la charte ne passent aucun seuil
 * de contraste sur blanc, et une pastille illisible ne signale plus rien.
 */
class Statuts(
    val urgence: Color,
    val planifie: Color,
    val aValider: Color,
    val devis: Color,
    val termine: Color,
    /** L'action, et le lien. */
    val action: Color,
    /** L'action, posée en texte sur un fond déjà teinté. */
    val actionClaire: Color,
    /** L'accent chaud : ce qui est à relancer. */
    val relance: Color,
    /** Le trait d'une zone à remplir. */
    val pointille: Color,
)

private val StatutsSombres = Statuts(
    urgence = ErreurNuit,
    planifie = BleuNuit,
    aValider = AvertissementNuit,
    devis = CielNuit,
    termine = SuccesNuit,
    action = BleuNuit,
    actionClaire = BleuNuitClair,
    relance = AccentNuit,
    pointille = Ardoise600,
)

private val StatutsClairs = Statuts(
    urgence = ErreurJour,
    planifie = BleuPrincipal,
    aValider = AvertissementJour,
    devis = CielJour,
    termine = SuccesJour,
    action = BleuPrincipal,
    actionClaire = Color(0xFF0A58CA),
    relance = AccentJour,
    pointille = Ardoise300,
)

/** Les couleurs de statut en vigueur. Voir [Statuts]. */
val LocalStatuts = staticCompositionLocalOf { StatutsClairs }

/**
 * Coins arrondis : modérés et cohérents, du champ à la feuille.
 *
 * Une seule échelle pour toute l'application — 8 dp pour ce qui se pose sur
 * une carte, 12 pour un bouton ou un champ, 14 pour une carte, 20 pour une
 * feuille ou une boîte de dialogue. Les puces et pastilles de statut sont,
 * elles, en pilule ([FormePilule]) : c'est ce qui les distingue d'un bouton.
 */
private val Formes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/** La forme d'une puce de statut et d'une pastille de bascule. */
val FormePilule = RoundedCornerShape(percent = 50)

/**
 * Hauteur des cibles tactiles, et ce que le **mode gants** en fait.
 *
 * Un frigoriste travaille ganté, souvent d'une seule main, parfois sur une
 * échelle. Les 48 dp de Material sont un minimum pensé pour un pouce nu :
 * la maquette pose 56 dp, et le mode gants monte à 68 dp pour les commandes
 * qui décident de quelque chose.
 */
class Cibles(
    /** Bouton principal, ligne de liste que l'on touche. */
    val action: Dp,
    /** Bouton carré d'une barre : appeler, itinéraire, retour. */
    val carre: Dp,
    /**
     * Case à cocher de la checklist.
     *
     * Elle grandit aussi avec les gants : c'est l'une des commandes qu'on touche
     * le plus souvent sur un toit, et la seule dont l'oubli se lit plus tard sur
     * un document réglementaire.
     */
    val case: Dp,
    /**
     * Hauteur d'une pastille de bascule (`RangeePastilles`).
     *
     * Elle a rejoint les cibles quand la bascule est devenue le **contrôle de
     * navigation** de trois onglets — Planning, Factures, Atelier : une pastille
     * de 38 points qu'on rate avec un gant fait rester sur la mauvaise vue, et
     * c'est précisément le geste qu'on fait sans regarder.
     */
    val pastille: Dp,
)

private val CiblesNormales = Cibles(action = 56.dp, carre = 52.dp, case = 26.dp, pastille = 40.dp)

private val CiblesGantees = Cibles(action = 68.dp, carre = 64.dp, case = 34.dp, pastille = 52.dp)

/** Les cibles tactiles en vigueur. */
val LocalCibles = staticCompositionLocalOf { CiblesNormales }

/**
 * Thème de l'application, clair ou sombre, fidèle à la charte de la refonte.
 *
 * Les couleurs dynamiques (Material You) restent écartées à dessein. Sur un
 * écran où le rouge veut dire « urgence » et le vert « fait », laisser le fond
 * d'écran du téléphone les redistribuer reviendrait à effacer une information.
 *
 * @param sombre `null` pour suivre le réglage du système, sinon le choix
 *   explicite du technicien — l'interrupteur « Thème sombre » des Réglages.
 * @param modeGants agrandit les cibles tactiles.
 */
@Composable
fun FrigoProTheme(
    sombre: Boolean? = null,
    modeGants: Boolean = false,
    content: @Composable () -> Unit,
) {
    val enSombre = sombre ?: isSystemInDarkTheme()
    val schema = if (enSombre) SchemaSombre else SchemaClair

    // Les barres système empruntent le fond de l'application, et leurs icônes
    // doivent virer au clair sur fond sombre — sans quoi l'heure disparaît.
    val vue = LocalView.current
    if (!vue.isInEditMode) {
        val contexte = LocalContext.current
        SideEffect {
            val fenetre = (contexte as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(fenetre, vue).apply {
                isAppearanceLightStatusBars = !enSombre
                isAppearanceLightNavigationBars = !enSombre
            }
        }
    }

    CompositionLocalProvider(
        LocalCibles provides if (modeGants) CiblesGantees else CiblesNormales,
        LocalStatuts provides if (enSombre) StatutsSombres else StatutsClairs,
    ) {
        MaterialTheme(
            colorScheme = schema,
            typography = Typography,
            shapes = Formes,
            content = content,
        )
    }
}
