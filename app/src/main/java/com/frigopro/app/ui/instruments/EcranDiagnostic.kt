package com.frigopro.app.ui.instruments

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.Fluides
import com.frigopro.app.data.enBarAbsolus
import com.frigopro.app.data.instruments.Application
import com.frigopro.app.data.instruments.Confiance
import com.frigopro.app.data.instruments.Constat
import com.frigopro.app.data.instruments.Detendeur
import com.frigopro.app.data.instruments.EtatStabilite
import com.frigopro.app.data.instruments.Indicateur
import com.frigopro.app.data.instruments.PointSession
import com.frigopro.app.data.instruments.Piste
import com.frigopro.app.data.instruments.Position
import com.frigopro.app.data.instruments.Poste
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
import com.frigopro.app.ui.theme.StyleChiffre
import com.frigopro.app.ui.theme.StyleChiffrePetit
import com.frigopro.app.ui.theme.Termine
import com.frigopro.app.ui.theme.Urgence
import kotlin.math.log10

/** Ce que montrent les courbes dans le temps : une famille de grandeurs à la fois, pour qu'elles se lisent. */
private enum class VueCourbes(val libelle: String) { ECARTS("SH · SC"), PRESSIONS("Pressions"), TEMPERATURES("Températures") }

/**
 * Le mode Diagnostic : les valeurs — sondes ou saisies —, le cycle sur le
 * diagramme, les courbes d'une session, et les pistes.
 *
 * L'ordre de l'écran est celui du raisonnement : ce que l'on sait de la machine
 * (fluide, usage, détendeur), ce que l'on mesure, si le régime est établi, à quoi
 * ressemble le cycle, puis seulement ce qu'on en conclut. Les pistes viennent en
 * dernier pour qu'on les lise après avoir vu sur quoi elles reposent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EcranDiagnostic(
    mesure: EtatMesure,
    diagnostic: EtatDiagnostic,
    onFluide: (String) -> Unit,
    onApplication: (Application) -> Unit,
    onDetendeur: (Detendeur) -> Unit,
    onSaisir: (Poste, Double?) -> Unit,
    onDemarrer: () -> Unit,
    onArreter: () -> Unit,
    onJoindre: () -> Unit,
    onEnregistrerMesure: () -> Unit,
    onRetour: () -> Unit,
) {
    var choixFluide by remember { mutableStateOf(false) }
    var vueCourbes by rememberSaveable { mutableStateOf(VueCourbes.ECARTS) }
    val b = mesure.bilan
    val a = diagnostic.analyse
    val cibles = diagnostic.cibles

    CadreInstruments(
        titre = "Diagnostic",
        sousTitre = "${Fluides.afficher(mesure.fluide)} · ${diagnostic.application.libelle} · détendeur ${diagnostic.detendeur.libelle.lowercase()}",
        onRetour = onRetour,
        bas = {
            BarreActions {
                BoutonContour(texte = "Joindre aux notes", onClick = onJoindre, modifier = Modifier.weight(1f))
                if (diagnostic.enregistrement) {
                    BoutonPlein(texte = "Arrêter", onClick = onArreter, modifier = Modifier.weight(1f), couleur = AValider)
                } else {
                    BoutonPlein(texte = "Suivre le régime", onClick = onDemarrer, modifier = Modifier.weight(1f))
                }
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
            Text("Toucher pour changer de fluide", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RangeePastilles(options = Application.entries, retenue = diagnostic.application, libelle = { it.libelle }, onChoisir = onApplication, egales = true)
        RangeePastilles(options = Detendeur.entries, retenue = diagnostic.detendeur, libelle = { it.libelle }, onChoisir = onDetendeur, egales = true)

        if (!mesure.courbeCouverte) {
            Encart(texte = "FrigoPro n'a pas la courbe de ${Fluides.afficher(mesure.fluide)} : ni saturation, ni diagnostic.", alerte = true)
        }
        if (b.horsCourbe) Encart(texte = "Une pression sort de la plage de la courbe : rien n'est extrapolé.", alerte = true, icone = Icons.Filled.Warning)

        Section(intitule = "Les valeurs") {
            Text(
                "Les sondes connectées remplissent leur poste ; les autres se tapent. Pressions en bar relatifs, comme au manomètre.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Poste.entries.chunked(2).forEach { paire ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    paire.forEach { poste -> CaseValeur(poste, mesure, onSaisir, Modifier.weight(1f)) }
                    if (paire.size == 1) Column(modifier = Modifier.weight(1f)) {}
                }
            }
            // Garder la mesure, avec la météo du lieu et la session qui a précédé :
            // c'est ce qu'on compare des mois plus tard, ou qu'on confie à une IA.
            BoutonContour(
                texte = "Enregistrer la mesure et la météo",
                onClick = onEnregistrerMesure,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        CarteStabilite(diagnostic)

        Section(intitule = "Le cycle") {
            Carte {
                DiagrammePT(mesure = mesure, diagnostic = diagnostic)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendeDiag("Rosée", BleuClair)
                    LegendeDiag("Bulle", AValider)
                }
                Text(
                    "Le trait bleu est la surchauffe, de la rosée à l'aspiration ; le trait ambre le sous-refroidissement, de la bulle au liquide. " +
                        "Pendant un enregistrement, les points pâles montrent d'où vient le cycle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (diagnostic.points.size >= 2) {
            Section(intitule = "Dans le temps · ${texteDuree(diagnostic.dureeS)}") {
                RangeePastilles(options = VueCourbes.entries, retenue = vueCourbes, libelle = { it.libelle }, onChoisir = { vueCourbes = it }, egales = true)
                Carte {
                    val p = diagnostic.points
                    fun serie(f: (PointSession) -> Double?) =
                        p.mapNotNull { pt -> f(pt)?.let { pt.secondes to it } }
                    when (vueCourbes) {
                        VueCourbes.ECARTS -> {
                            Courbe(
                                series = listOf(serie { it.surchauffeK } to BleuClair, serie { it.sousRefroidissementK } to AValider),
                                reperes = listOf(Repere(cibles.surchauffe.min, BleuClair), Repere(cibles.surchauffe.max, BleuClair)),
                                hauteur = 140.dp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                LegendeDiag("Surchauffe", BleuClair)
                                LegendeDiag("Sous-refroid.", AValider)
                            }
                        }
                        VueCourbes.PRESSIONS -> {
                            Courbe(series = listOf(serie { it.bpBar } to BleuClair), hauteur = 90.dp)
                            Courbe(series = listOf(serie { it.hpBar } to AValider), hauteur = 90.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                LegendeDiag("BP", BleuClair)
                                LegendeDiag("HP", AValider)
                            }
                        }
                        VueCourbes.TEMPERATURES -> {
                            Courbe(
                                series = listOf(
                                    serie { it.evaporationC } to BleuClair,
                                    serie { it.aspirationC } to Termine,
                                    serie { it.condensationC } to AValider,
                                    serie { it.liquideC } to Urgence,
                                ),
                                hauteur = 150.dp,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                LegendeDiag("Évap.", BleuClair)
                                LegendeDiag("Aspi.", Termine)
                                LegendeDiag("Cond.", AValider)
                                LegendeDiag("Liquide", Urgence)
                            }
                        }
                    }
                }
            }
        }

        Section(intitule = "Ce que disent les mesures") {
            if (a.constats.isEmpty()) {
                Encart(texte = "Il faut au moins une pression et la température qui va avec — BP et aspiration, ou HP et liquide.")
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    a.constats.forEach { PuceConstat(it) }
                }
            }
        }

        Section(intitule = "Les pistes") {
            when {
                a.pistes.isNotEmpty() -> a.pistes.forEach { CartePiste(it) }
                a.toutDansLesCibles -> Encart(texte = "Tout est dans les cibles pour cette machine. Si le client se plaint, la cause est peut-être ailleurs : régulation, dégivrage, charge thermique.")
                a.constats.isNotEmpty() -> Encart(texte = "Rien ne ressort assez pour proposer une piste.")
            }
            if (a.manquants.isNotEmpty()) {
                Encart(texte = "Pour départager : " + a.manquants.joinToString(", ") { it.libelle.lowercase() } + ". " + aideManquants(a.manquants))
            }
            Text(
                "Des pistes, jamais un verdict : chacune dit le contrôle qui la confirme ou l'écarte.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (choixFluide) {
        DialogueFluide(fluide = mesure.fluide, onChoisir = { onFluide(it); choixFluide = false }, onFermer = { choixFluide = false })
    }
}

/** Ce qu'il faudrait brancher pour obtenir un indicateur absent. */
private fun aideManquants(manquants: List<Indicateur>): String {
    val sondes = buildList {
        if (manquants.any { it == Indicateur.APPROCHE_CONDENSEUR || it == Indicateur.APPROCHE_EVAPORATEUR }) {
            add("une sonde d'air à l'entrée de l'échangeur (reprise, air extérieur)")
        }
        if (manquants.any { it == Indicateur.ECART_AIR }) add("la reprise et le soufflage")
        if (manquants.any { it == Indicateur.SURCHAUFFE || it == Indicateur.TAUX_COMPRESSION }) add("la BP et la température d'aspiration")
        if (manquants.any { it == Indicateur.SOUS_REFROIDISSEMENT }) add("la HP et la température liquide")
    }
    return if (sondes.isEmpty()) "" else "Il manque " + sondes.joinToString(", ") + "."
}

@Composable
internal fun CaseValeur(poste: Poste, mesure: EtatMesure, onSaisir: (Poste, Double?) -> Unit, modifier: Modifier = Modifier) {
    val pression = poste == Poste.BP || poste == Poste.HP
    val unite = if (pression) "bar" else "°C"
    val parSonde = mesure.valeurs.containsKey(poste) && poste !in mesure.manuels
    if (parSonde) {
        Carte(modifier = modifier, liseré = Termine) {
            Text(poste.court.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(texteValeur(mesure.valeurs[poste], if (pression) 2 else 1), style = StyleChiffre)
                Text(unite, style = StyleChiffrePetit)
            }
            Text("sonde", style = MaterialTheme.typography.bodySmall, color = Termine)
        }
    } else {
        ChampChiffre(libelle = poste.libelle, valeur = mesure.saisies[poste], unite = unite, onValeur = { onSaisir(poste, it) }, modifier = modifier)
    }
}

@Composable
private fun CarteStabilite(d: EtatDiagnostic) {
    val s = d.stabilite
    when {
        !d.enregistrement && d.points.isEmpty() -> Encart(
            texte = "Relevé ponctuel. Touchez « Suivre le régime » et laissez tourner trois minutes au moins : le diagnostic attendra que la machine soit stabilisée, et les courbes montreront ce qu'un relevé seul ne montre pas.",
        )
        s.etat == EtatStabilite.STABLE -> Encart(texte = "Installation stabilisée sur les trois dernières minutes : le diagnostic porte sur un régime établi.", accent = Termine)
        s.etat == EtatStabilite.EN_MOUVEMENT -> Encart(
            texte = "La machine bouge encore (${s.bougent.joinToString(", ")}) : attendez qu'elle se stabilise avant de conclure.",
            alerte = true,
            icone = Icons.Filled.Warning,
        )
        else -> Encart(texte = "Enregistrement en cours · ${texteDuree(d.dureeS)}. La stabilité se juge sur trois minutes.")
    }
}

@Composable
internal fun couleurConstat(p: Position): Color = when (p) {
    Position.DANS_LA_CIBLE -> Termine
    Position.BAS, Position.HAUT -> AValider
}

@Composable
private fun PuceConstat(c: Constat) {
    val sens = when (c.position) {
        Position.BAS -> "bas"
        Position.HAUT -> "haut"
        Position.DANS_LA_CIBLE -> "ok"
    }
    Puce(
        texte = "${c.indicateur.court} ${texteValeur(c.valeur, c.indicateur.decimales)}${if (c.indicateur.unite.isEmpty()) "" else " " + c.indicateur.unite} · $sens",
        chiffre = true,
        couleur = couleurConstat(c.position),
    )
}

@Composable
private fun CartePiste(p: Piste) {
    val couleur = when (p.confiance) {
        Confiance.FORTE -> AValider
        Confiance.MOYENNE -> BleuClair
        Confiance.FAIBLE -> MaterialTheme.colorScheme.outline
    }
    Carte(liseré = couleur) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.cause.intitule, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(p.confiance.libelle, style = MaterialTheme.typography.labelMedium, color = couleur)
        }
        if (p.parTendance) {
            Text("Vu sur les courbes : la surchauffe oscille.", style = MaterialTheme.typography.bodySmall)
        }
        if (p.pour.isNotEmpty()) {
            Text("Va dans ce sens : " + p.pour.joinToString(", ") { texteConstat(it) }, style = MaterialTheme.typography.bodySmall)
        }
        if (p.contre.isNotEmpty()) {
            Text(
                "Va contre : " + p.contre.joinToString(", ") { texteConstat(it) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Le contrôle qui tranche", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(p.cause.controle, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun texteConstat(c: Constat): String {
    val e = if (c.indicateur.feminin) "e" else ""
    val sens = when (c.position) {
        Position.BAS -> "bas" + (if (c.indicateur.feminin) "se" else "")
        Position.HAUT -> "haut$e"
        Position.DANS_LA_CIBLE -> "dans la cible"
    }
    return "${c.indicateur.libelle.lowercase()} $sens (${texteValeur(c.valeur, c.indicateur.decimales)}${if (c.indicateur.unite.isEmpty()) "" else " " + c.indicateur.unite})"
}

@Composable
private fun LegendeDiag(texte: String, couleur: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PastilleSonde(couleur, taille = 8.dp)
        Text(texte, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Le diagramme pression-température : les deux courbes du fluide, et le cycle
 * posé dessus.
 *
 * Les pressions sont sur une **échelle logarithmique**, comme sur un diagramme
 * enthalpique : en linéaire, la BP d'une chambre négative s'écrase au pied du
 * graphique dès que la HP dépasse 20 bar. L'axe est gradué en bar **relatifs**,
 * ceux du manomètre ; la courbe, elle, est calculée en absolus, et c'est la
 * conversion qui les relie, comme partout ailleurs dans l'application.
 */
@Composable
private fun DiagrammePT(mesure: EtatMesure, diagnostic: EtatDiagnostic) {
    val courbe = remember(mesure.fluide) { CourbesSaturation.points(mesure.fluide) }
    val mesureur = rememberTextMeasurer()
    val filet = MaterialTheme.colorScheme.outline
    val texte = MaterialTheme.colorScheme.onSurfaceVariant
    val b = mesure.bilan
    val bp = mesure.valeurs[Poste.BP]
    val hp = mesure.valeurs[Poste.HP]
    val asp = mesure.valeurs[Poste.ASPIRATION]
    val liq = mesure.valeurs[Poste.LIQUIDE]

    if (courbe.size < 2) {
        Text("Pas de courbe pour ce fluide.", style = MaterialTheme.typography.bodySmall, color = texte)
        return
    }

    val interessantes = listOfNotNull(b.evaporationC, b.condensationC, asp, liq) +
        diagnostic.points.flatMap { listOfNotNull(it.aspirationC, it.liquideC) }
    val tCourbeMin = courbe.first().temperatureC
    val tCourbeMax = courbe.last().temperatureC
    val tMin = ((interessantes.minOrNull() ?: -20.0) - 10.0).coerceAtLeast(tCourbeMin)
    val tMax = ((interessantes.maxOrNull() ?: 50.0) + 10.0).coerceAtMost(tCourbeMax)
    val visibles = courbe.filter { it.temperatureC in tMin..tMax }
    if (visibles.size < 2) return
    val pMin = visibles.minOf { minOf(it.bulleBarAbs, it.roseeBarAbs) }.coerceAtLeast(0.05)
    val pMax = visibles.maxOf { maxOf(it.bulleBarAbs, it.roseeBarAbs) }
    val style = TextStyle(fontSize = 10.sp, color = texte)
    // Les teintes du thème sont lues ici : la lambda de dessin n'est pas un
    // contexte de composition.
    val teinteBp = BleuClair
    val teinteHp = AValider

    Canvas(modifier = Modifier.fillMaxWidth().height(230.dp)) {
        val gauche = 34.dp.toPx()
        val bas = 18.dp.toPx()
        val largeur = size.width - gauche
        val hauteur = size.height - bas
        fun x(t: Double) = gauche + ((t - tMin) / (tMax - tMin) * largeur).toFloat()
        fun y(pAbs: Double) = ((1 - (log10(pAbs) - log10(pMin)) / (log10(pMax) - log10(pMin))) * hauteur).toFloat()

        // Graduations : quelques pressions rondes, en relatif, et un pas de 10 ou 20 °C.
        listOf(0.0, 1.0, 2.0, 5.0, 10.0, 20.0, 30.0, 50.0, 80.0, 120.0).forEach { rel ->
            val abs = rel.enBarAbsolus()
            if (abs in pMin..pMax) {
                val yy = y(abs)
                drawLine(filet.copy(alpha = 0.3f), Offset(gauche, yy), Offset(size.width, yy), strokeWidth = 1f)
                drawText(mesureur, texteValeur(rel, 0), Offset(0f, yy - 7.dp.toPx()), style)
            }
        }
        val pas = if (tMax - tMin > 60) 20 else 10
        var t = (kotlin.math.ceil(tMin / pas) * pas)
        while (t <= tMax) {
            val xx = x(t)
            drawLine(filet.copy(alpha = 0.3f), Offset(xx, 0f), Offset(xx, hauteur), strokeWidth = 1f)
            drawText(mesureur, "${t.toInt()}°", Offset(xx - 8.dp.toPx(), hauteur + 2.dp.toPx()), style)
            t += pas
        }

        fun trace(points: List<Pair<Double, Double>>, couleur: Color, pointille: Boolean) {
            val chemin = Path()
            points.forEachIndexed { i, (tt, p) -> if (i == 0) chemin.moveTo(x(tt), y(p)) else chemin.lineTo(x(tt), y(p)) }
            drawPath(
                chemin,
                couleur,
                style = Stroke(width = 3f, cap = StrokeCap.Round, pathEffect = if (pointille) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null),
            )
        }
        trace(visibles.map { it.temperatureC to it.roseeBarAbs }, teinteBp.copy(alpha = 0.7f), pointille = false)
        trace(visibles.map { it.temperatureC to it.bulleBarAbs }, teinteHp.copy(alpha = 0.7f), pointille = true)

        // La traîne d'une session : d'où vient le cycle.
        diagnostic.points.takeLast(60).forEach { pt ->
            val pa = pt.bpBar?.enBarAbsolus()
            val ph = pt.hpBar?.enBarAbsolus()
            if (pa != null && pt.aspirationC != null && pa in pMin..pMax && pt.aspirationC in tMin..tMax) {
                drawCircle(teinteBp.copy(alpha = 0.25f), 3.dp.toPx(), Offset(x(pt.aspirationC), y(pa)))
            }
            if (ph != null && pt.liquideC != null && ph in pMin..pMax && pt.liquideC in tMin..tMax) {
                drawCircle(teinteHp.copy(alpha = 0.25f), 3.dp.toPx(), Offset(x(pt.liquideC), y(ph)))
            }
        }

        segment(this, bp, b.evaporationC, asp, teinteBp, ::x, ::y, pMin, pMax, tMin, tMax)
        segment(this, hp, b.condensationC, liq, teinteHp, ::x, ::y, pMin, pMax, tMin, tMax)
        if (bp != null && b.surchauffeK != null && asp != null && asp in tMin..tMax) {
            drawText(mesureur, "SH ${texteValeur(b.surchauffeK)} K", Offset(x(asp) + 6.dp.toPx(), y(bp.enBarAbsolus()) - 16.dp.toPx()), style.copy(color = teinteBp))
        }
        if (hp != null && b.sousRefroidissementK != null && liq != null && liq in tMin..tMax) {
            drawText(mesureur, "SC ${texteValeur(b.sousRefroidissementK)} K", Offset(x(liq) - 58.dp.toPx(), y(hp.enBarAbsolus()) + 4.dp.toPx()), style.copy(color = teinteHp))
        }
    }
}

/** Le palier d'une pression : du point de saturation jusqu'à la température mesurée sur le tube. */
private fun segment(
    scope: DrawScope,
    pressionRel: Double?,
    saturation: Double?,
    tube: Double?,
    couleur: Color,
    x: (Double) -> Float,
    y: (Double) -> Float,
    pMin: Double,
    pMax: Double,
    tMin: Double,
    tMax: Double,
) = with(scope) {
    val p = pressionRel?.enBarAbsolus() ?: return@with
    if (p !in pMin..pMax) return@with
    val yy = y(p)
    drawLine(couleur.copy(alpha = 0.35f), Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
    if (saturation != null && saturation in tMin..tMax) {
        drawCircle(couleur, 5.dp.toPx(), Offset(x(saturation), yy), style = Stroke(width = 3f))
        if (tube != null && tube in tMin..tMax) {
            drawLine(couleur, Offset(x(saturation), yy), Offset(x(tube), yy), strokeWidth = 6f, cap = StrokeCap.Round)
        }
    }
    if (tube != null && tube in tMin..tMax) drawCircle(couleur, 6.dp.toPx(), Offset(x(tube), yy))
}
