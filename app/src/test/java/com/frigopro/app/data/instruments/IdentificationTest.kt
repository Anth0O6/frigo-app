package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentificationTest {

    @Test
    fun `l'EMG-40V Pro se reconnait a son code constructeur`() {
        // Drapeaux, puis la structure constructeur : longueur 5, type FF, le code 0x0132 et deux octets de plus.
        val pub = hexEnOctets("02010605FF013201000809454D472D343056")
        val i = Identification.identifier("EMG-40V", pub)!!
        assertEquals(Marque.ELITECH, i.marque)
        assertEquals(Famille.ELITECH_EMG, i.famille)
        assertEquals(0x0132, i.codeType)
    }

    @Test
    fun `une sonde testo se reconnait a son nom`() {
        val i = Identification.identifier("T115i", null)!!
        assertEquals(Marque.TESTO, i.marque)
        assertEquals(Categorie.PINCE, i.categorie)
    }

    @Test
    fun `un appareil quelconque n'est pas un instrument`() {
        assertNull(Identification.identifier("Galaxy Buds", hexEnOctets("020106")))
    }
}
