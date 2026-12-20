package com.frigopro.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * La troisième classe du projet à ouvrir une connexion, après
 * [ItineraireRelais] et [MeteoEnLigne].
 *
 * Ce qui sort du téléphone est le plus court des trois : **rien**. Deux GET sans
 * corps vers GitHub — la fiche de la dernière Release, puis l'APK qu'elle
 * désigne —, sans identifiant, sans jeton, sans rien qui dise qui demande. Le
 * dépôt étant public, aucun compte n'est nécessaire.
 *
 * Le téléchargement s'écrit dans un fichier `.part` renommé à la fin : une APK
 * à moitié écrite ne doit jamais porter le nom d'une APK prête, sans quoi une
 * coupure de réseau laisserait un fichier qu'on proposerait d'installer.
 */
class MiseAJourEnLigne(
    private val ordonnanceur: CoroutineDispatcher = Dispatchers.IO,
    private val delaiMs: Int = 15_000,
) : SourceMiseAJour {

    override suspend fun verifier(installe: Int): ResultatVerification = withContext(ordonnanceur) {
        try {
            val connexion = ouvrir(MiseAJour.URL_DERNIERE)
            try {
                connexion.setRequestProperty("Accept", "application/vnd.github+json")
                val code = connexion.responseCode
                val flux = if (code in 200..299) connexion.inputStream else connexion.errorStream
                val corps = flux?.bufferedReader()?.use { it.readText() }.orEmpty()
                MiseAJour.lire(code, corps, installe)
            } finally {
                connexion.disconnect()
            }
        } catch (_: IOException) {
            ResultatVerification.Echec(RaisonMiseAJour.PAS_DE_RESEAU)
        }
    }

    /**
     * Télécharge [version] dans [destination], en rendant compte de
     * l'avancement. `null` si tout s'est bien passé, la raison sinon.
     *
     * GitHub redirige l'adresse de la pièce jointe vers son stockage, en HTTPS
     * des deux côtés : `HttpURLConnection` suit cette redirection seul.
     */
    override suspend fun telecharger(
        version: VersionPubliee,
        destination: File,
        avancement: (recus: Long, total: Long) -> Unit,
    ): RaisonMiseAJour? = withContext(ordonnanceur) {
        val partiel = File(destination.parentFile, destination.name + ".part")
        try {
            val connexion = ouvrir(version.urlApk)
            try {
                val code = connexion.responseCode
                if (code !in 200..299) {
                    return@withContext if (code in 500..599) {
                        RaisonMiseAJour.SERVICE_INDISPONIBLE
                    } else {
                        RaisonMiseAJour.REPONSE_ILLISIBLE
                    }
                }
                val total = connexion.contentLengthLong.takeIf { it > 0 } ?: version.tailleOctets
                var recus = 0L
                connexion.inputStream.use { entree ->
                    partiel.outputStream().use { sortie ->
                        val tampon = ByteArray(64 * 1024)
                        var dernierCompte = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val lus = entree.read(tampon)
                            if (lus < 0) break
                            sortie.write(tampon, 0, lus)
                            recus += lus
                            // Un compte rendu tous les 256 Ko : assez pour que
                            // la barre avance, pas au point d'inonder l'écran.
                            if (recus - dernierCompte >= 256 * 1024) {
                                dernierCompte = recus
                                avancement(recus, total)
                            }
                        }
                    }
                }
                avancement(recus, total)
                if (!MiseAJour.complet(recus, total)) {
                    partiel.delete()
                    return@withContext RaisonMiseAJour.TELECHARGEMENT_INCOMPLET
                }
                destination.delete()
                if (!partiel.renameTo(destination)) {
                    partiel.delete()
                    return@withContext RaisonMiseAJour.TELECHARGEMENT_INCOMPLET
                }
                null
            } finally {
                connexion.disconnect()
            }
        } catch (_: IOException) {
            partiel.delete()
            RaisonMiseAJour.PAS_DE_RESEAU
        }
    }

    private fun ouvrir(adresse: String): HttpURLConnection =
        (URL(adresse).openConnection() as HttpURLConnection).apply {
            connectTimeout = delaiMs
            readTimeout = delaiMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", MiseAJour.AGENT)
        }
}

/** Ce que l'écran attend du réseau : de quoi l'éprouver sans GitHub. */
interface SourceMiseAJour {

    suspend fun verifier(installe: Int): ResultatVerification

    suspend fun telecharger(
        version: VersionPubliee,
        destination: File,
        avancement: (recus: Long, total: Long) -> Unit,
    ): RaisonMiseAJour?
}
