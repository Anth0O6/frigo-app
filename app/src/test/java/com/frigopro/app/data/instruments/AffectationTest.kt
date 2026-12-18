package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AffectationTest {

    private fun instrument(adresse: String, categorie: Categorie, role: Role = Role.LIBRE) = InstrumentConnu(
        adresse = adresse, marque = Marque.ELITECH, famille = Famille.ELITECH_EMG,
        modele = adresse, categorie = categorie, nom = adresse, role = role,
    )

    private fun lecture(vararg mesures: Pair<Grandeur, Double>) =
        Lecture(mesures = mesures.map { Mesure(it.first, it.second) })

    private val manifold = instrument("MANI", Categorie.MANIFOLD)
    private val lecturesManifold = lecture(
        Grandeur.BASSE_PRESSION to 8.0, Grandeur.HAUTE_PRESSION to 25.0,
        Grandeur.TEMPERATURE_1 to 10.0, Grandeur.TEMPERATURE_2 to 35.0,
    )

    @Test
    fun `un manifold seul remplit ses quatre postes comme son ecran`() {
        val a = Affectation.automatique(listOf(manifold), mapOf("MANI" to lecturesManifold))
        assertEquals(Source("MANI", Grandeur.BASSE_PRESSION), a[Poste.BP])
        assertEquals(Source("MANI", Grandeur.TEMPERATURE_1), a[Poste.ASPIRATION])
        assertEquals(Source("MANI", Grandeur.TEMPERATURE_2), a[Poste.LIQUIDE])
        assertNull(a[Poste.REPRISE])
    }

    @Test
    fun `une pince nommee pour l'aspiration l'emporte sur celle du manifold`() {
        val pince = instrument("PINCE", Categorie.PINCE, Role.ASPIRATION)
        val a = Affectation.automatique(
            listOf(manifold, pince),
            mapOf("MANI" to lecturesManifold, "PINCE" to lecture(Grandeur.TEMPERATURE to 12.0)),
        )
        assertEquals(Source("PINCE", Grandeur.TEMPERATURE), a[Poste.ASPIRATION])
        assertEquals(Source("MANI", Grandeur.TEMPERATURE_2), a[Poste.LIQUIDE])
    }

    @Test
    fun `deux manos remplissent BP et HP d'apres leur role`() {
        val bas = instrument("BAS", Categorie.MANO, Role.ASPIRATION)
        val haut = instrument("HAUT", Categorie.MANO, Role.LIQUIDE)
        val a = Affectation.automatique(
            listOf(bas, haut),
            mapOf(
                "BAS" to lecture(Grandeur.PRESSION to 8.0, Grandeur.TEMPERATURE to 11.0),
                "HAUT" to lecture(Grandeur.PRESSION to 25.0, Grandeur.TEMPERATURE to 34.0),
            ),
        )
        assertEquals(Source("BAS", Grandeur.PRESSION), a[Poste.BP])
        assertEquals(Source("HAUT", Grandeur.PRESSION), a[Poste.HP])
        assertEquals(Source("BAS", Grandeur.TEMPERATURE), a[Poste.ASPIRATION])
    }

    @Test
    fun `un instrument muet ne remplit rien`() {
        val a = Affectation.automatique(listOf(manifold), emptyMap())
        assertEquals(emptyMap<Poste, Source>(), a)
    }
}
