package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les sondes Daikin : la table imprimée, et ce qu'une mesure en dit. */
class DepannageDaikinTest {

    /** Le filet contre une ligne décalée, le défaut du manuel d'où viennent les 60-80 °C. */
    @Test
    fun `la resistance baisse toujours quand la temperature monte`() {
        SondeDaikin.entries.forEach { sonde ->
            sonde.points.zipWithNext().forEach { (a, b) ->
                assertTrue("${sonde.name} à ${b.first} °C", b.first > a.first && b.second < a.second)
            }
        }
    }

    @Test
    fun `les reperes a 25 degres sont 20 et 10 kilo-ohms`() {
        assertEquals(20.0, SondeDaikin.GROUPE.resistanceA(25.0)!!, 1e-6)
        assertEquals(10.0, SondeDaikin.INTERIEUR.resistanceA(25.0)!!, 1e-6)
    }

    /** 21,85 kΩ à 23 °C : une ligne du manuel que la table ne porte pas. */
    @Test
    fun `entre deux lignes la valeur retombe sur le manuel`() {
        assertEquals(21.85, SondeDaikin.GROUPE.resistanceA(23.0)!!, 0.1)
        assertEquals(23.0, SondeDaikin.GROUPE.temperaturePour(21.85)!!, 0.2)
    }

    @Test
    fun `rien n'est extrapole hors de la table`() {
        assertNull(SondeDaikin.GROUPE.resistanceA(110.0))
        assertNull(SondeDaikin.GROUPE.temperaturePour(0.0))
        assertEquals(
            LectureSonde.HorsTable,
            DepannageDaikin.comparer(SondeDaikin.GROUPE, 110.0, 1.0),
        )
    }

    @Test
    fun `une sonde juste est coherente`() {
        assertTrue(
            DepannageDaikin.comparer(SondeDaikin.GROUPE, 10.0, 39.0) is LectureSonde.Coherente,
        )
    }

    /** Le cas du F3 : trop basse en kΩ, la carte croit le tube brûlant. */
    @Test
    fun `une resistance trop basse se lit trop chaud`() {
        val lecture = DepannageDaikin.comparer(SondeDaikin.GROUPE, 10.0, 5.0) as LectureSonde.Ecart
        assertTrue(lecture.tropChaud)
        assertTrue(lecture.lue!! > 55.0)
    }

    @Test
    fun `une sonde coupee ou en court-circuit n'a pas de temperature`() {
        val coupee = DepannageDaikin.comparer(SondeDaikin.GROUPE, 10.0, 5000.0) as LectureSonde.Ecart
        assertNull(coupee.lue)
        assertTrue(!coupee.tropChaud)
        val court = DepannageDaikin.comparer(SondeDaikin.GROUPE, 10.0, 0.0) as LectureSonde.Ecart
        assertNull(court.lue)
        assertTrue(court.tropChaud)
    }
}
