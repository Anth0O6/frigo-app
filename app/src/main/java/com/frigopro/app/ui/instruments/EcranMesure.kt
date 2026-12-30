package com.frigopro.app.ui.instruments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.Fluides
import com.frigopro.app.data.instruments.EtatInstrument
import com.frigopro.app.data.instruments.EtatLiaison
import com.frigopro.app.ui.composants.BoutonDiscret
import com.frigopro.app.data.instruments.InstrumentConnu
import com.frigopro.app.data.instruments.Plage
import com.frigopro.app.data.instruments.Position
import com.frigopro.app.data.instruments.Poste
import com.frigopro.app.data.instruments.Source
import com.frigopro.app.ui.composants.BarreActions
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.Puce
import com.frigopro.app.ui.composants.RangeePastilles
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.AValider
import com.frigopro.app.ui.theme.BleuClair
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine

/**
 * La mesure en direct : les deux pressions, ce qu'elles valent en saturation, et
 * les deux écarts qui disent si la machine est bien chargée.
 *
 * La surchauffe et le sous-refroidissement viennent en grand, colorés selon leur
 * place dans la plage visée : c'est ce qu'on lit en premier, de loin, le téléphone
 * posé sur le groupe. Les pressions viennent ensuite, avec la sonde qui les donne
 * — on doit toujours savoir d'où sort un chiffre.
 */
@Composable
internal fun EcranMesureDirect(
    mesure: EtatMesure,
    instruments: List<InstrumentConnu>,
    onFluide: (String) -> Unit,
    onMode: (ModeMachine) -> Unit,
    onSources: () -> Unit,
    etats: Map<String, EtatInstrument>,
    onZero: (Collection<String>) -> Unit,
    onEnregistrer: () -> Unit,
    onRetour: () -> Unit,
) {
    var choixFluide by remember { mutableStateOf(false) }
    var zero by remember { mutableStateOf(false) }
    val capteurs = instruments.filter { i ->
        (mesure.sources[Poste.BP]?.adresse == i.adresse || mesure.sources[Poste.HP]?.adresse == i.adresse) &&
            etats[i.adresse]?.liaison == EtatLiaison.CONNECTE
    }
    val b = mesure.bilan
    val froid = mesure.mode == ModeMachine.FROID
    CadreInstruments(
        titre = "Mesure en direct",
        sousTitre = "${Fluides.afficher(mesure.fluide)}${if (mesure.fluideAnnonce) " · selon le manifold" else ""}",
        onRetour = onRetour,
        bas = {
            BarreActions {
                BoutonContour(texte = "Qui mesure quoi", onClick = onSources, modifier = Modifier.weight(1f))
                BoutonPlein(texte = "Enregistrer la mesure", onClick = onEnregistrer, modifier = Modifier.weight(1f), actif = mesure.valeurs.isNotEmpty())
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Puce(
                texte = Fluides.afficher(mesure.fluide),
                chiffre = true,
                couleur = MaterialTheme.colorScheme.onPrimary,
                fond = MaterialTheme.colorScheme.primary,
                modifier = Modifier.cliquable { choixFluide = true },
            )
            RangeePastilles(options = ModeMachine.entries, retenue = mesure.mode, libelle = { it.libelle }, onChoisir = onMode)
        }

        if (!mesure.courbeCouverte) {
            Encart(texte = "FrigoPro n'a pas la courbe de ${Fluides.afficher(mesure.fluide)} : pas de saturation, donc ni surchauffe ni sous-refroidissement.", alerte = true)
        }
        if (b.horsCourbe) Encart(texte = "Une pression sort de la plage de la courbe : rien n'est extrapolé.", alerte = true, icone = Icons.Filled.Warning)
        if (mesure.valeurs.isEmpty()) {
            Encart(
                texte = if (instruments.isEmpty()) "Ajoutez d'abord un manifold ou des sondes." else "En attente des instruments… Vérifiez qu'ils sont allumés et connectés.",
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CarteEcart(
                titre = "Surchauffe",
                valeur = b.surchauffeK,
                plage = mesure.plageSurchauffe,
                detail = "asp. ${texteValeur(mesure.valeurs[Poste.ASPIRATION])} − rosée ${texteValeur(b.evaporationC)}",
                modifier = Modifier.weight(1f),
            )
            CarteEcart(
                titre = "Sous-refroid.",
                valeur = b.sousRefroidissementK,
                plage = mesure.plageSousRefroidissement,
                detail = "bulle ${texteValeur(b.condensationC)} − liq. ${texteValeur(mesure.valeurs[Poste.LIQUIDE])}",
                modifier = Modifier.weight(1f),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartePression(
                titre = if (froid) "BP · évaporation" else "BP · évap. (ext.)",
                pression = mesure.valeurs[Poste.BP],
                saturation = b.evaporationC,
                libelleSaturation = "rosée",
                source = mesure.sources[Poste.BP],
                instruments = instruments,
                couleur = BleuClair,
                modifier = Modifier.weight(1f),
            )
            CartePression(
                titre = if (froid) "HP · condensation" else "HP · cond. (int.)",
                pression = mesure.valeurs[Poste.HP],
                saturation = b.condensationC,
                libelleSaturation = "bulle",
                source = mesure.sources[Poste.HP],
                instruments = instruments,
                couleur = AValider,
                modifier = Modifier.weight(1f),
            )
        }

        if (capteurs.isNotEmpty()) {
            BoutonDiscret(texte = "Remettre les pressions à zéro", onClick = { zero = true }, modifier = Modifier.fillMaxWidth())
        }

        if (mesure.historique.size >= 2) {
            Section(intitule = "Les dix dernières minutes") {
                Carte {
                    Courbe(
                        series = listOf(
                            mesure.historique.mapNotNull { p -> p.surchauffeK?.let { p.secondes to it } } to BleuClair,
                            mesure.historique.mapNotNull { p -> p.sousRefroidissementK?.let { p.secondes to it } } to AValider,
                        ),
                        hauteur = 110.dp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legende("Surchauffe", BleuClair)
                        Legende("Sous-refroidissement", AValider)
                    }
                }
            }
        }

        Section(intitule = "Aussi") {
            LigneValeur("Taux de compression", b.tauxCompression?.let { texteValeur(it, 2) } ?: "—", "")
            LigneValeur("Écart d'air (reprise − soufflage)", texteValeur(b.ecartAirK), "K")
            LigneValeur("Température d'aspiration", texteValeur(mesure.valeurs[Poste.ASPIRATION]), "°C")
            LigneValeur("Température liquide", texteValeur(mesure.valeurs[Poste.LIQUIDE]), "°C")
            if (b.glissementNotable) {
                Text(
                    "Fluide à glissement : la surchauffe se lit sur la rosée, le sous-refroidissement sur la bulle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (zero) {
        DialogueZero(
            capteurs = capteurs.map { it to etats[it.adresse] },
            onConfirmer = { zero = false; onZero(capteurs.map { it.adresse }) },
            onFermer = { zero = false },
        )
    }
    if (choixFluide) {
        DialogueFluide(fluide = mesure.fluide, onChoisir = { onFluide(it); choixFluide = false }, onFermer = { choixFluide = false })
    }
}

/** Le choix du fluide, parmi ceux dont FrigoPro a la courbe. */
@Composable
internal fun DialogueFluide(fluide: String, onChoisir: (String) -> Unit, onFermer: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Fluide") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(CourbesSaturation.fluidesCouverts) { f ->
                    Text(
                        Fluides.afficher(f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (Fluides.normaliser(f) == Fluides.normaliser(fluide)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoisir(f) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Fermer") } },
    )
}

@Composable
internal fun couleurPosition(p: Position?): Color = when (p) {
    Position.DANS_LA_CIBLE -> Termine
    Position.BAS, Position.HAUT -> AValider
    null -> Color.Unspecified
}

@Composable
private fun CarteEcart(titre: String, valeur: Double?, plage: Plage, detail: String, modifier: Modifier = Modifier) {
    val position = valeur?.let { plage.position(it) }
    val couleur = couleurPosition(position).takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onSurface
    Carte(modifier = modifier, relief = true) {
        Text(titre, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(texteValeur(valeur), style = StyleChiffre.copy(fontSize = StyleChiffre.fontSize * 1.6f), color = couleur)
            Text("K", style = StyleChiffrePetit, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(
            when (position) {
                Position.BAS -> "Basse · cible ${texteValeur(plage.min, 0)}–${texteValeur(plage.max, 0)}"
                Position.HAUT -> "Haute · cible ${texteValeur(plage.min, 0)}–${texteValeur(plage.max, 0)}"
                Position.DANS_LA_CIBLE -> "Dans la cible ${texteValeur(plage.min, 0)}–${texteValeur(plage.max, 0)}"
                null -> "Cible ${texteValeur(plage.min, 0)}–${texteValeur(plage.max, 0)} K"
            },
            style = MaterialTheme.typography.bodySmall,
            color = couleur,
        )
        Text(detail, style = StyleChiffrePetit, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun CartePression(
    titre: String,
    pression: Double?,
    saturation: Double?,
    libelleSaturation: String,
    source: Source?,
    instruments: List<InstrumentConnu>,
    couleur: Color,
    modifier: Modifier = Modifier,
) {
    val instrument = source?.let { s -> instruments.firstOrNull { it.adresse == s.adresse } }
    Carte(modifier = modifier, liseré = couleur) {
        Text(titre, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(texteValeur(pression, 2), style = StyleChiffre)
            Text("bar", style = StyleChiffrePetit, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text("$libelleSaturation ${texteValeur(saturation)} °C", style = StyleChiffrePetit)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (instrument != null) PastilleSonde(couleurSonde(instrument.couleur), taille = 8.dp)
            Text(
                instrument?.nom ?: "aucune sonde",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Legende(texte: String, couleur: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PastilleSonde(couleur, taille = 8.dp)
        Text(texte, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LigneValeur(libelle: String, valeur: String, unite: String) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(libelle, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valeur, style = StyleChiffrePetit)
        if (unite.isNotEmpty()) Text(unite, style = StyleChiffrePetit, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Qui mesure quoi : pour chaque poste, la sonde retenue, et les autres possibles.
 *
 * Le choix automatique suffit presque toujours ; cet écran sert le jour où il se
 * trompe — deux pinces sans rôle, un mano qu'on a déplacé — et dit sans détour
 * d'où vient chaque chiffre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EcranSources(
    mesure: EtatMesure,
    instruments: List<InstrumentConnu>,
    candidates: (Poste) -> List<Source>,
    onChoisir: (Poste, Source?) -> Unit,
    onRetour: () -> Unit,
) {
    CadreInstruments(titre = "Qui mesure quoi", sousTitre = "Automatique, sauf ce que vous choisissez", onRetour = onRetour) {
        Poste.entries.forEach { poste ->
            val retenue = mesure.sources[poste]
            val choisie = mesure.choisies[poste]
            Carte {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(poste.libelle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            retenue?.let { s -> "${nom(s, instruments)} · ${s.grandeur.libelle}" } ?: "Aucune sonde",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        mesure.valeurs[poste]?.let { texteValeur(it, if (poste == Poste.BP || poste == Poste.HP) 2 else 1) } ?: "—",
                        style = StyleChiffre,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PuceChoix("Auto", choisie == null) { onChoisir(poste, null) }
                    candidates(poste).forEach { s ->
                        PuceChoix("${nom(s, instruments)} · ${s.grandeur.libelle}", choisie == s) { onChoisir(poste, s) }
                    }
                }
            }
        }
    }
}

private fun nom(s: Source, instruments: List<InstrumentConnu>) = instruments.firstOrNull { it.adresse == s.adresse }?.nom ?: "?"

@Composable
private fun PuceChoix(texte: String, choisie: Boolean, onClick: () -> Unit) {
    Puce(
        texte = texte,
        couleur = if (choisie) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
        fond = if (choisie) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.cliquable(onClick),
    )
}
