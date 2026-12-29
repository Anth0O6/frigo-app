package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EnregistrementContinuTest {

    private val depart = Instant.parse("2026-12-29T09:00:00Z")
    private val continu = EnregistrementContinu()

    private fun mesure(secondes: Long, bp: Double = 8.0, fluide: String = "R-32", mode: String = "Froid") =
        MesureEnregistree(prisLe = depart.plusSeconds(secondes), fluide = fluide, mode = mode, bpBar = bp)

    private fun noterDe(debut: Long, fin: Long, fluide: String = "R-32") {
        for (s in debut..fin step 5) continu.noter(mesure(s, bp = s / 100.0, fluide = fluide))
    }

    @Test
    fun `une sonde allumee par curiosite ne laisse pas de ligne`() {
        noterDe(0, 55)
        assertNull(continu.instantane())
        assertNull(continu.clore())
    }

    @Test
    fun `les dernieres valeurs et la courbe qui y mene, sous un identifiant stable`() {
        noterDe(0, 60)
        val premiere = continu.instantane()!!
        assertEquals(13, premiere.points.size)
        assertEquals(0.6, premiere.bpBar!!, 1e-9)
        assertEquals(depart.plusSeconds(60), premiere.prisLe)
        assertTrue(premiere.enContinu)

        noterDe(65, 120)
        // Le même identifiant : la minute suivante réécrit la ligne, elle n'en ajoute pas.
        assertEquals(premiere.id, continu.instantane()!!.id)
    }

    @Test
    fun `une journee entiere reste bornee et couvre toute la mesure`() {
        noterDe(0, 8 * 3600)
        val points = continu.instantane()!!.points
        assertTrue(points.size in 120..EnregistrementContinu.POINTS_MAXIMUM)
        assertEquals(0.0, points.first().s, 1e-9)
        assertTrue(points.last().s > 8 * 3600 - 300)
    }

    @Test
    fun `changer de fluide referme l'enregistrement et en ouvre un autre`() {
        noterDe(0, 120)
        val premier = continu.instantane()!!
        val clos = continu.noter(mesure(125, fluide = "R-410A"))!!
        assertEquals(premier.id, clos.id)
        assertEquals("R-32", clos.fluide)
        noterDe(130, 240, fluide = "R-410A")
        val second = continu.instantane()!!
        assertNotEquals(premier.id, second.id)
        assertEquals(0.0, second.points.first().s, 1e-9)
    }

    @Test
    fun `une sonde qui revient reprend la meme courbe, un long silence en ouvre une autre`() {
        noterDe(0, 120)
        assertNull(continu.noter(mesure(120 + 10 * 60)))
        assertNotNull(continu.noter(mesure(120 + 26 * 60)))
    }

    @Test
    fun `supprimer la ligne en cours ne la fait pas revenir`() {
        noterDe(0, 120)
        val id = continu.instantane()!!.id
        assertTrue(continu.estEnCours(id))
        continu.abandonner()
        assertFalse(continu.estEnCours(id))
        assertNull(continu.instantane())
        noterDe(125, 240)
        assertNotEquals(id, continu.instantane()!!.id)
    }

    @Test
    fun `une session de diagnostic n'est pas un enregistrement continu`() {
        val serie = serieEnTexte(listOf(PointSerie(0.0, bp = 9.3)))
        assertFalse(mesure(0).copy(application = "Clim", serie = serie).enContinu)
        assertFalse(mesure(0).enContinu)
    }
}
