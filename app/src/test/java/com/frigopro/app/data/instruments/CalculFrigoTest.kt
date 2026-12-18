package com.frigopro.app.data.instruments

import com.frigopro.app.data.CourbesSaturation
import com.frigopro.app.data.enBarRelatifs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculFrigoTest {

    @Test
    fun `surchauffe sur la rosee, sous-refroidissement sur la bulle`() {
        // R-448A : un mélange à glissement, où se tromper de colonne se voit.
        val (bulleBas, roseeBas) = CourbesSaturation.pressionA("R448A", 0.0)!!
        val (bulleHaut, _) = CourbesSaturation.pressionA("R448A", 40.0)!!
        val b = CalculFrigo.bilan(
            EntreesFrigo(
                fluide = "R448A",
                bpBar = roseeBas.enBarRelatifs(),
                hpBar = bulleHaut.enBarRelatifs(),
                aspirationC = 6.0,
                liquideC = 35.0,
            ),
        )
        assertEquals(0.0, b.evaporationC!!, 0.15)
        assertEquals(40.0, b.condensationC!!, 0.15)
        assertEquals(6.0, b.surchauffeK!!, 0.2)
        assertEquals(5.0, b.sousRefroidissementK!!, 0.2)
        assertTrue(b.glissementNotable)
        assertTrue(bulleBas > roseeBas)
    }

    @Test
    fun `sans pinces, pas d'ecart mais les saturations restent`() {
        val b = CalculFrigo.bilan(EntreesFrigo(fluide = "R32", bpBar = 8.0, hpBar = 25.0))
        assertNull(b.surchauffeK)
        assertTrue(b.evaporationC != null && b.condensationC != null)
        assertEquals((25.0 + 1.01325) / (8.0 + 1.01325), b.tauxCompression!!, 0.01)
    }

    @Test
    fun `une pression hors de la courbe n'est pas extrapolee`() {
        val b = CalculFrigo.bilan(EntreesFrigo(fluide = "R32", bpBar = 300.0))
        assertNull(b.evaporationC)
        assertTrue(b.horsCourbe)
    }

    @Test
    fun `la plage situe un ecart`() {
        val p = Plage(4.0, 8.0)
        assertEquals(Position.BAS, p.position(2.0))
        assertEquals(Position.DANS_LA_CIBLE, p.position(6.0))
        assertEquals(Position.HAUT, p.position(12.0))
    }
}
