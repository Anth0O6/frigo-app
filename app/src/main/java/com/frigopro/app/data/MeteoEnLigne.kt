package com.frigopro.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant

/**
 * La météo d'une mesure, et la seconde classe du projet à ouvrir une connexion,
 * après [ItineraireRelais].
 *
 * C'est donc ici qu'on vérifie ce qui sort du téléphone, et c'est peu : **un
 * point arrondi au kilomètre** vers `api.met.no`, et, seulement quand le
 * téléphone n'a pas donné sa position, **l'adresse du client** vers
 * `data.geopf.fr` — la même adresse qui part déjà vers le relais d'itinéraire.
 * Aucun nom, aucun identifiant, aucune mesure. Deux hôtes, deux GET.
 *
 * Délai court, comme pour l'itinéraire : au fond d'une chaufferie avec une
 * barre, mieux vaut un échec franc qu'une attente — la mesure est déjà
 * enregistrée, et la météo se rattrape dans l'heure.
 */
class MeteoEnLigne(
    private val ordonnanceur: CoroutineDispatcher = Dispatchers.IO,
    private val delaiMs: Int = 10_000,
) : ServiceMeteo {

    override suspend fun meteo(position: Position, instant: Instant): ResultatMeteo = withContext(ordonnanceur) {
        try {
            val (code, corps) = get(Meteo.urlMeteo(position))
            Meteo.lire(code, corps, instant)
        } catch (_: UnknownHostException) {
            ResultatMeteo.Echec(RaisonMeteo.PAS_DE_RESEAU)
        } catch (_: IOException) {
            ResultatMeteo.Echec(RaisonMeteo.PAS_DE_RESEAU)
        }
    }

    override suspend fun localiser(adresse: String): LieuGeocode? = withContext(ordonnanceur) {
        if (adresse.isBlank()) return@withContext null
        try {
            val (code, corps) = get(Meteo.urlGeocodage(adresse))
            if (code in 200..299) Meteo.lireGeocodage(corps) else null
        } catch (_: IOException) {
            null
        }
    }

    private fun get(adresse: String): Pair<Int, String> {
        val connexion = URL(adresse).openConnection() as HttpURLConnection
        try {
            connexion.connectTimeout = delaiMs
            connexion.readTimeout = delaiMs
            connexion.setRequestProperty("User-Agent", Meteo.AGENT)
            connexion.setRequestProperty("Accept", "application/json")
            val code = connexion.responseCode
            val flux = if (code in 200..299) connexion.inputStream else connexion.errorStream
            return code to (flux?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            connexion.disconnect()
        }
    }
}
