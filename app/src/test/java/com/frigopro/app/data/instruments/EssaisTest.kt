package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EssaisTest {

    @Test
    fun `une baisse due au refroidissement n'est pas une fuite`() {
        // 40 bar à 30 °C, puis l'ombre : 25 °C. Le gaz perd sans rien fuir.
        val finSansFuite = (40.0 + 1.01325) * (25 + 273.15) / (30 + 273.15) - 1.01325
        val r = EssaiPression.analyser(
            listOf(PointPression(0.0, 40.0, 30.0), PointPression(3600.0, finSansFuite, 25.0)),
            seuilBar = 0.10,
        )!!
        assertTrue(r.perteBruteBar < -0.6)
        assertEquals(0.0, r.perteCompenseeBar, 0.01)
        assertTrue(r.etanche)
        assertEquals(60, r.dureeMinutes)
    }

    @Test
    fun `une vraie perte au-dela du seuil est une fuite`() {
        val r = EssaiPression.analyser(
            listOf(PointPression(0.0, 40.0, 20.0), PointPression(1800.0, 39.6, 20.0)),
            seuilBar = 0.10,
        )!!
        assertEquals(-0.4, r.perteCompenseeBar, 1e-9)
        assertFalse(r.etanche)
    }

    @Test
    fun `sans temperature, la perte brute fait foi`() {
        val r = EssaiPression.analyser(listOf(PointPression(0.0, 10.0), PointPression(60.0, 9.95)), 0.10)!!
        assertFalse(r.temperatureCompensee)
        assertEquals(-0.05, r.perteCompenseeBar, 1e-9)
    }

    @Test
    fun `le temps restant suit une descente exponentielle`() {
        val points = (0..120 step 5).map { t -> PointVide(t.toDouble(), EssaiVide.descente(20_000.0, 60.0, t.toDouble())) }
        val reste = EssaiVide.secondesRestantes(points, 500.0)!!
        // 20 000 → 500 µm demande 60 × ln(40) ≈ 221 s depuis le départ.
        assertEquals(60 * kotlin.math.ln(40.0) - 120, reste, 2.0)
    }

    @Test
    fun `aucun compte a rebours quand le vide ne descend plus`() {
        val points = (0..120 step 5).map { PointVide(it.toDouble(), 800.0) }
        assertNull(EssaiVide.secondesRestantes(points, 500.0))
    }

    @Test
    fun `une remontee qui se couche est de l'humidite, une droite est une fuite`() {
        val couchee = (0..600 step 30).map { t -> PointVide(t.toDouble(), 400 + 300 * (1 - kotlin.math.exp(-t / 100.0))) }
        assertEquals(Allure.STABILISEE, EssaiVide.analyserRemontee(couchee, 1000.0)!!.allure)
        val droite = (0..600 step 30).map { t -> PointVide(t.toDouble(), 400 + t.toDouble()) }
        val r = EssaiVide.analyserRemontee(droite, 1000.0)!!
        assertEquals(Allure.CONTINUE, r.allure)
        assertFalse(r.tenu)
    }
}
