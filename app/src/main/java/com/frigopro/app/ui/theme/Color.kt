package com.frigopro.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Palette de l'application : la direction « Professional Minimal ».
 *
 * Elle remplace la direction « Instrument de mesure » (fond OLED, ambre et
 * cyan) et reprend la charte de la maquette de refonte : un **bleu principal**
 * pour l'action, un bleu ciel en second, un **accent chaud** orangé qui rappelle
 * la flamme du logo, et les trois couleurs de signal que tout le monde lit sans
 * légende — vert fait, ambre attention, rouge urgence. Les surfaces sont des
 * gris ardoise : blancs sur fond très clair en thème clair, anthracite sur bleu
 * nuit en thème sombre.
 *
 * Ce qui ne change pas, c'est la règle : **une couleur porte une information**.
 * Les teintes sont figées et non dérivées de Material You, parce qu'un rouge
 * d'urgence repeint en vert par le fond d'écran effacerait cette information.
 *
 * Chaque teinte de signal existe en deux luminances : la vive de la maquette,
 * lisible sur fond sombre, et une assombrie, qui passe le seuil de contraste
 * sur blanc. Les écrans ne choisissent jamais entre les deux — ils lisent
 * [LocalStatuts] ou le `colorScheme`, et le thème tranche.
 */

// — La charte, telle que la maquette la nomme ——————————————————————————————

/** Le bleu principal : boutons, onglet retenu, liens. */
val BleuPrincipal = Color(0xFF0D6EFD)

/** Le bleu secondaire : le ciel du flocon, les devis, l'information. */
val BleuSecondaire = Color(0xFF00B4FF)

/** L'accent chaud, pris à la flamme du logo : ce qui est à relancer. */
val AccentChaud = Color(0xFFFF8A00)

val Succes = Color(0xFF22C55E)

val Erreur = Color(0xFFEF4444)

val Avertissement = Color(0xFFF59E0B)

val FondClair = Color(0xFFF8FAFC)

val FondSombre = Color(0xFF0F172A)

// — Les gris ardoise, du plus clair au plus profond ——————————————————————————

internal val Ardoise50 = Color(0xFFF8FAFC)
internal val Ardoise100 = Color(0xFFF1F5F9)
internal val Ardoise200 = Color(0xFFE2E8F0)
internal val Ardoise300 = Color(0xFFCBD5E1)
internal val Ardoise400 = Color(0xFF94A3B8)
internal val Ardoise500 = Color(0xFF64748B)
internal val Ardoise600 = Color(0xFF475569)
internal val Ardoise700 = Color(0xFF334155)
internal val Ardoise750 = Color(0xFF283548)
internal val Ardoise800 = Color(0xFF1E293B)
internal val Ardoise850 = Color(0xFF172033)
internal val Ardoise900 = Color(0xFF0F172A)
internal val Ardoise950 = Color(0xFF0A1020)

// — Les teintes vives, pour le thème sombre ————————————————————————————————

/**
 * Le bleu principal éclairci d'un cran : #0D6EFD sur un fond bleu nuit passe
 * sous le seuil de lecture d'un lien, et l'action doit rester ce qu'on voit.
 */
internal val BleuNuit = Color(0xFF3D8BFF)
internal val BleuNuitClair = Color(0xFF9CC3FF)
internal val CielNuit = Color(0xFF38C5FF)
internal val SuccesNuit = Color(0xFF34D27A)
internal val ErreurNuit = Color(0xFFF26464)
internal val AvertissementNuit = Color(0xFFF7B13A)
internal val AccentNuit = Color(0xFFFF9A2E)

// — Les teintes assombries, pour le thème clair ————————————————————————————

internal val CielJour = Color(0xFF0369A1)
internal val SuccesJour = Color(0xFF15803D)
internal val ErreurJour = Color(0xFFDC2626)
internal val AvertissementJour = Color(0xFFB45309)
internal val AccentJour = Color(0xFFC2410C)

// — Les noms historiques, désormais suivant le thème ————————————————————————

/*
 * Les écrans désignaient leurs couleurs de signal par ces noms, figés sur les
 * teintes sombres : en thème clair, un ambre vif sur blanc ne passait aucun
 * seuil. Ils sont gardés pour ne pas réécrire chaque écran, mais **lus dans le
 * thème** : un getter `@Composable` sur [LocalStatuts], si bien qu'un même nom
 * donne la teinte vive la nuit et l'assombrie le jour.
 */

/** Ce qui est en cours, et ce qui alerte. */
val AValider: Color @Composable get() = LocalStatuts.current.aValider

/** Ce qui est prévu. */
val Planifie: Color @Composable get() = LocalStatuts.current.planifie

/** Ce qui ne peut pas attendre. */
val Urgence: Color @Composable get() = LocalStatuts.current.urgence

/** Ce qui est fait. */
val Termine: Color @Composable get() = LocalStatuts.current.termine

/** Le chiffrage, qui n'est ni du travail fait ni du travail promis. */
val CouleurDevis: Color @Composable get() = LocalStatuts.current.devis

/** L'action : ce sur quoi on appuie pour que quelque chose arrive. */
val Bleu: Color @Composable get() = LocalStatuts.current.action

/** Un texte d'action posé sur un fond déjà teinté. */
val BleuClair: Color @Composable get() = LocalStatuts.current.actionClaire

/** Trait discontinu : une zone à remplir, une ligne à ajouter. */
val Pointille: Color @Composable get() = LocalStatuts.current.pointille
