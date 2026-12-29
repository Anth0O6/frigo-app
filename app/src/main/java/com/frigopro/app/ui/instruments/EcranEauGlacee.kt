package com.frigopro.app.ui.instruments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.Caloporteur
import com.frigopro.app.data.Fluides
import com.frigopro.app.data.instruments.Confiance
import com.frigopro.app.data.instruments.ConstatEau
import com.frigopro.app.data.instruments.CoteEau
import com.frigopro.app.data.instruments.Detendeur
import com.frigopro.app.data.instruments.ObservationEau
import com.frigopro.app.data.instruments.PisteEau
import com.frigopro.app.data.instruments.Position
import com.frigopro.app.data.instruments.Poste
import com.frigopro.app.data.instruments.SymptomeEau
import com.frigopro.app.data.instruments.TypeVanne
import com.frigopro.app.ui.composants.BarreActions
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.ChampChiffre
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.Puce
import com.frigopro.app.ui.composants.RangeePastilles
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.AValider
import com.frigopro.app.ui.theme.BleuClair
import com.frigopro.app.ui.theme.FormePilule
import com.frigopro.app.ui.theme.LocalCibles
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine

/** Les gestes de l'écran, regroupés : ajoutés un à un, ils feraient treize paramètres. */
internal class ActionsEauGlacee(
    val onCote: (CoteEau) -> Unit = {},
    val onSymptome: (SymptomeEau) -> Unit = {},
    val onChauffage: (Boolean) -> Unit = {},
    val onCaloporteur: (Caloporteur) -> Unit = {},
    val onTypeVanne: (TypeVanne) -> Unit = {},
    val onSaisirEau: (ValeurEau, Double?) -> Unit = { _, _ -> },
    val onSaisirPoste: (Poste, Double?) -> Unit = { _, _ -> },
    val onObserver: (ObservationEau, Boolean?) -> Unit = { _, _ -> },
    val onFluide: (String) -> Unit = {},
    val onDetendeur: (Detendeur) -> Unit = {},
    val onEffacer: () -> Unit = {},
    val onJoindre: () -> Unit = {},
    val onRetour: () -> Unit = {},
)

/**
 * Le dépannage d'une clim à eau glacée.
 *
 * L'ordre est celui de l'arrivée sur place : de quel côté on est, ce qu'on
 * constate, ce qu'on contrôle à la main, ce qu'on mesure, et seulement ensuite les
 * pistes. Les contrôles passent **avant** les mesures, à l'inverse du Diagnostic :
 * devant un ventilo-convecteur, « le ventilateur tourne-t-il, la vanne est-elle
 * sous tension ? » règle la moitié des cas sans sortir une sonde.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EcranEauGlacee(
    etat: EtatEauGlacee,
    mesure: EtatMesure,
    detendeur: Detendeur,
    actions: ActionsEauGlacee,
) {
    var choixFluide by remember { mutableStateOf(false) }
    val a = etat.analyse
    val groupe = etat.cote == CoteEau.GROUPE

    CadreInstruments(
        titre = "Clim à eau glacée",
        sousTitre = if (groupe) "Groupe, pompe et échangeur" else "Ventilo-convecteur, cassette, gainable",
        onRetour = actions.onRetour,
        bas = {
            BarreActions {
                BoutonContour(texte = "Nouveau relevé", onClick = actions.onEffacer, modifier = Modifier.weight(1f))
                BoutonPlein(texte = "Joindre aux notes", onClick = actions.onJoindre, modifier = Modifier.weight(1f))
            }
        },
    ) {
        RangeePastilles(options = CoteEau.entries, retenue = etat.cote, libelle = { it.libelle }, onChoisir = actions.onCote, egales = true)
        if (!groupe) {
            RangeePastilles(
                options = listOf(false, true),
                retenue = etat.chauffage,
                libelle = { if (it) "Chaud" else "Froid" },
                onChoisir = actions.onChauffage,
                egales = true,
            )
        }

        a.alertes.forEach { Encart(texte = it, alerte = true, icone = Icons.Filled.Warning) }

        Section(intitule = "Ce que vous constatez") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SymptomeEau.de(etat.cote).forEach { s ->
                    PastilleChoix(texte = s.libelle, choisie = s == etat.symptome, onClick = { actions.onSymptome(s) })
                }
            }
        }

        Section(intitule = "Les contrôles sur place") {
            Text(
                "Répondez à ce que vous avez vérifié, laissez le reste vide.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Carte {
                ObservationEau.pour(etat.symptome).forEach { o ->
                    LigneObservation(o, etat.observations[o]) { actions.onObserver(o, it) }
                }
            }
        }

        Section(intitule = "Les mesures") {
            Text(
                if (groupe) {
                    "Groupe en production de froid. L'aller est l'eau qui en part. À charge partielle, un petit écart d'eau est normal."
                } else {
                    "Prenez l'eau en amont de la vanne à l'aller, en sortie de batterie au retour, unité en demande depuis dix minutes."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Paire { m ->
                CaseEau(ValeurEau.ALLER, etat, actions.onSaisirEau, m)
                CaseEau(ValeurEau.RETOUR, etat, actions.onSaisirEau, m)
            }
            if (groupe) {
                Paire { m ->
                    CaseEau(ValeurEau.PRESSION, etat, actions.onSaisirEau, m)
                    CaseValeur(Poste.EXTERIEUR, mesure, actions.onSaisirPoste, m)
                }
                Paire { m ->
                    CaseEau(ValeurEau.PUISSANCE, etat, actions.onSaisirEau, m)
                    CaseEau(ValeurEau.DEBIT, etat, actions.onSaisirEau, m)
                }
                BilanEau(etat)
            } else {
                Paire { m ->
                    CaseValeur(Poste.REPRISE, mesure, actions.onSaisirPoste, m)
                    CaseValeur(Poste.SOUFFLAGE, mesure, actions.onSaisirPoste, m)
                }
                if (etat.symptome == SymptomeEau.EAU_COULE) {
                    CaseEau(ValeurEau.PRESSION, etat, actions.onSaisirEau, Modifier.fillMaxWidth())
                }
            }
        }

        if (groupe) {
            Section(intitule = "Le liquide dans la boucle") {
                RangeePastilles(
                    options = Caloporteur.entries.filter { it != Caloporteur.AIR },
                    retenue = etat.caloporteur,
                    libelle = {
                        when (it) {
                            Caloporteur.EAU -> "Eau"
                            Caloporteur.EAU_GLYCOLEE_MEG_30 -> "MEG 30 %"
                            else -> "MPG 30 %"
                        }
                    },
                    onChoisir = actions.onCaloporteur,
                    egales = true,
                )
            }
            Section(intitule = "Le circuit frigorifique du groupe") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Puce(
                        texte = Fluides.afficher(mesure.fluide),
                        chiffre = true,
                        couleur = MaterialTheme.colorScheme.onPrimary,
                        fond = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.cliquable { choixFluide = true },
                    )
                    Text("Toucher pour changer de fluide", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RangeePastilles(options = Detendeur.entries, retenue = detendeur, libelle = { it.libelle }, onChoisir = actions.onDetendeur, egales = true)
                if (!mesure.courbeCouverte) {
                    Encart(texte = "FrigoPro n'a pas la courbe de ${Fluides.afficher(mesure.fluide)} : ni surchauffe, ni pincement.", alerte = true)
                }
                if (mesure.bilan.horsCourbe) Encart(texte = "Une pression sort de la plage de la courbe : rien n'est extrapolé.", alerte = true)
                listOf(Poste.BP to Poste.HP, Poste.ASPIRATION to Poste.LIQUIDE).forEach { (g, d) ->
                    Paire { m ->
                        CaseValeur(g, mesure, actions.onSaisirPoste, m)
                        CaseValeur(d, mesure, actions.onSaisirPoste, m)
                    }
                }
            }
        }

        if (a.constats.isNotEmpty()) {
            Section(intitule = "Ce que disent les mesures") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    a.constats.forEach { PuceConstatEau(it) }
                }
            }
        }

        Section(intitule = "Les pistes") {
            a.pistes.forEach { CartePisteEau(it, etat.observations) }
            if (a.pistes.isEmpty()) {
                Encart(
                    texte = if (a.constats.isEmpty() && etat.observations.isEmpty()) "Un contrôle ou une mesure suffit pour commencer."
                    else "Rien ne ressort assez pour proposer une piste.",
                )
            }
            val suite = a.aObserver.map { it.question } + a.aMesurer.map { "Relever ${it.aide}" }
            if (suite.isNotEmpty()) {
                Encart(texte = (if (a.pistes.isEmpty()) "Commencer par :" else "Pour départager :") + suite.joinToString("") { "\n• $it" })
            }
            Text(
                "Des pistes, jamais un verdict. Les plages sont celles d'un régime 7/12 °C courant : la notice de la machine fait foi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!groupe && etat.symptome != SymptomeEau.EAU_COULE) FicheVanne(etat.typeVanne, actions.onTypeVanne)
    }

    if (choixFluide) {
        DialogueFluide(fluide = mesure.fluide, onChoisir = { actions.onFluide(it); choixFluide = false }, onFermer = { choixFluide = false })
    }
}

/** Deux cases de même largeur. */
@Composable
private fun Paire(contenu: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val part = Modifier.weight(1f)
        contenu(part)
    }
}

@Composable
private fun PastilleChoix(texte: String, choisie: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.heightIn(min = LocalCibles.current.pastille),
        shape = FormePilule,
        color = if (choisie) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (choisie) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(texte, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Une question et ses deux réponses. Retoucher la réponse retenue l'efface : « pas vérifié » n'est pas « non ». */
@Composable
private fun LigneObservation(o: ObservationEau, reponse: Boolean?, onRepondre: (Boolean?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(o.question, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        listOf(true, false).forEach { r ->
            PastilleChoix(
                texte = if (r) "Oui" else "Non",
                choisie = reponse == r,
                onClick = { onRepondre(if (reponse == r) null else r) },
                modifier = Modifier.width(62.dp),
            )
        }
    }
}

@Composable
private fun CaseEau(valeur: ValeurEau, etat: EtatEauGlacee, onSaisir: (ValeurEau, Double?) -> Unit, modifier: Modifier) {
    val sonde = etat.sondes[valeur]
    if (sonde != null) {
        Carte(modifier = modifier, liseré = Termine) {
            Text(valeur.libelle.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(texteValeur(sonde, valeur.decimales), style = StyleChiffre)
                Text(valeur.unite, style = StyleChiffrePetit)
            }
            Text("sonde", style = MaterialTheme.typography.bodySmall, color = Termine)
        }
    } else {
        ChampChiffre(libelle = valeur.libelle, valeur = etat.saisies[valeur], unite = valeur.unite, onValeur = { onSaisir(valeur, it) }, modifier = modifier)
    }
}

/** Ce que l'eau transporte, contre ce que la plaque annonce. */
@Composable
private fun BilanEau(etat: EtatEauGlacee) {
    val a = etat.analyse
    val lignes = listOfNotNull(
        a.debitAttenduM3h?.let { "Débit attendu à 5 K : ${texteValeur(it, 2)} m³/h." },
        a.puissanceKw?.let { "L'eau transporte ${texteValeur(it)} kW en ce moment." },
    )
    if (lignes.isNotEmpty()) Encart(texte = lignes.joinToString(" "))
}

private fun texteMesure(c: ConstatEau) =
    "${texteValeur(c.valeur, if (c.indicateur.unite == "%") 0 else 1)} ${c.indicateur.unite}"

@Composable
private fun PuceConstatEau(c: ConstatEau) {
    val sens = when (c.position) {
        Position.BAS -> "bas"
        Position.HAUT -> "haut"
        Position.DANS_LA_CIBLE -> "ok"
    }
    Puce(texte = "${c.indicateur.court} ${texteMesure(c)} · $sens", chiffre = true, couleur = couleurConstat(c.position))
}

private fun texteConstatEau(c: ConstatEau): String {
    val sens = when (c.position) {
        Position.BAS -> if (c.indicateur.feminin) "basse" else "bas"
        Position.HAUT -> if (c.indicateur.feminin) "haute" else "haut"
        Position.DANS_LA_CIBLE -> "dans la cible"
    }
    return "${c.indicateur.libelle.replaceFirstChar { it.lowercase() }} $sens (${texteMesure(c)})"
}

@Composable
private fun CartePisteEau(p: PisteEau, observations: Map<ObservationEau, Boolean>) {
    val couleur = when (p.confiance) {
        Confiance.FORTE -> AValider
        Confiance.MOYENNE -> BleuClair
        Confiance.FAIBLE -> MaterialTheme.colorScheme.outline
    }
    Carte(liseré = couleur) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p.cause.intitule, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(p.confiance.libelle, style = MaterialTheme.typography.labelMedium, color = couleur)
        }
        p.vues.forEach { o ->
            Text("${o.question} ${if (observations[o] == true) "Oui" else "Non"}", style = MaterialTheme.typography.bodySmall)
        }
        if (p.pour.isNotEmpty()) {
            Text("Va dans ce sens : " + p.pour.joinToString(", ") { texteConstatEau(it) }, style = MaterialTheme.typography.bodySmall)
        }
        if (p.contre.isNotEmpty()) {
            Text(
                "Va contre : " + p.contre.joinToString(", ") { texteConstatEau(it) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Le contrôle qui tranche", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(p.cause.controle, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Contrôler une vanne pas à pas, selon ce qui l'actionne. */
@Composable
private fun FicheVanne(type: TypeVanne, onType: (TypeVanne) -> Unit) {
    Section(intitule = "Tester l'électrovanne") {
        RangeePastilles(options = TypeVanne.entries, retenue = type, libelle = { it.libelle }, onChoisir = onType, egales = true)
        Carte {
            type.etapes.forEachIndexed { i, etape ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", style = StyleChiffrePetit, color = MaterialTheme.colorScheme.primary)
                    Text(etape, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
