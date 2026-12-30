package com.frigopro.app.ui.instruments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.frigopro.app.data.instruments.Categorie
import com.frigopro.app.data.instruments.Decouverte
import com.frigopro.app.data.instruments.EtatInstrument
import com.frigopro.app.data.instruments.EtatLiaison
import com.frigopro.app.data.instruments.Grandeur
import com.frigopro.app.data.instruments.InstrumentConnu
import com.frigopro.app.data.instruments.Lecture
import com.frigopro.app.data.instruments.Role
import com.frigopro.app.ui.composants.BoutonContour
import com.frigopro.app.ui.composants.BoutonDiscret
import com.frigopro.app.ui.composants.BoutonPlein
import com.frigopro.app.ui.composants.Carte
import com.frigopro.app.ui.composants.ChampTexte
import com.frigopro.app.ui.composants.Encart
import com.frigopro.app.ui.composants.Puce
import com.frigopro.app.ui.composants.Section
import com.frigopro.app.ui.theme.AValider
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine
import com.frigopro.app.ui.theme.Urgence
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FORMAT_HEURE = DateTimeFormatter.ofPattern("HH:mm")

/** L'accueil des instruments : ce qu'on peut faire, et avec quoi. */
@Composable
internal fun EcranAccueilInstruments(
    instruments: List<InstrumentConnu>,
    etats: Map<String, EtatInstrument>,
    alerte: String?,
    onAlerte: (() -> Unit)?,
    onRetour: (() -> Unit)?,
    onDirect: () -> Unit,
    onDiagnostic: () -> Unit,
    onEauGlacee: () -> Unit,
    onEnregistrees: () -> Unit,
    nombreEnregistrees: Int,
    onPression: () -> Unit,
    onVide: () -> Unit,
    onAjouter: () -> Unit,
    onOuvrir: (InstrumentConnu) -> Unit,
    onConnecter: () -> Unit,
    /** Depuis quand la mesure s'enregistre toute seule ; `null` si aucune sonde ne parle. */
    enregistreDepuis: Instant?,
    onDeconnecter: () -> Unit,
) {
    val connectes = etats.count { it.value.liaison == EtatLiaison.CONNECTE }
    CadreInstruments(
        titre = "Mesures",
        sousTitre = when {
            instruments.isEmpty() -> "Manifolds, pinces, vacuomètres Elitech et testo"
            else -> "$connectes connecté${if (connectes > 1) "s" else ""} sur ${instruments.size}"
        },
        onRetour = onRetour,
    ) {
        if (alerte != null) Encart(texte = alerte, alerte = true, icone = Icons.Filled.Warning, onClick = onAlerte, complement = onAlerte?.let { "Toucher pour régler" })

        if (enregistreDepuis != null) {
            Encart(
                texte = "Enregistrement en cours depuis ${enregistreDepuis.atZone(ZoneId.systemDefault()).format(FORMAT_HEURE)}. " +
                    "Il continue si vous changez d'onglet ou quittez l'application, et se retrouve dans « Mesures enregistrées ».",
                icone = Icons.Filled.Bluetooth,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TuileAction("Mesure\nen direct", Icons.Filled.Thermostat, onDirect, Modifier.weight(1f))
            TuileAction("Test de\npression", Icons.Filled.Compress, onPression, Modifier.weight(1f))
            TuileAction("Tirage\nau vide", Icons.Filled.Speed, onVide, Modifier.weight(1f))
        }
        Carte(relief = true, onClick = onDiagnostic) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Diagnostic", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Le cycle sur le diagramme, les courbes, et les pistes de dépannage — sondes ou valeurs tapées",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Carte(relief = true, onClick = onEauGlacee) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clim à eau glacée", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Ventilo-convecteurs, électrovannes, groupe et pompe : le dépannage côté eau",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Carte(relief = true, onClick = onEnregistrees) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (nombreEnregistrees == 0) "Mesures enregistrées" else "Mesures enregistrées · $nombreEnregistrees",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Pressions et températures avec la météo extérieure du lieu, à exporter pour une IA ou un tableur",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Section(intitule = "Mes instruments") {
            if (instruments.isEmpty()) {
                Encart(
                    texte = "Aucun instrument pour l'instant. Allumez votre manifold ou vos sondes, puis ajoutez-les : " +
                        "vous pourrez les nommer « Pince aspi », « Pince liquide »… et leur donner une couleur.",
                )
            }
            instruments.forEach { i -> LigneInstrument(i, etats[i.adresse], onClick = { onOuvrir(i) }) }
        }
        BoutonPlein(texte = "Ajouter un instrument", onClick = onAjouter, modifier = Modifier.fillMaxWidth())
        if (instruments.isNotEmpty() && connectes < instruments.size) {
            BoutonDiscret(texte = "Reconnecter les instruments", onClick = onConnecter, modifier = Modifier.fillMaxWidth())
        }
        if (etats.isNotEmpty()) {
            BoutonDiscret(texte = "Arrêter et déconnecter", onClick = onDeconnecter, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TuileAction(texte: String, icone: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Carte(modifier = modifier, relief = true, onClick = onClick) {
        Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Text(texte, style = MaterialTheme.typography.titleSmall, minLines = 2)
    }
}

/** La grandeur la plus parlante d'un instrument, pour sa ligne. */
private fun resume(i: InstrumentConnu, l: Lecture?): String? {
    if (l == null || l.mesures.isEmpty()) return null
    val g = when (i.categorie) {
        Categorie.MANIFOLD -> return "BP ${texteGrandeur(l, Grandeur.BASSE_PRESSION)} · HP ${texteGrandeur(l, Grandeur.HAUTE_PRESSION)} bar"
        Categorie.VACUOMETRE, Categorie.POMPE -> Grandeur.VIDE
        Categorie.BALANCE -> Grandeur.POIDS
        Categorie.MANO -> Grandeur.PRESSION
        Categorie.THERMO_HYGROMETRE -> return "${texteGrandeur(l, Grandeur.TEMPERATURE_AIR)} °C · ${texteGrandeur(l, Grandeur.HUMIDITE)} %"
        else -> l.mesures.first().grandeur
    }
    return "${texteGrandeur(l, g)} ${g.unite}"
}

@Composable
internal fun LigneInstrument(i: InstrumentConnu, etat: EtatInstrument?, onClick: () -> Unit) {
    Carte(onClick = onClick, liseré = couleurSonde(i.couleur)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(i.nom, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    listOfNotNull(i.modele, i.role.takeIf { it != Role.LIBRE }?.court, "corrigée".takeIf { i.decalages.isNotEmpty() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                resume(i, etat?.lecture)?.let { Text(it, style = StyleChiffrePetit) }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PuceLiaison(etat?.liaison ?: EtatLiaison.DECONNECTE)
                etat?.lecture?.batteriePourcent?.let {
                    Text("$it %", style = StyleChiffrePetit, color = if (it <= 15) AValider else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PuceLiaison(l: EtatLiaison) {
    val (texte, couleur) = when (l) {
        EtatLiaison.CONNECTE -> "Connecté" to Termine
        EtatLiaison.CONNEXION -> "Connexion…" to MaterialTheme.colorScheme.primary
        EtatLiaison.PERDU -> "Perdu" to AValider
        EtatLiaison.DECONNECTE -> "Hors ligne" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Puce(texte = texte, couleur = couleur)
}

/** La recherche : ce que le téléphone entend, et le nommage d'un nouvel instrument. */
@Composable
internal fun EcranRecherche(
    decouvertes: List<Decouverte>,
    connues: Set<String>,
    enCours: Boolean,
    nomPropose: (String) -> String,
    couleurProposee: () -> Int,
    onChercher: () -> Unit,
    onAjouter: (Decouverte, String, Role, Int) -> Unit,
    onRetour: () -> Unit,
) {
    var choisie by remember { mutableStateOf<Decouverte?>(null) }
    val nouvelles = decouvertes.filter { it.adresse !in connues }
    CadreInstruments(
        titre = "Ajouter un instrument",
        sousTitre = if (enCours) "Recherche en cours…" else "${nouvelles.size} trouvé${if (nouvelles.size > 1) "s" else ""}",
        onRetour = onRetour,
    ) {
        Encart(
            texte = "Allumez l'instrument et gardez-le à portée. Une sonde testo s'allume d'un appui ; " +
                "un manifold Elitech s'annonce dès que son Bluetooth est actif.",
            icone = Icons.Filled.Bluetooth,
        )
        if (enCours) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("À l'écoute…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        nouvelles.forEach { d ->
            Carte(onClick = { choisie = d }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(d.identite.modele, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${d.identite.marque.libelle} · ${d.identite.categorie.libelle}" +
                                if (d.identite.famille.experimentale) " · prise en charge expérimentale" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("${d.rssi} dBm", style = StyleChiffrePetit, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!enCours) BoutonContour(texte = "Chercher à nouveau", onClick = onChercher, modifier = Modifier.fillMaxWidth())
    }

    choisie?.let { d ->
        DialogueNommer(
            titre = d.identite.modele,
            nomInitial = nomPropose(d.identite.modele),
            roleInitial = Role.LIBRE,
            couleurInitiale = couleurProposee(),
            valider = "Ajouter",
            onValider = { nom, role, couleur -> onAjouter(d, nom, role, couleur); choisie = null },
            onFermer = { choisie = null },
        )
    }
}

/** Nommer une sonde, lui dire où elle est posée, lui donner sa couleur. */
@Composable
internal fun DialogueNommer(
    titre: String,
    nomInitial: String,
    roleInitial: Role,
    couleurInitiale: Int,
    valider: String,
    onValider: (String, Role, Int) -> Unit,
    onFermer: () -> Unit,
) {
    var nom by remember { mutableStateOf(nomInitial) }
    var role by remember { mutableStateOf(roleInitial) }
    var couleur by remember { mutableIntStateOf(couleurInitiale) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(titre) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ChampTexte(libelle = "Nom", valeur = nom, onValeur = { nom = it })
                Text("Où est-elle posée ?", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Role.entries) { r ->
                        Puce(
                            texte = r.court,
                            couleur = if (r == role) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                            fond = if (r == role) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.cliquable { role = r },
                        )
                    }
                }
                Text(
                    "Le rôle dit au calcul quoi faire de la mesure : une pince « Aspiration » sert à la surchauffe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChoixCouleur(retenue = couleur, onChoisir = { couleur = it })
            }
        },
        confirmButton = { TextButton(onClick = { onValider(nom, role, couleur) }) { Text(valider) } },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** La fiche d'un instrument : ce qu'il mesure, et ce qu'on peut changer. */
@Composable
internal fun EcranFicheInstrument(
    instrument: InstrumentConnu,
    etat: EtatInstrument?,
    onModifier: (InstrumentConnu) -> Unit,
    onDecaler: (Grandeur, Double) -> Unit,
    onZero: () -> Unit,
    onOublier: () -> Unit,
    onRetour: () -> Unit,
) {
    var renommer by remember { mutableStateOf(false) }
    var oublier by remember { mutableStateOf(false) }
    CadreInstruments(titre = instrument.nom, sousTitre = instrument.modele, onRetour = onRetour) {
        Carte(relief = true, liseré = couleurSonde(instrument.couleur)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                PuceLiaison(etat?.liaison ?: EtatLiaison.DECONNECTE)
                etat?.lecture?.batteriePourcent?.let { Text("Batterie $it %", style = StyleChiffrePetit) }
            }
            val mesures = etat?.lecture?.mesures.orEmpty()
            if (mesures.isEmpty()) {
                Text("Pas encore de mesure.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            mesures.forEach { m ->
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.grandeur.libelle, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(texteGrandeur(etat?.lecture, m.grandeur), style = StyleChiffre)
                    Text(m.grandeur.unite, style = StyleChiffrePetit, modifier = Modifier.width(36.dp))
                }
            }
            etat?.lecture?.anomalies?.forEach { (g, a) ->
                Text("${g.libelle} : ${a.libelle}", color = Urgence, style = MaterialTheme.typography.bodySmall)
            }
            etat?.lecture?.fluide?.let { Text("Fluide affiché : $it", style = MaterialTheme.typography.bodySmall) }
        }
        SectionCorrections(instrument, etat, onDecaler, onZero)
        Section(intitule = "Identité") {
            Text("${instrument.marque.libelle} · ${instrument.categorie.libelle} · ${instrument.adresse}", style = MaterialTheme.typography.bodySmall)
            Text("Rôle : ${instrument.role.libelle}")
        }
        if (instrument.famille.experimentale) {
            Encart(
                texte = "Ce modèle parle un ancien protocole Elitech, décodé sans appareil sous la main. " +
                    "Comparez une première fois ses valeurs à son écran.",
                alerte = true,
            )
        }
        BoutonPlein(texte = "Renommer, rôle et couleur", onClick = { renommer = true }, modifier = Modifier.fillMaxWidth())
        BoutonDiscret(texte = "Oublier cet instrument", onClick = { oublier = true }, modifier = Modifier.fillMaxWidth())
    }
    if (renommer) {
        DialogueNommer(
            titre = instrument.modele,
            nomInitial = instrument.nom,
            roleInitial = instrument.role,
            couleurInitiale = instrument.couleur,
            valider = "Enregistrer",
            onValider = { nom, role, couleur ->
                onModifier(instrument.copy(nom = nom, role = role, couleur = couleur)); renommer = false
            },
            onFermer = { renommer = false },
        )
    }
    if (oublier) {
        AlertDialog(
            onDismissRequest = { oublier = false },
            title = { Text("Oublier ${instrument.nom} ?") },
            text = { Text("Il faudra le rechercher à nouveau pour s'en servir. Les relevés déjà enregistrés ne changent pas.") },
            confirmButton = { TextButton(onClick = { oublier = false; onOublier() }) { Text("Oublier") } },
            dismissButton = { TextButton(onClick = { oublier = false }) { Text("Annuler") } },
        )
    }
}
