package com.frigopro.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * La famille de texte : **Roboto**, celle du système Android.
 *
 * La refonte « Professional Minimal » l'a substituée au Barlow embarqué. Elle
 * ne coûte rien à l'APK et ne dépend d'aucun réseau — c'est la police que le
 * téléphone porte déjà, si bien que l'application démarre dans sa typographie
 * au fond d'une chambre froide comme ailleurs, ce qui était la seule raison
 * d'embarquer l'ancienne.
 */
val Roboto: FontFamily = FontFamily.Default

/**
 * Les chiffres en **chasse tabulaire** (`tnum`) : sans police à chasse fixe,
 * c'est ce qui aligne les colonnes de montants et empêche un chronomètre de
 * trembler à chaque seconde — tous les chiffres ont la même largeur.
 */
private const val CHIFFRES_TABULAIRES = "tnum"

/**
 * Typographie Material 3 en Roboto, hiérarchie de la maquette.
 *
 * H1 titre d'écran 24 sp gras, H2 section 20 sp gras, H3 titre de carte 16 sp
 * demi-gras, corps 14 sp, secondaire 12 sp. Les corps de liste restent à 15 sp
 * (`bodyMedium`) : un écran consulté à bout de bras, sur un toit, ne supporte
 * pas la demi-mesure, et la maquette laisse cette latitude.
 */
val Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Roboto,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

/**
 * L'intitulé d'une section : demi-gras, en casse ordinaire.
 *
 * Il était en capitales condensées très espacées ; la maquette titre ses
 * sections comme une phrase — « Interventions du jour » —, ce qui se lit plus
 * vite et ne crie pas.
 */
val StyleSection = TextStyle(
    fontFamily = Roboto,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
)

/** Un chiffre qu'on lit d'un coup d'œil : durée, pression, montant. */
val StyleChiffre = TextStyle(
    fontFamily = Roboto,
    fontWeight = FontWeight.Bold,
    fontSize = 21.sp,
    lineHeight = 26.sp,
    fontFeatureSettings = CHIFFRES_TABULAIRES,
)

/** Un chiffre de second plan : référence, horodatage, détail d'une ligne. */
val StyleChiffrePetit = TextStyle(
    fontFamily = Roboto,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontFeatureSettings = CHIFFRES_TABULAIRES,
)
