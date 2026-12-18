package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TramesElitechTest {

    /** Les trois trames relevées dans Elitech Tools, contrôle compris. */
    @Test
    fun `les commandes retombent sur les trames de l'application Elitech`() {
        assertEquals("aa5500110400000001007900050619" + "0d0a", TramesElitech.demarrerEnvoi(0x0400).hex())
        assertEquals("aa550011040000000200030010" + "10bd0d0a", TramesElitech.lireRegistres(0x0400, 0x0003, 0x0010).hex())
        assertEquals("aa5500110400000002" + "0fa00009ec8f0d0a", TramesElitech.lireRegistres(0x0400, 0x0FA0, 9).hex())
    }

    @Test
    fun `le CRC Modbus de la trame de demarrage`() {
        assertEquals(0x0619, Crc16Modbus.calculer(hexEnOctets("AA550011040000000100790005")))
    }

    private fun s16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun u32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    /** Une trame de mesure : en-tête, fonction 04, puis les données posées à partir de l'octet 9. */
    private fun mesure(type: Int, donnees: ByteArray) = TramesElitech.trame(type, TramesElitech.FONCTION_MESURE, donnees)

    private fun donnees(taille: Int, vararg champs: Pair<Int, ByteArray>): ByteArray {
        val d = ByteArray(taille)
        for ((offsetTrame, octets) in champs) octets.copyInto(d, offsetTrame - 9)
        return d
    }

    @Test
    fun `un EMG-40V Pro donne pressions, pinces, vide et fluide`() {
        val d = donnees(
            48,
            15 to s16(1205), // 120,5 psi
            17 to s16(123), // 12,3 °C
            19 to s16(3500),
            21 to s16(-15), // -1,5 °C
            23 to "R32".toByteArray(),
            33 to u32(450),
            39 to u32(134_217_728),
        )
        val l = TramesElitech.lire(Famille.ELITECH_EMG, mesure(0x0132, d))
        assertEquals(120.5 * Unites.BAR_PAR_PSI, l.valeur(Grandeur.BASSE_PRESSION)!!, 1e-9)
        assertEquals(350.0 * Unites.BAR_PAR_PSI, l.valeur(Grandeur.HAUTE_PRESSION)!!, 1e-9)
        assertEquals(12.3, l.valeur(Grandeur.TEMPERATURE_1)!!, 1e-9)
        assertEquals(-1.5, l.valeur(Grandeur.TEMPERATURE_2)!!, 1e-9)
        assertEquals(450.0, l.valeur(Grandeur.VIDE)!!, 1e-9)
        assertNull("un poids hors gamme n'est pas un poids nul", l.valeur(Grandeur.POIDS))
        assertEquals("R32", l.fluide)
    }

    @Test
    fun `un code au-dessus de 32757 est une anomalie et non une mesure`() {
        val d = donnees(40, 9 to s16(1000), 11 to s16(32767), 13 to "R410A".toByteArray())
        val l = TramesElitech.lire(Famille.ELITECH_DMG, mesure(0x0120, d))
        assertEquals(100.0 * Unites.BAR_PAR_PSI, l.valeur(Grandeur.BASSE_PRESSION)!!, 1e-9)
        assertNull(l.valeur(Grandeur.HAUTE_PRESSION))
        assertEquals(Anomalie.ABSENTE, l.anomalies[Grandeur.HAUTE_PRESSION])
    }

    @Test
    fun `une trame qui n'est pas une mesure ne dit rien`() {
        val l = TramesElitech.lire(Famille.ELITECH_EMG, TramesElitech.demarrerEnvoi(0x0132))
        assertTrue(l.vide)
    }

    @Test
    fun `l'assembleur recolle une trame decoupee et jette le bruit`() {
        val trame = mesure(0x0132, ByteArray(48))
        val a = AssembleurElitech()
        val bruit = byteArrayOf(0x01, 0x02, 0xAA.toByte(), 0x00)
        assertTrue(a.ajouter(bruit + trame.copyOfRange(0, 20)).isEmpty())
        assertTrue(a.ajouter(trame.copyOfRange(20, 40)).isEmpty())
        val sorties = a.ajouter(trame.copyOfRange(40, trame.size))
        assertEquals(1, sorties.size)
        assertEquals(trame.hex(), sorties[0].hex())
    }

    @Test
    fun `une trame au controle faux est ecartee`() {
        val trame = mesure(0x0132, ByteArray(48)).also { it[20] = 9 }
        assertTrue(AssembleurElitech().ajouter(trame).isEmpty())
    }

    private fun ByteArray.hex() = enHex().replace(" ", "").lowercase()
}
