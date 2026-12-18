package com.frigopro.app.data.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticTest {

    private val froidPositif = Cibles.pour(Detendeur.THERMOSTATIQUE, Application.POSITIF)

    private fun analyser(vararg v: Pair<Indicateur, Double>, tendances: Tendances = Tendances()) =
        MoteurDiagnostic.analyser(mapOf(*v), froidPositif, tendances)

    @Test
    fun `un manque de fluide complet arrive en tete et en piste forte`() {
        val a = analyser(
            Indicateur.SURCHAUFFE to 15.0,
            Indicateur.SOUS_REFROIDISSEMENT to 0.5,
            Indicateur.APPROCHE_EVAPORATEUR to 16.0,
            Indicateur.APPROCHE_CONDENSEUR to 4.0,
        )
        assertEquals(CauseType.MANQUE_FLUIDE, a.pistes.first().cause)
        assertEquals(Confiance.FORTE, a.pistes.first().confiance)
    }

    @Test
    fun `le sous-refroidissement separe un filtre colmate d'un manque de fluide`() {
        val a = analyser(
            Indicateur.SURCHAUFFE to 15.0,
            Indicateur.SOUS_REFROIDISSEMENT to 12.0,
            Indicateur.APPROCHE_EVAPORATEUR to 16.0,
            Indicateur.APPROCHE_CONDENSEUR to 12.0,
        )
        assertEquals(CauseType.RESTRICTION_LIQUIDE, a.pistes.first().cause)
        assertTrue(a.pistes.none { it.cause == CauseType.MANQUE_FLUIDE && it.score > a.pistes.first().score })
    }

    @Test
    fun `l'approche evaporateur distingue un evaporateur encrasse d'un detendeur trop ouvert`() {
        val encrasse = analyser(
            Indicateur.SURCHAUFFE to 2.0,
            Indicateur.APPROCHE_EVAPORATEUR to 16.0,
            Indicateur.ECART_AIR to 10.0,
        )
        assertEquals(CauseType.EVAPORATEUR_AIR, encrasse.pistes.first().cause)

        val ouvert = analyser(
            Indicateur.SURCHAUFFE to 2.0,
            Indicateur.SOUS_REFROIDISSEMENT to 5.0,
            Indicateur.APPROCHE_EVAPORATEUR to 3.0,
        )
        assertEquals(CauseType.DETENDEUR_OUVERT, ouvert.pistes.first().cause)
    }

    @Test
    fun `un compresseur fatigue se voit aux deux approches et au taux`() {
        val a = analyser(
            Indicateur.APPROCHE_EVAPORATEUR to 2.0,
            Indicateur.APPROCHE_CONDENSEUR to 4.0,
            Indicateur.TAUX_COMPRESSION to 1.8,
        )
        assertEquals(CauseType.COMPRESSEUR, a.pistes.first().cause)
    }

    @Test
    fun `tout dans les cibles ne propose aucune piste et le dit`() {
        val a = analyser(
            Indicateur.SURCHAUFFE to 6.0,
            Indicateur.SOUS_REFROIDISSEMENT to 5.0,
            Indicateur.APPROCHE_EVAPORATEUR to 8.0,
        )
        assertTrue(a.pistes.isEmpty())
        assertTrue(a.toutDansLesCibles)
    }

    @Test
    fun `un releve muet ne dit rien, pas meme que tout va bien`() {
        val a = analyser()
        assertTrue(a.pistes.isEmpty())
        assertFalse(a.toutDansLesCibles)
    }

    @Test
    fun `un indicateur absent ne compte ni pour ni contre, et il est reclame`() {
        val a = analyser(Indicateur.SURCHAUFFE to 15.0, Indicateur.SOUS_REFROIDISSEMENT to 0.5)
        assertEquals(CauseType.MANQUE_FLUIDE, a.pistes.first().cause)
        assertNotEquals(Confiance.FORTE, a.pistes.first().confiance)
        assertTrue(Indicateur.APPROCHE_EVAPORATEUR in a.manquants)
        assertTrue(Indicateur.APPROCHE_CONDENSEUR in a.manquants)
    }

    @Test
    fun `une signature faite de valeurs dans la cible ne designe pas une panne`() {
        // Seul le sous-refroidissement « dans la cible » soutiendrait le détendeur fermé.
        val a = analyser(Indicateur.SOUS_REFROIDISSEMENT to 5.0)
        assertTrue(a.pistes.isEmpty())
    }

    @Test
    fun `le pompage ne sort que des courbes`() {
        val sans = analyser(Indicateur.SURCHAUFFE to 6.0)
        assertTrue(sans.pistes.none { it.cause == CauseType.POMPAGE })
        val avec = analyser(Indicateur.SURCHAUFFE to 6.0, tendances = Tendances(pompage = true))
        assertEquals(CauseType.POMPAGE, avec.pistes.first().cause)
    }

    @Test
    fun `la plage depend du detendeur`() {
        val sh = mapOf(Indicateur.SURCHAUFFE to 10.0, Indicateur.SOUS_REFROIDISSEMENT to 5.0)
        val electronique = MoteurDiagnostic.analyser(sh, Cibles.pour(Detendeur.ELECTRONIQUE, Application.POSITIF))
        val capillaire = MoteurDiagnostic.analyser(sh, Cibles.pour(Detendeur.CAPILLAIRE, Application.POSITIF))
        assertTrue(electronique.pistes.isNotEmpty())
        assertTrue(capillaire.pistes.isEmpty())
    }

    @Test
    fun `les approches se calculent sur la rosee et la bulle`() {
        val bilan = BilanFrigo(evaporationC = -8.0, condensationC = 40.0)
        val v = MoteurDiagnostic.indicateurs(bilan, AirsEchangeurs(entreeEvaporateurC = 2.0, entreeCondenseurC = 28.0))
        assertEquals(10.0, v[Indicateur.APPROCHE_EVAPORATEUR]!!, 1e-9)
        assertEquals(12.0, v[Indicateur.APPROCHE_CONDENSEUR]!!, 1e-9)
        assertFalse(Indicateur.SURCHAUFFE in v)
    }

    // — Stabilité ——————————————————————————————————————————————————————————

    private fun serie(duree: Int, pas: Int = 5, f: (Double) -> PointSession) =
        (0..duree step pas).map { f(it.toDouble()) }

    @Test
    fun `sans trois minutes de recul on ne juge pas`() {
        val s = AnalyseStabilite.evaluer(serie(60) { PointSession(it, bpBar = 3.0, hpBar = 15.0, surchauffeK = 6.0) })
        assertEquals(EtatStabilite.RECUL_INSUFFISANT, s.etat)
    }

    @Test
    fun `des valeurs qui ne bougent plus sont stables`() {
        val s = AnalyseStabilite.evaluer(serie(300) { PointSession(it, bpBar = 3.0, hpBar = 15.0, surchauffeK = 6.0) })
        assertEquals(EtatStabilite.STABLE, s.etat)
        assertFalse(s.tendances.pompage)
    }

    @Test
    fun `une HP qui monte n'est pas stable, et la tendance est dite`() {
        val s = AnalyseStabilite.evaluer(serie(300) { PointSession(it, bpBar = 3.0, hpBar = 14.0 + it / 60.0, surchauffeK = 6.0) })
        assertEquals(EtatStabilite.EN_MOUVEMENT, s.etat)
        assertTrue("HP" in s.bougent)
        assertTrue(s.tendances.hpMontante)
    }

    @Test
    fun `une surchauffe qui oscille est un pompage, une surchauffe qui derive n'en est pas un`() {
        val oscille = AnalyseStabilite.evaluer(
            serie(300) { PointSession(it, bpBar = 3.0, hpBar = 15.0, surchauffeK = if ((it / 30).toInt() % 2 == 0) 3.0 else 9.0) },
        )
        assertTrue(oscille.tendances.pompage)

        val derive = AnalyseStabilite.evaluer(serie(300) { PointSession(it, bpBar = 3.0, hpBar = 15.0, surchauffeK = 12.0 - it / 30.0) })
        assertFalse(derive.tendances.pompage)
        assertEquals(EtatStabilite.EN_MOUVEMENT, derive.etat)
    }

}
