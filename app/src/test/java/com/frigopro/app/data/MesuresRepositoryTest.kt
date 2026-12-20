package com.frigopro.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MesuresRepositoryTest {

    private class FauxServiceMeteo(
        var reponse: ResultatMeteo = ResultatMeteo.Reussi(METEO),
        var lieu: LieuGeocode? = null,
    ) : ServiceMeteo {
        val demandes = mutableListOf<Position>()
        val adresses = mutableListOf<String>()

        override suspend fun meteo(position: Position, instant: Instant): ResultatMeteo {
            demandes += position
            return reponse
        }

        override suspend fun localiser(adresse: String): LieuGeocode? {
            adresses += adresse
            return lieu
        }
    }

    private val dao = FauxMesureEnregistreeDao()
    private val service = FauxServiceMeteo()
    private val depot = MesuresRepository(dao, service) { Instant.parse("2026-12-19T10:00:30Z") }

    @Test
    fun `la position du telephone l'emporte sur l'adresse`() = runTest {
        val r = depot.enregistrer(MESURE, meteo = true, position = Position(45.75, 4.83), adresseRepli = "Lyon")

        assertNull(r.raisonSansMeteo)
        assertEquals(OrigineLieu.TELEPHONE, r.mesure.origineLieu)
        assertEquals(8.0, dao.contenu.single().meteoTemperatureC!!, 0.0)
        assertTrue("l'adresse n'est pas demandée", service.adresses.isEmpty())
    }

    @Test
    fun `sans position, l'adresse du client donne le lieu`() = runTest {
        service.lieu = LieuGeocode(Position(45.70, 4.88), "12 Avenue Jean Jaurès 69200 Vénissieux")

        val r = depot.enregistrer(MESURE, meteo = true, position = null, adresseRepli = "12 av Jean Jaurès, Vénissieux")

        assertEquals(OrigineLieu.ADRESSE, r.mesure.origineLieu)
        assertEquals("12 Avenue Jean Jaurès 69200 Vénissieux", r.mesure.lieu)
        assertEquals(Position(45.70, 4.88), service.demandes.single())
        assertTrue(dao.contenu.single().aMeteo)
    }

    /** Au fond d'une chambre froide, la mesure s'écrit quand même : la météo se rattrape. */
    @Test
    fun `sans reseau la mesure est ecrite, sans meteo, et le dit`() = runTest {
        service.reponse = ResultatMeteo.Echec(RaisonMeteo.PAS_DE_RESEAU)

        val r = depot.enregistrer(MESURE, meteo = true, position = Position(45.75, 4.83), adresseRepli = "")

        assertEquals(RaisonMeteo.PAS_DE_RESEAU, r.raisonSansMeteo)
        val ecrite = dao.contenu.single()
        assertEquals(9.4, ecrite.bpBar!!, 0.0)
        assertNull(ecrite.meteoTemperatureC)
        assertEquals("le lieu est gardé pour rattraper", 45.75, ecrite.latitude!!, 0.0)
    }

    @Test
    fun `la meteo se rattrape sur une mesure qui ne l'avait pas`() = runTest {
        service.reponse = ResultatMeteo.Echec(RaisonMeteo.PAS_DE_RESEAU)
        depot.enregistrer(MESURE, meteo = true, position = Position(45.75, 4.83), adresseRepli = "")
        service.reponse = ResultatMeteo.Reussi(METEO)

        val r = depot.reessayerMeteo(MESURE.id)!!

        assertNull(r.raisonSansMeteo)
        assertEquals(8.0, dao.contenu.single().meteoTemperatureC!!, 0.0)
    }

    @Test
    fun `sans meteo demandee rien ne sort du telephone`() = runTest {
        val r = depot.enregistrer(MESURE, meteo = false, position = Position(45.75, 4.83), adresseRepli = "Lyon")

        assertNull(r.raisonSansMeteo)
        assertTrue(service.demandes.isEmpty())
        assertTrue(service.adresses.isEmpty())
        assertNull("la position n'est pas gardée non plus", dao.contenu.single().latitude)
    }

    @Test
    fun `ni position ni adresse, la mesure reste et le lieu manque`() = runTest {
        val r = depot.enregistrer(MESURE, meteo = true, position = null, adresseRepli = "")

        assertEquals(RaisonMeteo.SANS_LIEU, r.raisonSansMeteo)
        assertEquals(1, dao.contenu.size)
    }

    @Test
    fun `une adresse introuvable est gardee pour plus tard`() = runTest {
        val r = depot.enregistrer(MESURE, meteo = true, position = null, adresseRepli = "Lieu-dit les Granges")

        assertEquals(RaisonMeteo.LIEU_INTROUVABLE, r.raisonSansMeteo)
        assertEquals("Lieu-dit les Granges", dao.contenu.single().lieu)
    }

    private companion object {
        val MESURE = MesureEnregistree(id = "m-1", prisLe = Instant.parse("2026-12-19T10:00:00Z"), fluide = "R32", mode = "Froid", bpBar = 9.4)
        val METEO = ReleveMeteo(8.0, 82.0, 985.8, 5.8, 172.0, 99.0, "cloudy", Instant.parse("2026-12-19T10:00:00Z"))
    }
}
