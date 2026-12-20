package com.frigopro.app.ui

import com.frigopro.app.data.RaisonMiseAJour
import com.frigopro.app.data.ResultatVerification
import com.frigopro.app.data.SourceMiseAJour
import com.frigopro.app.data.VersionPubliee
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MiseAJourViewModelTest {

    @get:Rule
    val dossier = TemporaryFolder()

    private val version = VersionPubliee(72, "https://exemple/app.apk", 4, null, "")

    private class FausseSource(
        var resultat: ResultatVerification,
        var echecTelechargement: RaisonMiseAJour? = null,
    ) : SourceMiseAJour {
        var verifications = 0
        var telechargements = 0

        override suspend fun verifier(installe: Int): ResultatVerification {
            verifications++
            return resultat
        }

        override suspend fun telecharger(
            version: VersionPubliee,
            destination: File,
            avancement: (Long, Long) -> Unit,
        ): RaisonMiseAJour? {
            telechargements++
            if (echecTelechargement != null) return echecTelechargement
            destination.writeBytes(byteArrayOf(1, 2, 3, 4))
            avancement(4, 4)
            return null
        }
    }

    @Before
    fun avant() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun apres() = Dispatchers.resetMain()

    private fun vm(source: FausseSource, auLancement: Boolean = true) = MiseAJourViewModel(
        source = source,
        installe = 71,
        fichierPour = { File(dossier.root, "frigopro-build-$it.apk") },
        chercherAuLancement = auLancement,
    )

    @Test
    fun `au lancement une version neuve est proposee une seule fois`() = runTest {
        val source = FausseSource(ResultatVerification.Disponible(version))
        val vm = vm(source)
        vm.onLancement()
        vm.onLancement()
        assertEquals(1, source.verifications)
        assertEquals(version, vm.proposee.value)
        assertEquals(EtatMiseAJour.Disponible(version), vm.etat.value)
        vm.onProposeeVue()
        assertNull(vm.proposee.value)
    }

    @Test
    fun `un echec au lancement ne se dit pas, un echec demande si`() = runTest {
        val source = FausseSource(ResultatVerification.Echec(RaisonMiseAJour.PAS_DE_RESEAU))
        val vm = vm(source)
        vm.onLancement()
        assertEquals(EtatMiseAJour.Inactif, vm.etat.value)
        assertNull(vm.proposee.value)
        vm.onVerifier()
        assertEquals(EtatMiseAJour.Echec(RaisonMiseAJour.PAS_DE_RESEAU), vm.etat.value)
    }

    @Test
    fun `une build locale ne cherche rien seule`() = runTest {
        val source = FausseSource(ResultatVerification.Disponible(version))
        vm(source, auLancement = false).onLancement()
        assertEquals(0, source.verifications)
    }

    @Test
    fun `une recherche manuelle ne propose pas la boite`() = runTest {
        val vm = vm(FausseSource(ResultatVerification.Disponible(version)))
        vm.onVerifier()
        assertNull(vm.proposee.value)
        assertEquals(EtatMiseAJour.Disponible(version), vm.etat.value)
    }

    @Test
    fun `telecharger mene a une APK prete, et une APK deja la n'est pas retelechargee`() = runTest {
        val source = FausseSource(ResultatVerification.Disponible(version))
        val vm = vm(source)
        vm.onVerifier()
        vm.onTelecharger()
        val prete = vm.etat.value as EtatMiseAJour.Prete
        assertTrue(prete.apk.exists())
        assertEquals(1, source.telechargements)

        val autre = vm(source)
        autre.onVerifier()
        assertTrue(autre.etat.value is EtatMiseAJour.Prete)
        assertEquals(1, source.telechargements)
    }

    @Test
    fun `un telechargement coupe garde la version pour reprendre`() = runTest {
        val source = FausseSource(ResultatVerification.Disponible(version), RaisonMiseAJour.TELECHARGEMENT_INCOMPLET)
        val vm = vm(source)
        vm.onVerifier()
        vm.onTelecharger()
        assertEquals(EtatMiseAJour.Echec(RaisonMiseAJour.TELECHARGEMENT_INCOMPLET, version), vm.etat.value)
        source.echecTelechargement = null
        vm.onTelecharger()
        assertTrue(vm.etat.value is EtatMiseAJour.Prete)
    }
}
