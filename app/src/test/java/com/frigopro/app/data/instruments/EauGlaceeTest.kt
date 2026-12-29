package com.frigopro.app.data.instruments

import com.frigopro.app.data.Caloporteur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EauGlaceeTest {

    private val tiede = ReleveEau(allerC = 7.0, repriseC = 26.0, soufflageC = 24.0)

    private fun premiere(r: ReleveEau) = MoteurEauGlacee.analyser(r).pistes.firstOrNull()?.cause
    private fun causes(r: ReleveEau) = MoteurEauGlacee.analyser(r).pistes.map { it.cause }

    @Test
    fun `une vanne sans tension en demande designe la commande et non le moteur`() {
        val r = tiede.copy(observations = mapOf(ObservationEau.DEMANDE to true, ObservationEau.VANNE_ALIMENTEE to false))
        assertEquals(CauseEau.VANNE_SANS_ORDRE, premiere(r))
        assertFalse(CauseEau.MOTEUR_VANNE in causes(r))
    }

    @Test
    fun `une vanne sous tension dont l'index ne bouge pas designe son moteur`() {
        val r = tiede.copy(observations = mapOf(ObservationEau.VANNE_ALIMENTEE to true, ObservationEau.MOTEUR_BOUGE to false))
        val piste = MoteurEauGlacee.analyser(r).pistes.first()
        assertEquals(CauseEau.MOTEUR_VANNE, piste.cause)
        assertEquals(Confiance.FORTE, piste.confiance)
    }

    @Test
    fun `un moteur qui bouge sans que l'eau passe designe le corps de vanne`() {
        val r = tiede.copy(
            observations = mapOf(
                ObservationEau.VANNE_ALIMENTEE to true,
                ObservationEau.MOTEUR_BOUGE to true,
                ObservationEau.EAU_PASSE to false,
            ),
        )
        assertEquals(listOf(CauseEau.CORPS_VANNE), causes(r))
    }

    @Test
    fun `un grand ecart d'eau et peu de froid dans l'air designent le debit`() {
        val r = tiede.copy(retourC = 17.0, observations = mapOf(ObservationEau.EAU_PASSE to true))
        assertEquals(CauseEau.DEBIT_UNITE, premiere(r))
    }

    @Test
    fun `une eau qui arrive tiede designe la production et non l'unite`() {
        val r = ReleveEau(allerC = 15.0, retourC = 18.0, repriseC = 26.0, soufflageC = 22.0)
        assertEquals(CauseEau.PRODUCTION, premiere(r))
    }

    @Test
    fun `en chauffage une eau trop froide designe la production et une eau chaude est normale`() {
        val froide = ReleveEau(chauffage = true, allerC = 28.0, retourC = 25.0, repriseC = 19.0, soufflageC = 23.0)
        assertEquals(CauseEau.PRODUCTION, premiere(froide))
        val normale = ReleveEau(chauffage = true, allerC = 45.0, retourC = 40.0, repriseC = 20.0, soufflageC = 35.0)
        assertTrue(MoteurEauGlacee.analyser(normale).constats.all { it.position == Position.DANS_LA_CIBLE })
        assertTrue(causes(normale).isEmpty())
    }

    @Test
    fun `une vanne qui laisse passer sans ordre explique une unite qui ne s'arrete pas`() {
        val r = ReleveEau(
            symptome = SymptomeEau.NE_S_ARRETE_PAS,
            observations = mapOf(ObservationEau.VANNE_ALIMENTEE to false, ObservationEau.EAU_PASSE to true),
        )
        assertEquals(listOf(CauseEau.VANNE_PASSANTE), causes(r))
    }

    @Test
    fun `un filtre a eau sale et un grand ecart designent le debit du groupe`() {
        val r = ReleveEau(
            symptome = SymptomeEau.DEFAUT_DEBIT,
            allerC = 6.0,
            retourC = 15.0,
            observations = mapOf(ObservationEau.POMPE to true, ObservationEau.FILTRE_EAU to false),
        )
        assertEquals(CauseEau.DEBIT_GROUPE, premiere(r))
        assertFalse(CauseEau.CONTROLEUR_DEBIT in causes(r))
    }

    @Test
    fun `le sous-refroidissement separe un manque de fluide d'un evaporateur emboue`() {
        val base = ReleveEau(symptome = SymptomeEau.DEFAUT_ANTIGEL, allerC = 8.0, retourC = 12.0, caloporteur = Caloporteur.EAU_GLYCOLEE_MEG_30)
        val manque = base.copy(bilan = BilanFrigo(evaporationC = -4.0, surchauffeK = 14.0, sousRefroidissementK = 1.0))
        val emboue = base.copy(bilan = BilanFrigo(evaporationC = -4.0, surchauffeK = 6.0, sousRefroidissementK = 5.0))
        assertEquals(CauseEau.MANQUE_FLUIDE, premiere(manque))
        assertEquals(CauseEau.ECHANGEUR_ENCRASSE, premiere(emboue))
    }

    @Test
    fun `un debit trop faible passe devant un evaporateur emboue`() {
        val a = MoteurEauGlacee.analyser(
            ReleveEau(
                symptome = SymptomeEau.DEFAUT_ANTIGEL,
                allerC = 6.0,
                retourC = 15.0,
                bilan = BilanFrigo(evaporationC = -2.0, surchauffeK = 6.0, sousRefroidissementK = 5.0),
            ),
        )
        assertEquals(CauseEau.DEBIT_GROUPE, a.pistes.first().cause)
        assertTrue(a.pistes.none { it.cause == CauseEau.ECHANGEUR_ENCRASSE && it.confiance == Confiance.FORTE })
    }

    @Test
    fun `une evaporation negative alerte sans glycol et pas avec`() {
        val r = ReleveEau(symptome = SymptomeEau.EAU_TIEDE, allerC = 7.0, bilan = BilanFrigo(evaporationC = -2.0))
        assertTrue(MoteurEauGlacee.analyser(r).alertes.single().contains("geler"))
        assertTrue(MoteurEauGlacee.analyser(r.copy(caloporteur = Caloporteur.EAU_GLYCOLEE_MPG_30)).alertes.isEmpty())
    }

    @Test
    fun `des sondes inversees se disent au lieu de donner un ecart`() {
        val a = MoteurEauGlacee.analyser(ReleveEau(allerC = 12.0, retourC = 7.0))
        assertEquals(1, a.alertes.size)
        assertTrue(a.constats.none { it.indicateur == IndicateurEau.ECART_EAU })
    }

    @Test
    fun `le debit se juge contre la puissance de la plaque`() {
        // 58 kW sur 5 K demandent dix mètres cubes d'eau par heure.
        val a = MoteurEauGlacee.analyser(
            ReleveEau(symptome = SymptomeEau.DEFAUT_DEBIT, allerC = 7.0, retourC = 12.0, debitM3h = 5.0, puissancePlaqueKw = 58.0),
        )
        assertEquals(10.0, a.debitAttenduM3h!!, 0.05)
        assertEquals(29.0, a.puissanceKw!!, 0.1)
        assertEquals(50.0, a.constats.single { it.indicateur == IndicateurEau.DEBIT }.valeur, 1.0)
        assertNull(MoteurEauGlacee.analyser(ReleveEau(debitM3h = 5.0)).debitAttenduM3h)
    }

    @Test
    fun `rien de releve ne propose aucune piste mais dit par ou commencer`() {
        SymptomeEau.entries.forEach { s ->
            val a = MoteurEauGlacee.analyser(ReleveEau(symptome = s))
            assertTrue(s.name, a.pistes.isEmpty())
            assertTrue(s.name, a.aObserver.isNotEmpty())
        }
    }

    @Test
    fun `chaque cause peut sortir et ses indices sont du bon cote`() {
        CauseEau.entries.forEach { c ->
            assertTrue(c.name, c.cles.isNotEmpty())
            assertTrue(c.name, c.cles.all { it in c.mesures.keys || it in c.observations.keys })
            assertEquals(c.name, 1, c.symptomes.map { it.cote }.toSet().size)
            assertTrue(c.name, c.observations.keys.all { it.cote == c.symptomes.first().cote })
        }
    }
}
