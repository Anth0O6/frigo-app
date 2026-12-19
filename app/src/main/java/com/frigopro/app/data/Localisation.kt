package com.frigopro.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * La position du téléphone, et la seule classe du projet à connaître
 * `LocationManager` — même motif que `GestionnaireInstruments` pour le Bluetooth.
 *
 * Elle ne sert qu'à **une** chose : situer une mesure qu'on enregistre, pour en
 * demander la météo. Elle n'est lue qu'à ce geste, une fois, et jamais en tâche
 * de fond : l'application ne suit personne.
 *
 * **Position approximative seulement** (`ACCESS_COARSE_LOCATION`) : la maille
 * d'un modèle météo fait un kilomètre, et une position à trois mètres près
 * n'apporterait rien qu'une permission plus intrusive. C'est aussi celle que le
 * réseau donne sans GPS, en quelques secondes, y compris dans un bâtiment.
 *
 * Pas de Google Play Services : `LocationManager` suffit à une lecture unique, et
 * l'application s'installe aussi sur des téléphones sans services Google.
 */
class Localisation(private val contexte: Context) {

    fun autorisee(): Boolean =
        ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Une position récente, ou `null`.
     *
     * Une dernière position connue de moins de dix minutes est prise telle
     * quelle : on n'a pas changé de site depuis. Sinon on en demande une, et on
     * n'attend pas plus de [delaiMs] — au-delà, l'adresse du client prend le
     * relais, ce qui vaut mieux qu'un technicien qui attend devant son écran.
     */
    @SuppressLint("MissingPermission")
    suspend fun position(delaiMs: Long = 8_000): Position? {
        if (!autorisee()) return null
        val gestionnaire = contexte.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val fournisseurs = gestionnaire.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        val recente = fournisseurs
            .mapNotNull { runCatching { gestionnaire.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.takeIf { System.currentTimeMillis() - it.time < RECENTE_MS }
        if (recente != null) return recente.versPosition()

        val fournisseur = when {
            LocationManager.NETWORK_PROVIDER in fournisseurs -> LocationManager.NETWORK_PROVIDER
            LocationManager.GPS_PROVIDER in fournisseurs -> LocationManager.GPS_PROVIDER
            else -> fournisseurs.firstOrNull()
        } ?: return null

        val lue: Location? = withTimeoutOrNull(delaiMs) {
            suspendCancellableCoroutine { suite ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val annulation = CancellationSignal()
                    suite.invokeOnCancellation { annulation.cancel() }
                    gestionnaire.getCurrentLocation(fournisseur, annulation, ContextCompat.getMainExecutor(contexte)) { l ->
                        if (suite.isActive) suite.resume(l)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    gestionnaire.requestSingleUpdate(fournisseur, { l -> if (suite.isActive) suite.resume(l) }, contexte.mainLooper)
                }
            }
        }
        return (lue ?: fournisseurs.mapNotNull { runCatching { gestionnaire.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time })
            ?.versPosition()
    }

    private fun Location.versPosition(): Position? = runCatching { Position(latitude, longitude) }.getOrNull()

    private companion object {
        const val RECENTE_MS = 10 * 60 * 1000L
    }
}
