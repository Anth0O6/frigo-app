package com.frigopro.app.ui.instruments

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.instruments.Anomalie
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.Lecture
import com.frigopro.app.ui.Nombres
import com.frigopro.app.ui.composants.BoutonCarre
import com.frigopro.app.ui.composants.MargeEcran
import com.frigopro.app.ui.theme.Avertissement
import com.frigopro.app.ui.theme.BleuSecondaire
import com.frigopro.app.ui.theme.Succes
import kotlin.math.log10

/**
 * Les couleurs qu'on donne aux sondes, dans l'ordre où on les propose.
 *
 * Le rouge n'y est pas : il dit l'urgence partout ailleurs dans l'application, et
 * une sonde rouge ferait croire à une alerte.
 */
val CouleursSondes: List<Color> = listOf(
    Succes,
    Avertissement,
    BleuSecondaire,
    Color(0xFF6EE7A0),
    Color(0xFFFF8AC8),
    Color(0xFF94A3B8),
)

fun couleurSonde(indice: Int): Color = CouleursSondes[Math.floorMod(indice, CouleursSondes.size)]

/** Le cadre commun des écrans d'instruments : un retour, un titre, le contenu défilant. */
@Composable
internal fun CadreInstruments(
    titre: String,
    /** `null` à la racine de l'onglet Mesures : il n'y a rien derrière où revenir. */
    onRetour: (() -> Unit)?,
    modifier: Modifier = Modifier,
    sousTitre: String? = null,
    bas: (@Composable () -> Unit)? = null,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MargeEcran, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onRetour != null) {
                    BoutonCarre(icone = Icons.AutoMirrored.Filled.ArrowBack, description = "Revenir", onClick = onRetour)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = titre, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    if (sousTitre != null) {
                        Text(
                            text = sousTitre,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        bottomBar = { bas?.invoke() },
    ) { marges ->
        Column(
            modifier = Modifier
                .padding(marges)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MargeEcran, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = contenu,
        )
    }
}

/** La pastille de couleur d'une sonde. */
@Composable
internal fun PastilleSonde(couleur: Color, modifier: Modifier = Modifier, taille: Dp = 12.dp) {
    Box(modifier = modifier.size(taille).background(couleur, CircleShape))
}

/** Une couleur à choisir, entourée quand elle est retenue. */
@Composable
internal fun ChoixCouleur(retenue: Int, onChoisir: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CouleursSondes.forEachIndexed { i, c ->
            val choisie = i == retenue
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .border(if (choisie) 2.dp else 0.dp, if (choisie) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .background(c, CircleShape)
                    .clickable { onChoisir(i) },
            )
        }
    }
}

/** Une valeur à l'écran, ou ce qui la remplace : « — », « OL », « Abs. ». */
internal fun texteGrandeur(lecture: Lecture?, grandeur: Grandeur): String {
    val v = lecture?.valeur(grandeur)
    if (v != null) return Nombres.enTexte(v, grandeur.decimales)
    return when (lecture?.anomalies?.get(grandeur)) {
        null -> "—"
        Anomalie.ABSENTE -> "Abs."
        else -> lecture.anomalies.getValue(grandeur).libelle
    }
}

internal fun texteValeur(v: Double?, decimales: Int = 1): String = v?.let { Nombres.enTexte(it, decimales) } ?: "—"

/** Un écart signé, comme il se dit : « +0,04 », « −0,12 ». */
internal fun texteSigne(v: Double, decimales: Int = 2): String =
    (if (v > 0) "+" else if (v < 0) "−" else "") + Nombres.enTexte(kotlin.math.abs(v), decimales)

/** Une durée en minutes et secondes : « 12 min 05 s », « 45 s ». */
internal fun texteDuree(secondes: Double): String {
    val s = secondes.toInt().coerceAtLeast(0)
    return when {
        s >= 3600 -> "${s / 3600} h ${"%02d".format((s % 3600) / 60)}"
        s >= 60 -> "${s / 60} min ${"%02d".format(s % 60)} s"
        else -> "$s s"
    }
}

/** Une ligne de référence sur une courbe : objectif, limite, pression de départ. */
data class Repere(val valeur: Double, val couleur: Color)

/**
 * Une courbe, sans bibliothèque : deux séries au plus, des repères en pointillé,
 * et une échelle logarithmique pour le vide — qui descend de 20 000 à 300 µm, et
 * dont la fin, la seule qui compte, serait écrasée sur une échelle linéaire.
 */
@Composable
internal fun Courbe(
    series: List<Pair<List<Pair<Double, Double>>, Color>>,
    modifier: Modifier = Modifier,
    logarithmique: Boolean = false,
    reperes: List<Repere> = emptyList(),
    hauteur: Dp = 150.dp,
) {
    val filet = MaterialTheme.colorScheme.outline
    Canvas(modifier = modifier.fillMaxWidth().height(hauteur)) {
        val points = series.flatMap { it.first }
        if (points.isEmpty()) return@Canvas
        fun y(v: Double) = if (logarithmique) log10(v.coerceAtLeast(1.0)) else v
        val valeurs = points.map { y(it.second) } + reperes.map { y(it.valeur) }
        var bas = valeurs.min()
        var haut = valeurs.max()
        if (haut - bas < 1e-6) { bas -= 1; haut += 1 }
        val marge = (haut - bas) * 0.08
        bas -= marge; haut += marge
        val debutX = points.minOf { it.first }
        val finX = points.maxOf { it.first }.let { if (it - debutX < 1) debutX + 1 else it }
        fun px(x: Double) = ((x - debutX) / (finX - debutX) * size.width).toFloat()
        fun py(v: Double) = ((1 - (y(v) - bas) / (haut - bas)) * size.height).toFloat()

        for (i in 0..3) {
            val yy = size.height * i / 3f
            drawLine(filet.copy(alpha = 0.35f), Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1f)
        }
        reperes.forEach { r ->
            drawLine(
                r.couleur.copy(alpha = 0.8f), Offset(0f, py(r.valeur)), Offset(size.width, py(r.valeur)),
                strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
        series.forEach { (serie, couleur) ->
            if (serie.size < 2) return@forEach
            val chemin = Path()
            serie.forEachIndexed { i, (x, v) -> if (i == 0) chemin.moveTo(px(x), py(v)) else chemin.lineTo(px(x), py(v)) }
            drawPath(chemin, couleur, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}

/** Le choix d'une intervention du jour, pour y joindre un relevé ou un essai. */
@Composable
internal fun DialogueDestination(
    titre: String,
    destinations: List<Destination>,
    onChoisir: (Destination) -> Unit,
    onFermer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(titre) },
        text = {
            if (destinations.isEmpty()) {
                Text(
                    "Aucune intervention aujourd'hui. Créez-la dans l'onglet Planning, puis revenez ici.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    destinations.forEach { d ->
                        Text(
                            text = d.libelle,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChoisir(d) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** Une puce qui se touche : le choix d'un rôle, d'une source. */
internal fun Modifier.cliquable(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
