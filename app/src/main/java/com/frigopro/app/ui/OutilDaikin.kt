package com.frigopro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.DepannageDaikin
import com.frigopro.app.data.LectureSonde
import com.frigopro.app.data.SondeDaikin
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.ChampTexte
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.MargeEcran
import com.frigopro.app.ui.composants.RangeePastilles
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.FrigoProTheme
import com.frigopro.app.ui.theme.LocalStatuts
import com.frigopro.app.ui.theme.StyleChiffrePetit

/**
 * Le défaut F3 d'un split Daikin : quoi tester, et ce que chaque sonde doit lire.
 *
 * La sécurité passe devant, parce qu'on lit cet écran capot ouvert. Viennent
 * ensuite les contrôles dans l'ordre, puis la comparaison d'une sonde, puis la
 * table entière pour qui préfère la lire.
 */
@Composable
fun OutilDaikin() {
    var sonde by rememberSaveable { mutableStateOf(SondeDaikin.GROUPE) }
    var temperature by rememberSaveable { mutableStateOf("") }
    var resistance by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MargeEcran),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Encart(texte = DepannageDaikin.SECURITE, icone = Icons.Filled.Warning, alerte = true)

        Section(intitule = "Défaut F3 : quoi tester, dans l'ordre") {
            Carte {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = DepannageDaikin.SEUILS_F3,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    DepannageDaikin.CONTROLES_F3.forEachIndexed { rang, controle ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "${rang + 1}. ${controle.titre}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = controle.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Section(intitule = "Contrôler une sonde") {
            RangeePastilles(
                options = SondeDaikin.entries,
                retenue = sonde,
                libelle = { it.libelle },
                onChoisir = { sonde = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = sonde.emplacement,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChampTexte(
                libelle = "Température réelle à la sonde (°C)",
                valeur = temperature,
                onValeur = { temperature = it },
                // Le pavé décimal n'a pas toujours de signe moins, et il gèle en janvier.
                clavier = KeyboardType.Text,
            )
            ChampTexte(
                libelle = "Résistance lue, sonde débranchée (kΩ)",
                valeur = resistance,
                onValeur = { resistance = it },
                clavier = KeyboardType.Decimal,
            )
            ResultatSonde(sonde, Nombres.versDecimal(temperature), Nombres.versDecimal(resistance))
        }

        Section(intitule = "Table des sondes, en kΩ") { TableSondes() }

        Encart(texte = DepannageDaikin.REPERES)
        EspaceVertical(24)
    }
}

@Composable
private fun ResultatSonde(sonde: SondeDaikin, temperature: Double?, resistance: Double?) {
    if (temperature == null) return
    val attendue = sonde.resistanceA(temperature)
    val statuts = LocalStatuts.current
    val (texte, couleur) = when {
        attendue == null -> "Hors de la table : pas de valeur à comparer." to
            MaterialTheme.colorScheme.onSurfaceVariant

        resistance == null -> "Attendu : environ ${Nombres.enTexte(attendue)} kΩ." to
            MaterialTheme.colorScheme.onSurface

        else -> when (val lecture = DepannageDaikin.comparer(sonde, temperature, resistance)) {
            LectureSonde.HorsTable -> return
            is LectureSonde.Coherente ->
                "Cohérente : elle lit ${Nombres.enTexte(lecture.lue, decimales = 0)} °C. " +
                    "Attendu : ${Nombres.enTexte(attendue)} kΩ." to statuts.termine

            is LectureSonde.Ecart -> {
                val croit = lecture.lue
                    ?.let { "La carte croit lire ${Nombres.enTexte(it, decimales = 0)} °C. " }
                    ?: if (lecture.tropChaud) {
                        "Très basse : court-circuit possible. "
                    } else {
                        "Très haute : coupure ou mauvais contact possible. "
                    }
                val sens = if (lecture.tropChaud) "trop chaud" else "trop froid"
                "${croit}Elle lit $sens. Attendu : ${Nombres.enTexte(attendue)} kΩ. " +
                    "Vérifiez le contact et la température, puis remplacez-la." to statuts.urgence
            }
        }
    }
    Carte(relief = true) {
        Text(text = texte, style = MaterialTheme.typography.bodyLarge, color = couleur)
    }
}

@Composable
private fun TableSondes() {
    val groupe = SondeDaikin.GROUPE.points.toMap()
    val interieur = SondeDaikin.INTERIEUR.points.toMap()
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LigneTable("°C", "Groupe ext.", "Unité int.")
            (groupe.keys + interieur.keys).sorted().forEach { degres ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LigneTable(
                    "$degres",
                    groupe[degres]?.let { Nombres.enTexte(it) } ?: "—",
                    interieur[degres]?.let { Nombres.enTexte(it) } ?: "—",
                )
            }
        }
    }
}

@Composable
private fun LigneTable(degres: String, groupe: String, interieur: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(text = degres, style = StyleChiffrePetit, modifier = Modifier.weight(0.6f))
        listOf(groupe, interieur).forEach {
            Text(
                text = it,
                style = StyleChiffrePetit,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 2000)
@Composable
private fun ApercuOutilDaikin() {
    FrigoProTheme { OutilDaikin() }
}
