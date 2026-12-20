package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiseAJourTest {

    private fun release(tag: String = "build-72", assets: String = APK) = """
        {"tag_name":"$tag","name":"FrigoPro build 72","published_at":"2026-12-20T08:00:00Z",
         "body":"Build automatique","assets":[$assets]}
    """.trimIndent()

    @Test
    fun `une Release plus recente est proposee avec son APK et sa taille`() {
        val r = MiseAJour.lire(200, release(), installe = 71)
        val v = (r as ResultatVerification.Disponible).version
        assertEquals(72, v.numero)
        assertEquals("https://github.com/Anth0O6/frigo-app/releases/download/build-72/app-release.apk", v.urlApk)
        assertEquals(58_170_972L, v.tailleOctets)
    }

    @Test
    fun `le meme build ou un plus ancien est a jour`() {
        assertEquals(ResultatVerification.AJour(72), MiseAJour.lire(200, release(), installe = 72))
        assertEquals(ResultatVerification.AJour(72), MiseAJour.lire(200, release(), installe = 80))
    }

    @Test
    fun `la comparaison est numerique et non alphabetique`() {
        // « build-100 » < « build-99 » en texte : le piège d'un tri de chaînes.
        assertTrue(MiseAJour.lire(200, release(tag = "build-100"), installe = 99) is ResultatVerification.Disponible)
    }

    @Test
    fun `une Release sans APK ou au tag inconnu est illisible et jamais a jour`() {
        val sansApk = MiseAJour.lire(200, release(assets = ""), installe = 1)
        assertEquals(ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE), sansApk)
        val tag = MiseAJour.lire(200, release(tag = "v1.0"), installe = 1)
        assertEquals(ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE), tag)
        assertEquals(
            ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE),
            MiseAJour.lire(200, "<html>", installe = 1),
        )
    }

    @Test
    fun `une adresse de telechargement non chiffree est refusee`() {
        val http = APK.replace("https://", "http://")
        assertEquals(
            ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE),
            MiseAJour.lire(200, release(assets = http), installe = 1),
        )
    }

    @Test
    fun `chaque echec garde son sens`() {
        assertEquals(ResultatVerification.Echec(RaisonMiseAJour.TROP_DE_DEMANDES), MiseAJour.lire(403, "", 1))
        assertEquals(ResultatVerification.Echec(RaisonMiseAJour.AUCUNE_VERSION), MiseAJour.lire(404, "", 1))
        assertEquals(ResultatVerification.Echec(RaisonMiseAJour.SERVICE_INDISPONIBLE), MiseAJour.lire(502, "", 1))
    }

    @Test
    fun `numero de build lu sur le tag`() {
        assertEquals(72, MiseAJour.numeroDe("build-72"))
        assertNull(MiseAJour.numeroDe("build-"))
        assertNull(MiseAJour.numeroDe("prebuild-72"))
    }

    @Test
    fun `un telechargement tronque n'est pas complet`() {
        assertFalse(MiseAJour.complet(recus = 10, attendus = 20))
        assertTrue(MiseAJour.complet(recus = 20, attendus = 20))
        assertTrue(MiseAJour.complet(recus = 20, attendus = 0))
    }

    @Test
    fun `la taille se dit en megaoctets`() {
        assertEquals("55,5 Mo", MiseAJour.taille(58_170_972L))
        assertEquals("taille inconnue", MiseAJour.taille(0))
    }

    private companion object {
        const val APK = """{"name":"app-release.apk","size":58170972,
            "browser_download_url":"https://github.com/Anth0O6/frigo-app/releases/download/build-72/app-release.apk"}"""
    }
}
