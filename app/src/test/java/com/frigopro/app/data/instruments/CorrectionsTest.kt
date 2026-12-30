package com.frigopro.app.data.instruments

import com.frigopro.app.ui.Nombres
import com.frigopro.app.ui.instruments.arrondirDecalage
import com.frigopro.app.ui.instruments.messageZero
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionsTest {

    private class Memoire : RangementInstruments {
        var contenu: String? = null
        override fun lire() = contenu
        override fun ecrire(contenu: String) { this.contenu = contenu }
    }

    private fun manifold() = InstrumentConnu(
        adresse = "AA:01", marque = Marque.ELITECH, famille = Famille.TESTO_SACP,
        modele = "EMG-40V", categorie = Categorie.MANIFOLD, nom = "Manifold",
    )

    private fun lecture(vararg m: Pair<Grandeur, Double>) = Lecture(mesures = m.map { Mesure(it.first, it.second) })

    @Test
    fun `un decalage ne touche que sa grandeur, et la valeur lue reste connue`() {
        val etat = EtatInstrument(
            EtatLiaison.CONNECTE,
            lecture(Grandeur.TEMPERATURE_1 to 4.8, Grandeur.TEMPERATURE_2 to 30.0),
            decalages = mapOf(Grandeur.TEMPERATURE_1 to 0.3),
        )
        assertEquals(5.1, etat.lectureUtile.valeur(Grandeur.TEMPERATURE_1)!!, 1e-9)
        assertEquals(30.0, etat.lectureUtile.valeur(Grandeur.TEMPERATURE_2)!!, 1e-9)
        assertEquals(4.8, etat.brute.valeur(Grandeur.TEMPERATURE_1)!!, 1e-9)
    }

    @Test
    fun `le zero ramene chaque pression a rien et ne touche pas aux temperatures`() {
        val brute = lecture(Grandeur.BASSE_PRESSION to 0.07, Grandeur.HAUTE_PRESSION to -0.12, Grandeur.TEMPERATURE_1 to 21.0)
        val zero = Corrections.zero(brute)
        val apres = Corrections.appliquer(brute, zero.decalages)
        assertEquals(0.0, apres.valeur(Grandeur.BASSE_PRESSION)!!, 1e-9)
        assertEquals(0.0, apres.valeur(Grandeur.HAUTE_PRESSION)!!, 1e-9)
        assertEquals(21.0, apres.valeur(Grandeur.TEMPERATURE_1)!!, 1e-9)
        assertTrue(zero.refusees.isEmpty())
    }

    @Test
    fun `un capteur sous pression ou au vide refuse le zero`() {
        val zero = Corrections.zero(lecture(Grandeur.BASSE_PRESSION to 0.05, Grandeur.HAUTE_PRESSION to 24.0))
        assertEquals(setOf(Grandeur.BASSE_PRESSION), zero.decalages.keys)
        assertEquals(Grandeur.HAUTE_PRESSION, zero.refusees.single().grandeur)
        assertTrue(Corrections.zero(lecture(Grandeur.PRESSION to -1.0)).decalages.isEmpty())
        assertEquals(
            "Capteur remis à zéro. Pas de zéro sur : haute pression à 24 bar. Ouvrez le capteur à l'air libre.",
            messageZero(1, zero.refusees),
        )
    }

    @Test
    fun `le vide ne se decale pas`() {
        assertTrue(!Corrections.corrigeable(Grandeur.VIDE))
        assertTrue(Corrections.zero(lecture(Grandeur.VIDE to 0.2)).decalages.isEmpty())
    }

    @Test
    fun `les decalages survivent au redemarrage, se remplacent et se retirent`() {
        val m = Memoire()
        val registre = InstrumentsConnus(m)
        registre.enregistrer(manifold())
        registre.decaler("AA:01", mapOf(Grandeur.BASSE_PRESSION to -0.07, Grandeur.TEMPERATURE_1 to 0.3))
        registre.decaler("AA:01", mapOf(Grandeur.BASSE_PRESSION to -0.05))
        registre.vu("AA:01", 12)
        assertEquals(
            mapOf(Grandeur.BASSE_PRESSION to -0.05, Grandeur.TEMPERATURE_1 to 0.3),
            InstrumentsConnus(m).trouver("AA:01")!!.decalages,
        )
        registre.decaler("AA:01", mapOf(Grandeur.TEMPERATURE_1 to 0.0))
        assertEquals(setOf(Grandeur.BASSE_PRESSION), InstrumentsConnus(m).trouver("AA:01")!!.decalages.keys)
    }

    @Test
    fun `un registre d'avant les decalages se relit sans en inventer`() {
        val m = Memoire()
        InstrumentsConnus(m).enregistrer(manifold())
        assertTrue("decalages" !in m.contenu!!)
        assertTrue(InstrumentsConnus(m).trouver("AA:01")!!.decalages.isEmpty())
    }

    @Test
    fun `les crans ne laissent pas de traine, et un zero s'ecrit sans signe`() {
        assertEquals(0.3, arrondirDecalage(0.1 + 0.2, Grandeur.TEMPERATURE), 0.0)
        assertEquals(-0.07, arrondirDecalage(-0.0712, Grandeur.PRESSION), 0.0)
        assertEquals("0", Nombres.enTexte(-0.001, 2))
        assertEquals("0", Nombres.enTexte(-0.2, 0))
        assertEquals("-0,1", Nombres.enTexte(-0.1, 2))
    }
}
