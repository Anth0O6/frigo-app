package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentsConnusTest {

    private class Memoire : RangementInstruments {
        var contenu: String? = null
        override fun lire() = contenu
        override fun ecrire(contenu: String) { this.contenu = contenu }
    }

    private fun sonde(adresse: String, nom: String) = InstrumentConnu(
        adresse = adresse, marque = Marque.TESTO, famille = Famille.TESTO_SACP,
        modele = "testo 115i", categorie = Categorie.PINCE, nom = nom,
    )

    @Test
    fun `un instrument renomme survit au redemarrage`() {
        val m = Memoire()
        InstrumentsConnus(m).enregistrer(sonde("AA:01", "Pince aspi").copy(role = Role.ASPIRATION))
        val relu = InstrumentsConnus(m).trouver("AA:01")!!
        assertEquals("Pince aspi", relu.nom)
        assertEquals(Role.ASPIRATION, relu.role)
    }

    @Test
    fun `deux pinces identiques recoivent deux noms et deux couleurs`() {
        val r = InstrumentsConnus(Memoire())
        r.enregistrer(sonde("AA:01", r.nomPropose("testo 115i")).copy(couleur = r.couleurProposee()))
        val nom2 = r.nomPropose("testo 115i")
        assertEquals("testo 115i 2", nom2)
        assertTrue(r.couleurProposee() != r.trouver("AA:01")!!.couleur)
    }

    @Test
    fun `un nom vide reprend le modele, et oublier retire`() {
        val r = InstrumentsConnus(Memoire())
        r.enregistrer(sonde("AA:01", "  "))
        assertEquals("testo 115i", r.trouver("AA:01")!!.nom)
        r.oublier("AA:01")
        assertTrue(r.liste.value.isEmpty())
    }

    @Test
    fun `un registre illisible repart vide plutot que de planter`() {
        val m = Memoire().apply { contenu = "{pas du json" }
        assertTrue(InstrumentsConnus(m).liste.value.isEmpty())
    }
}
