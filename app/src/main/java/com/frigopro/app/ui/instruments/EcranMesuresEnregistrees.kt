package com.frigopro.app.ui.instruments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.MesureEnregistree
import com.frigopro.app.data.Meteo
import com.frigopro.app.data.PointSerie
import com.frigopro.app.ui.Nombres
import com.frigopro.app.ui.composants.BarreActions
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonDiscret
import com.frigopro.app.ui.composants.CaseACocher
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.theme.AValider
import com.frigopro.app.ui.theme.BleuClair
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FORMAT_QUAND = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", java.util.Locale.FRENCH)

/**
 * Les mesures gardées, la plus récente d'abord, et ce qui en fait un fichier.
 *
 * Chaque carte se lit en trois lignes, dans l'ordre où on la juge : ce que
 * disait le circuit, ce qu'il faisait dehors, et où c'était. Une mesure sans
 * météo le dit et propose de la rattraper **tant qu'il est temps** — dans
 * l'heure ; passé ce délai, le bouton disparaît plutôt que de promettre une
 * donnée que le service ne rendra pas.
 */
@Composable
internal fun EcranMesuresEnregistrees(
    mesures: List<MesureEnregistree>,
    meteoEnCours: Boolean,
    onReessayer: (String) -> Unit,
    onSupprimer: (String) -> Unit,
    onExporter: (json: Boolean) -> Unit,
    onRetour: () -> Unit,
) {
    var aSupprimer by remember { mutableStateOf<MesureEnregistree?>(null) }
    CadreInstruments(
        titre = "Mesures enregistrées",
        sousTitre = when (mesures.size) {
            0 -> "Pressions, températures et météo extérieure"
            1 -> "1 mesure"
            else -> "${mesures.size} mesures"
        },
        onRetour = onRetour,
        bas = if (mesures.isEmpty()) null else {
            {
                BarreActions {
                    BoutonContour(texte = "Tableur (CSV)", onClick = { onExporter(false) }, modifier = Modifier.weight(1f))
                    BoutonContour(texte = "Pour une IA (JSON)", onClick = { onExporter(true) }, modifier = Modifier.weight(1f))
                }
            }
        },
    ) {
        if (mesures.isEmpty()) {
            Encart(
                texte = "Aucune mesure pour l'instant. Depuis la mesure en direct ou le diagnostic, " +
                    "« Enregistrer la mesure » garde les pressions, les températures, les saturations, " +
                    "et la météo extérieure du lieu à ce moment-là. Tant qu'une sonde est connectée, " +
                    "la mesure s'enregistre aussi toute seule ici.",
                icone = Icons.Filled.Cloud,
            )
        } else {
            Encart(
                texte = "Le fichier JSON dit ses unités et ce qui manque : c'est celui à donner à une IA. " +
                    "Il contient le lieu des mesures — à vous de juger à qui vous l'envoyez.",
            )
        }
        mesures.forEach { m ->
            CarteMesure(
                mesure = m,
                meteoEnCours = meteoEnCours,
                onReessayer = { onReessayer(m.id) },
                onSupprimer = { aSupprimer = m },
            )
        }
    }

    aSupprimer?.let { m ->
        AlertDialog(
            onDismissRequest = { aSupprimer = null },
            title = { Text("Supprimer cette mesure ?") },
            text = {
                Text(
                    "La mesure du ${m.prisLe.atZone(ZoneId.systemDefault()).format(FORMAT_QUAND)} et sa météo disparaissent. " +
                        "Le relevé posé sur une intervention, s'il y en a un, reste.",
                )
            },
            confirmButton = { TextButton(onClick = { onSupprimer(m.id); aSupprimer = null }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { aSupprimer = null }) { Text("Garder") } },
        )
    }
}

@Composable
private fun CarteMesure(
    mesure: MesureEnregistree,
    meteoEnCours: Boolean,
    onReessayer: () -> Unit,
    onSupprimer: () -> Unit,
) {
    val m = mesure
    val points = remember(m.serie) { m.points }
    var courbes by rememberSaveable(m.id) { mutableStateOf(false) }
    Carte {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    m.prisLe.atZone(ZoneId.systemDefault()).format(FORMAT_QUAND).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    listOf(m.fluide, m.mode, m.clientNom, m.equipementNom).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onSupprimer) {
                Icon(Icons.Filled.Delete, contentDescription = "Supprimer la mesure", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        lignesCircuit(m).forEach { Text(it, style = StyleChiffrePetit) }
        if (m.aMeteo) {
            Text(
                "Dehors : " + listOfNotNull(
                    InstrumentsViewModel.resumeMeteo(m),
                    m.meteoPressionMerHpa?.let { Nombres.enTexte(it, 0) + " hPa" },
                    m.meteoVentMs?.let { "vent " + Nombres.enTexte(it * 3.6, 0) + " km/h" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val rattrapable = m.position != null || m.lieu.isNotBlank()
            val tempsRestant = Duration.between(Instant.now(), m.prisLe.plus(Meteo.ECART_MAXIMUM))
            Text(
                "Sans météo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (rattrapable && !tempsRestant.isNegative) {
                BoutonDiscret(
                    texte = if (meteoEnCours) "Recherche de la météo…" else "Récupérer la météo",
                    onClick = { if (!meteoEnCours) onReessayer() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val lieu = when {
            m.lieu.isNotBlank() -> m.lieu
            m.latitude != null && m.longitude != null -> "${Nombres.enTexte(m.latitude, 4)}, ${Nombres.enTexte(m.longitude, 4)}"
            else -> ""
        }
        if (lieu.isNotBlank()) {
            Text("$lieu · ${m.origineLieu.libelle.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (points.isNotEmpty()) {
            Text(
                if (m.enContinu) "Enregistrement continu · ${texteDuree(points.last().s)}" else "Avec la session du diagnostic : ${points.size} points",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (points.size >= 2) {
                BoutonDiscret(
                    texte = if (courbes) "Masquer les courbes" else "Voir les courbes",
                    onClick = { courbes = !courbes },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (courbes) CourbesMesure(points)
        }
        if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Pressions, écarts et températures dans le temps ; une grandeur jamais mesurée n'a pas sa courbe. */
@Composable
private fun CourbesMesure(points: List<PointSerie>) {
    fun serie(f: (PointSerie) -> Double?) = points.mapNotNull { p -> f(p)?.let { p.s to it } }
    listOf(
        listOf(Triple("BP (bar)", BleuClair, serie { it.bp })),
        listOf(Triple("HP (bar)", AValider, serie { it.hp })),
        listOf(Triple("Surchauffe (K)", BleuClair, serie { it.sh }), Triple("Sous-refroid. (K)", AValider, serie { it.sc })),
        listOf(
            Triple("Aspi. (°C)", BleuClair, serie { it.tAsp }),
            Triple("Liquide (°C)", AValider, serie { it.tLiq }),
        ),
        listOf(
            Triple("Reprise (°C)", BleuClair, serie { it.tRep }),
            Triple("Soufflage (°C)", AValider, serie { it.tSouf }),
            Triple("Air ext. (°C)", Termine, serie { it.tExt }),
        ),
    ).forEach { groupe ->
        val presentes = groupe.filter { it.third.size >= 2 }
        if (presentes.isNotEmpty()) {
            Courbe(series = presentes.map { it.third to it.second }, hauteur = 90.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                presentes.forEach { (nom, couleur, _) -> Text(nom, style = MaterialTheme.typography.bodySmall, color = couleur) }
            }
        }
    }
}

/** Le circuit en deux lignes : les pressions et les écarts, puis les températures. */
private fun lignesCircuit(m: MesureEnregistree): List<String> {
    fun v(x: Double?, d: Int = 1) = x?.let { Nombres.enTexte(it, d) }
    val pressions = listOfNotNull(
        v(m.bpBar, 2)?.let { "BP $it" },
        v(m.hpBar, 2)?.let { "HP $it bar" },
        v(m.surchauffeK)?.let { "SH $it K" },
        v(m.sousRefroidissementK)?.let { "SC $it K" },
    ).joinToString(" · ")
    val temperatures = listOfNotNull(
        v(m.aspirationC)?.let { "asp. $it" },
        v(m.liquideC)?.let { "liq. $it" },
        v(m.repriseC)?.let { "rep. $it" },
        v(m.soufflageC)?.let { "souf. $it" },
        v(m.exterieurC)?.let { "air ext. $it" },
    ).joinToString(" · ").let { if (it.isBlank()) it else "$it °C" }
    return listOf(pressions, temperatures).filter { it.isNotBlank() }
}

/**
 * Ce qu'on demande avant d'enregistrer : l'intervention du jour à laquelle
 * rattacher la mesure — facultative —, une remarque, et la météo.
 *
 * La météo est **cochée par défaut** : c'est l'objet du geste. La décocher ne
 * fait rien sortir du téléphone, et la boîte le dit, comme elle dit ce que la
 * météo demande — la position, ou à défaut l'adresse du client.
 */
@Composable
internal fun DialogueEnregistrerMesure(
    destinations: List<Destination>,
    onEnregistrer: (destination: Destination?, notes: String, meteo: Boolean) -> Unit,
    onFermer: () -> Unit,
) {
    var choisie by remember { mutableStateOf<Destination?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    var meteo by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Enregistrer la mesure") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Rattacher à", style = MaterialTheme.typography.labelLarge)
                (listOf<Destination?>(null) + destinations).forEach { d ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { choisie = d }
                            .padding(vertical = 4.dp),
                    ) {
                        CaseACocher(cochee = choisie == d)
                        Text(d?.libelle ?: "Aucune intervention", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (choisie != null) {
                    Text(
                        "Le relevé (BP, HP, surchauffe, sous-refroidissement) part aussi sur l'intervention.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Remarque (facultative)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { meteo = !meteo }
                        .padding(vertical = 4.dp),
                ) {
                    CaseACocher(cochee = meteo)
                    Column {
                        Text("Joindre la météo extérieure", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (meteo) {
                                "Selon la position du téléphone, ou à défaut l'adresse du client. Un point arrondi au kilomètre part vers MET Norway."
                            } else {
                                "Rien ne sort du téléphone."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onEnregistrer(choisie, notes, meteo) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}
