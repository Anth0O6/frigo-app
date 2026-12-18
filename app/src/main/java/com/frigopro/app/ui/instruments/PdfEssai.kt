package com.frigopro.app.ui.instruments

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.frigopro.app.data.StockageDocuments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.log10

/**
 * Le compte rendu d'un essai, sur une page A4.
 *
 * Volontairement sobre : un titre, le verdict, les chiffres, la courbe. Ce
 * document part chez un client ou un bureau de contrôle, et doit se lire imprimé
 * en noir et blanc — d'où l'absence de couleur porteuse de sens.
 */
object PdfEssai {

    private const val LARGEUR = 595
    private const val HAUTEUR = 842
    private const val MARGE = 48f

    suspend fun ecrire(
        documents: StockageDocuments,
        nomFichier: String,
        titre: String,
        lignes: List<String>,
        courbe: List<Pair<Double, Double>>,
        logarithmique: Boolean,
        legendeCourbe: String,
    ): File? = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        runCatching {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(LARGEUR, HAUTEUR, 1).create())
            val c = page.canvas
            val texte = Paint().apply { isAntiAlias = true; textSize = 11f }
            val gras = Paint(texte).apply { textSize = 20f; isFakeBoldText = true }
            var y = MARGE + 10
            c.drawText(titre, MARGE, y, gras)
            y += 14
            c.drawText("FrigoPro", MARGE, y, Paint(texte).apply { textSize = 9f; color = 0xFF777777.toInt() })
            y += 26
            lignes.forEach { ligne ->
                decouper(ligne, texte, LARGEUR - 2 * MARGE).forEach { morceau ->
                    c.drawText(morceau, MARGE, y, texte)
                    y += 16
                }
                y += 4
            }
            if (courbe.size >= 2) {
                y += 12
                val haut = y
                val bas = y + 220
                val trait = Paint().apply { isAntiAlias = true; strokeWidth = 1.5f; style = Paint.Style.STROKE }
                val cadre = Paint(trait).apply { strokeWidth = 0.5f; color = 0xFF999999.toInt() }
                c.drawRect(MARGE, haut, LARGEUR - MARGE, bas, cadre)
                fun v(x: Double) = if (logarithmique) log10(x.coerceAtLeast(1.0)) else x
                val xs = courbe.map { it.first }
                val ys = courbe.map { v(it.second) }
                val (xMin, xMax) = xs.min() to xs.max().let { if (it - xs.min() < 1e-6) xs.min() + 1 else it }
                var (yMin, yMax) = ys.min() to ys.max()
                if (yMax - yMin < 1e-6) { yMin -= 1; yMax += 1 }
                val chemin = android.graphics.Path()
                courbe.forEachIndexed { i, (x, valeur) ->
                    val px = MARGE + ((x - xMin) / (xMax - xMin) * (LARGEUR - 2 * MARGE)).toFloat()
                    val py = bas - ((v(valeur) - yMin) / (yMax - yMin) * (bas - haut - 10) + 5).toFloat()
                    if (i == 0) chemin.moveTo(px, py) else chemin.lineTo(px, py)
                }
                c.drawPath(chemin, trait)
                c.drawText(legendeCourbe, MARGE, bas + 16, Paint(texte).apply { textSize = 9f })
            }
            pdf.finishPage(page)
            val fichier = documents.fichier(nomFichier)
            fichier.outputStream().use { pdf.writeTo(it) }
            fichier
        }.getOrNull().also { pdf.close() }
    }

    private fun decouper(ligne: String, paint: Paint, largeur: Float): List<String> {
        val mots = ligne.split(' ')
        val sortie = mutableListOf<String>()
        var courante = ""
        for (mot in mots) {
            val essai = if (courante.isEmpty()) mot else "$courante $mot"
            if (paint.measureText(essai) > largeur && courante.isNotEmpty()) {
                sortie += courante
                courante = mot
            } else {
                courante = essai
            }
        }
        if (courante.isNotEmpty()) sortie += courante
        return sortie
    }
}
