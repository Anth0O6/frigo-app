package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TramesTestoTest {

    /** Les trames relevées en exécutant la bibliothèque native de testo Smart. */
    @Test
    fun `les messages retombent sur ceux de testo Smart`() {
        assertEquals("560003000000" + "0c69023e81", TramesTesto.connecter().hex())
        assertEquals("200100000000" + "3abb", TramesTesto.endianness().hex())
        assertEquals("110400000000" + "f29a", TramesTesto.abonner(4).hex())
    }

    private fun f32(v: Float) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array()
    private fun u32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    @Test
    fun `une notification de sonde donne sa grandeur`() {
        val charge = TramesTesto.chaine("DeviceParam.LineTemperature") + f32(7.25f) + byteArrayOf(0, 1)
        val l = TramesTesto.lireNotification(charge)
        assertEquals(7.25, l.valeur(Grandeur.TEMPERATURE)!!, 1e-6)
    }

    @Test
    fun `la notification d'un manifold donne ses canaux`() {
        fun entree(canal: Int, v: Float) = u32(canal) + f32(v) + byteArrayOf(0, 0)
        val charge = TramesTesto.chaine("Measurement.Values") + u32(3) +
            entree(0x01, 8.5f) + entree(0x02, 2_450_000f) + entree(0x03, 12f)
        val l = TramesTesto.lireNotification(charge)
        assertEquals(8.5, l.valeur(Grandeur.BASSE_PRESSION)!!, 1e-6)
        assertEquals("des pascals ramenés en bar", 24.5, l.valeur(Grandeur.HAUTE_PRESSION)!!, 1e-6)
        assertEquals(12.0, l.valeur(Grandeur.TEMPERATURE_1)!!, 1e-6)
    }

    @Test
    fun `l'assembleur recolle un message en plusieurs paquets`() {
        val charge = TramesTesto.chaine("Temperature") + f32(21f) + byteArrayOf(0, 1)
        val message = TramesTesto.message(TramesTesto.Type.NOTIFICATION, 9, charge)
        val a = AssembleurTesto()
        assertTrue(a.ajouter(message.copyOfRange(0, 10)).isEmpty())
        val sorties = a.ajouter(message.copyOfRange(10, message.size))
        assertEquals(1, sorties.size)
        assertEquals(TramesTesto.Type.NOTIFICATION, sorties[0].typeConnu)
        assertEquals(charge.hex(), sorties[0].charge.hex())
    }

    @Test
    fun `le pilote testo s'abonne propriete par propriete quand rien n'arrive`() {
        val pilote = PiloteTesto("T115i")
        assertTrue(pilote.relance(1_000).isEmpty())
        assertEquals(2, pilote.relance(5_000).size)
    }

    private fun ByteArray.hex() = enHex().replace(" ", "").lowercase()
}
