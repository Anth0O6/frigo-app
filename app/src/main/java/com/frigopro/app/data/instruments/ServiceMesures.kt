package com.frigopro.app.data.instruments

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.MainActivity
import com.frigopro.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Ce qui garde les sondes connectées quand l'application n'est plus à l'écran.
 *
 * Android gèle puis ferme une application qu'on a quittée, et les connexions
 * Bluetooth tombent avec elle. Le seul moyen qu'il laisse est un service
 * **au premier plan**, c'est-à-dire annoncé par une notification : on ne mesure
 * pas dans le dos de l'utilisateur, et la notification porte de quoi arrêter.
 *
 * Il ne mesure rien lui-même. Le Bluetooth vit dans [GestionnaireInstruments],
 * la mesure et les essais dans le ViewModel, qui appartient à l'application et
 * non à l'écran ; ce service empêche seulement qu'on les interrompe. Le verrou
 * d'alimentation va avec : écran éteint, le processeur s'endort, et un test de
 * pression qui note un point toutes les dix secondes cesserait d'en noter.
 *
 * Il s'arrête dès que plus aucun instrument n'est suivi : on a touché
 * « Arrêter », ou [GestionnaireInstruments] a renoncé à des sondes muettes.
 */
class ServiceMesures : Service() {

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var verrou: PowerManager.WakeLock? = null
    private var suit = false

    private val instruments get() = (application as FrigoProApplication).conteneur.instruments

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Toujours en premier : Android ferme l'application si un service
        // démarré au premier plan ne s'annonce pas aussitôt.
        val annonce = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION, notification(instruments.etats.value), type)
        }
        if (intent?.action == ACTION_ARRETER) instruments.deconnecterTous()
        // La permission Bluetooth a pu être retirée depuis : on renonce, l'écran la redemandera.
        if (annonce.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!suit) {
            suit = true
            suivre()
        }
        // Pas de relance par le système : les connexions et la mesure en cours
        // seraient perdues, et un service vide annoncerait des sondes absentes.
        return START_NOT_STICKY
    }

    private fun suivre() {
        verrou = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FrigoPro:mesures")
            .apply { setReferenceCounted(false); acquire() }

        portee.launch {
            instruments.etats.map { it.isEmpty() }.distinctUntilChanged().collect { vide ->
                if (vide) stopSelf()
            }
        }
        portee.launch {
            instruments.etats.map { connectes(it) to it.size }.distinctUntilChanged().collect {
                getSystemService(NotificationManager::class.java)
                    ?.notify(NOTIFICATION, notification(instruments.etats.value))
            }
        }
    }

    override fun onDestroy() {
        portee.cancel()
        verrou?.release()
        super.onDestroy()
    }

    private fun notification(etats: Map<String, EtatInstrument>): Notification {
        val ouvrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val arreter = PendingIntent.getService(
            this,
            1,
            Intent(this, ServiceMesures::class.java).setAction(ACTION_ARRETER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Mesure en cours")
            .setContentText(texte(connectes(etats), etats.size))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(ouvrir)
            .addAction(0, "Arrêter et déconnecter", arreter)
            .build()
    }

    companion object {
        const val CANAL = "mesures-en-cours"
        const val ACTION_ARRETER = "com.frigopro.app.ARRETER_MESURES"
        private const val NOTIFICATION = 4_202

        internal fun connectes(etats: Map<String, EtatInstrument>): Int =
            etats.count { it.value.liaison == EtatLiaison.CONNECTE }

        internal fun texte(connectes: Int, suivis: Int): String = when {
            connectes == 0 -> "Sondes hors de portée, FrigoPro les attend"
            suivis == 1 -> "Instrument connecté"
            else -> "$connectes instrument${if (connectes > 1) "s" else ""} sur $suivis connecté${if (connectes > 1) "s" else ""}"
        }

        fun poserLeCanal(contexte: Context) {
            runCatching {
                contexte.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                    // Discret : il est là pour dire et pour arrêter, pas pour sonner.
                    NotificationChannel(CANAL, "Mesure en cours", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Affichée tant que des instruments sont connectés, même application quittée."
                    },
                )
            }
        }

        /**
         * À n'appeler que l'application visible : Android refuse depuis la
         * version 12 qu'un service au premier plan démarre de l'arrière-plan.
         * Le refus est avalé — la mesure continue tant que l'écran est là, et
         * le prochain retour à l'application réessaie.
         */
        fun demarrer(contexte: Context) {
            runCatching {
                ContextCompat.startForegroundService(contexte, Intent(contexte, ServiceMesures::class.java))
            }
        }
    }
}
