package com.frigopro.app.ui.composants

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.frigopro.app.ui.theme.FormePilule
import com.frigopro.app.ui.Nombres
import com.frigopro.app.ui.theme.LocalCibles
import com.frigopro.app.ui.theme.StyleChiffre

/**
 * Une case de relevé : son intitulé, sa valeur, son unité.
 *
 * La valeur s'édite **sur place**, sans boîte de dialogue. Un relevé se
 * remplit entre deux manipulations, une case à la fois, souvent d'une seule
 * main : chaque écran intermédiaire est un geste de trop.
 *
 * La saisie est retenue localement tant que le champ a le focus, et seule une
 * valeur lisible remonte à l'appelant. Sans cela, effacer « 11,2 » pour taper
 * « 9 » passerait par l'état intermédiaire « 11, » — illisible — qui
 * reviendrait aussitôt effacer ce que l'utilisateur est en train d'écrire.
 *
 * @param onValeur reçoit `null` quand la case est vidée, ce qui est une
 *   information : le technicien retire une mesure qu'il juge fausse.
 */
@Composable
fun ChampChiffre(
    libelle: String,
    valeur: Double?,
    unite: String,
    onValeur: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    couleur: Color = MaterialTheme.colorScheme.onSurface,
) {
    var etat by remember { mutableStateOf(champDe(valeur)) }
    var aLeFocus by remember { mutableStateOf(false) }

    // `remember(valeur)` reconstruisait l'état à chaque aller-retour par la base,
    // ce qui replaçait le curseur au début : même défaut que [ChampTexte], et la
    // même règle le corrige.
    LaunchedEffect(valeur, aLeFocus) {
        if (!aLeFocus && Nombres.versDecimal(etat.text) != valeur) {
            etat = champDe(valeur)
        }
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(
                text = libelle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                BasicTextField(
                    value = etat,
                    onValueChange = { saisi ->
                        etat = saisi
                        onValeur(Nombres.versDecimal(saisi.text))
                    },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .onFocusChanged { aLeFocus = it.isFocused },
                    textStyle = StyleChiffre.copy(color = couleur),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    // `Decimal` fait apparaître la virgule sur le pavé, et rien
                    // d'autre : pas de lettres à écarter du doigt avec un gant.
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    decorationBox = { champ ->
                        Box {
                            if (etat.text.isEmpty()) {
                                Text(
                                    text = "—",
                                    style = StyleChiffre,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            champ()
                        }
                    },
                )
                if (unite.isNotEmpty()) {
                    Text(
                        text = " $unite",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }
    }
}

/**
 * Un champ de texte ordinaire, aux couleurs du thème.
 *
 * Enveloppe `OutlinedTextField` plutôt que de le reconfigurer sur chaque
 * écran : la douzaine de couleurs qu'il faut poser pour qu'il s'accorde au
 * fond sombre finirait sinon recopiée partout, et diverge à la première
 * retouche.
 */
@Composable
fun ChampTexte(
    libelle: String,
    valeur: String,
    onValeur: (String) -> Unit,
    modifier: Modifier = Modifier,
    lignes: Int = 1,
    clavier: KeyboardType = KeyboardType.Text,
) {
    // Le texte **et la position du curseur** sont tenus ici, pas reconstruits à
    // chaque recomposition depuis `valeur`. C'est ce qui corrige un défaut qui se
    // voyait à la frappe : sur les champs dont la valeur fait un aller-retour par
    // la base — l'objet d'un devis, la raison sociale — la valeur redescendait
    // après le premier caractère, le champ reprenait un texte sans sélection, et
    // le curseur retombait à zéro. La suite de la frappe s'insérait donc **avant**
    // la première lettre : « intervention » s'écrivait « nterventioni ».
    var etat by remember { mutableStateOf(TextFieldValue(valeur, TextRange(valeur.length))) }
    var aLeFocus by remember { mutableStateOf(false) }

    // Hors focus seulement, la valeur d'en haut fait autorité. Pendant la frappe
    // c'est le champ qui décide, sans quoi le nettoyage appliqué à l'écriture —
    // un `trim`, par exemple — mangerait l'espace qu'on est en train de taper.
    LaunchedEffect(valeur, aLeFocus) {
        if (!aLeFocus && etat.text != valeur) {
            etat = TextFieldValue(valeur, TextRange(valeur.length))
        }
    }

    androidx.compose.material3.OutlinedTextField(
        value = etat,
        onValueChange = { saisi ->
            etat = saisi
            onValeur(saisi.text)
        },
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { aLeFocus = it.isFocused },
        label = { Text(text = libelle) },
        singleLine = lignes == 1,
        minLines = lignes,
        shape = MaterialTheme.shapes.medium,
        textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = clavier),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

/** Un champ prêt à être édité : le texte du nombre, curseur à la fin. */
private fun champDe(valeur: Double?): TextFieldValue {
    val texte = Nombres.enTexte(valeur)
    return TextFieldValue(texte, TextRange(texte.length))
}

/**
 * Une rangée de pastilles dont une seule est retenue : les onglets de la maquette.
 *
 * C'est le **contrôle de navigation** de trois onglets — Planning, Factures et
 * Atelier portent chacun leur bascule sous le titre —, et elle suit donc le mode
 * gants comme tout ce qui décide de quelque chose : sa hauteur vient de
 * [LocalCibles]. Trois pastilles au plus, et aucun défilement : la Tournée en
 * avait porté quatre, et la dernière sortait de l'écran sur un téléphone de
 * 320 points sans rien pour dire qu'elle existait — la règle de [RangeeOnglets],
 * tenue ici en limitant le nombre plutôt qu'en empilant icône et libellé.
 */
@Composable
fun <T> RangeePastilles(
    options: List<T>,
    retenue: T,
    libelle: (T) -> String,
    onChoisir: (T) -> Unit,
    modifier: Modifier = Modifier,
    egales: Boolean = false,
) {
    val hauteur = LocalCibles.current.pastille
    // Un contrôle segmenté : une piste grise, et la pastille retenue en bleu
    // posée dessus. La piste dit que les choix vont ensemble et qu'un seul
    // vaut à la fois — ce qu'une rangée de boutons détachés ne disait pas.
    Surface(
        modifier = modifier,
        shape = FormePilule,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEach { option ->
                val choisie = option == retenue
                // `egales` : poids égaux sur la largeur, libellé réduit s'il déborde.
                var reduction by remember { mutableStateOf(1f) }
                Surface(
                    modifier = (if (egales) Modifier.weight(1f) else Modifier)
                        .heightIn(min = hauteur - 6.dp),
                    shape = FormePilule,
                    color = if (choisie) MaterialTheme.colorScheme.primary else Color.Transparent,
                    onClick = { onChoisir(option) },
                ) {
                    // Centré dans la hauteur de la cible : en mode gants la pastille
                    // grandit, et le libellé ne doit pas rester collé en haut.
                    Box(
                        modifier = Modifier
                            .then(if (egales) Modifier.fillMaxWidth() else Modifier)
                            .padding(horizontal = if (egales) 4.dp else 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val base = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (choisie) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = libelle(option),
                            style = if (egales && reduction < 1f) {
                                base.copy(fontSize = base.fontSize * reduction)
                            } else {
                                base
                            },
                            onTextLayout = { r ->
                                if (egales && r.hasVisualOverflow && reduction > 0.6f) {
                                    reduction *= 0.92f
                                }
                            },
                            color = if (choisie) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Une rangée d'onglets à largeur égale : une icône, et son libellé dessous.
 *
 * Elle existe pour un cas que [RangeePastilles] ne sait pas tenir : **cinq**
 * choix. Les volets d'une intervention s'appelaient Fiche, Relevés, Pièces,
 * Photos et Rapport, et les cinq pastilles mises côte à côte faisaient près de
 * quatre cents points de large pour trois cent vingt disponibles. La rangée
 * défilait donc horizontalement, et « Rapport » — le volet où l'on fait signer
 * et où l'on clôture, c'est-à-dire le dernier geste de chaque intervention —
 * pouvait se trouver hors de l'écran, sans rien pour dire qu'il existait.
 *
 * Empiler l'icône et le libellé est ce qui fait tenir les cinq : la largeur d'un
 * onglet n'est plus celle de son texte en corps courant mais celle de son
 * libellé en petites capitales, et les cinq se partagent alors l'écran à parts
 * égales. L'icône n'est pas là pour décorer — elle porte le sens à la place des
 * lettres qu'on a retirées, et c'est pour cela qu'un onglet en a besoin d'une
 * qui lui soit propre.
 *
 * Aucun défilement, et c'est la propriété à garder : tout ce qui est atteignable
 * se voit. Un sixième volet demanderait de reprendre cette décision plutôt que
 * de rétrécir celui-ci.
 */
@Composable
fun <T> RangeeOnglets(
    options: List<T>,
    retenue: T,
    libelle: (T) -> String,
    icone: (T) -> ImageVector,
    onChoisir: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            val choisie = option == retenue
            val encre = if (choisie) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                color = if (choisie) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (choisie) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant,
                ),
                onClick = { onChoisir(option) },
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = icone(option),
                        // Le libellé est juste dessous : le répéter en
                        // description ferait tout lire deux fois à voix haute.
                        contentDescription = null,
                        tint = encre,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = libelle(option),
                        style = MaterialTheme.typography.labelSmall,
                        color = encre,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * La barre de recherche d'une liste.
 *
 * Sans icône de validation ni bouton : la liste se filtre à la frappe, et un
 * geste de plus pour « lancer » la recherche serait un geste pour rien.
 */
@Composable
fun ChampRecherche(
    valeur: String,
    onValeur: (String) -> Unit,
    indication: String,
    modifier: Modifier = Modifier,
    /**
     * De quoi lui donner le focus d'emblée : la recherche d'« Aujourd'hui »
     * s'ouvre par une loupe, et une loupe qui ouvre un champ où il faut encore
     * toucher pour écrire est un geste de trop.
     */
    focus: FocusRequester? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            BasicTextField(
                value = valeur,
                onValueChange = onValeur,
                modifier = Modifier
                    .weight(1f)
                    .let { champ -> if (focus != null) champ.focusRequester(focus) else champ },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                singleLine = true,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { champ ->
                    Box {
                        if (valeur.isEmpty()) {
                            Text(
                                text = indication,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        champ()
                    }
                },
            )
        }
    }
}
