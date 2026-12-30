package com.frigopro.app.data.instruments

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Un appareil entendu pendant la recherche, reconnu ou non. */
data class Decouverte(
    val adresse: String,
    val nomDiffuse: String?,
    val identite: Identite,
    val rssi: Int,
)

enum class EtatLiaison { DECONNECTE, CONNEXION, CONNECTE, PERDU }

/** Ce qu'on sait d'un instrument en ce moment. */
data class EtatInstrument(
    val liaison: EtatLiaison = EtatLiaison.DECONNECTE,
    /** Ce que la sonde a envoyé, avant tout décalage : seul le réglage d'une sonde s'en sert. */
    val brute: Lecture = Lecture.RIEN,
    /** Horloge monotone de la dernière mesure, pour dire « il y a 12 s ». */
    val mesureLe: Long = 0,
    val decalages: Map<Grandeur, Double> = emptyMap(),
) {
    /** Ce qui s'affiche et se calcule : la lecture, décalages appliqués. */
    val lecture: Lecture = Corrections.appliquer(brute, decalages)

    /**
     * Ce sur quoi on a le droit de calculer : rien, dès que la liaison est perdue.
     *
     * L'écran peut montrer la dernière valeur d'une sonde « Perdue » ; un calcul,
     * un essai ou un enregistrement, non. Une pression figée passerait pour une
     * pression qui tient, et un test d'étanchéité conclurait « pas de fuite »
     * parce que le téléphone était au camion.
     */
    val lectureUtile: Lecture get() = if (liaison == EtatLiaison.CONNECTE) lecture else Lecture.RIEN
}

/**
 * Le Bluetooth des instruments : recherche, connexions, mesures.
 *
 * Toute l'application ne voit que deux flux — ce qu'on entend autour de soi, et
 * l'état de chaque instrument connu. Le reste est la mécanique imposée par la
 * pile Android : une seule opération GATT à la fois par appareil (d'où la file
 * [ConnexionInstrument.file]), l'abonnement par écriture du descripteur `2902`,
 * et la reconnexion, qu'Android ne fait pas tout seul de façon fiable.
 *
 * Les permissions sont demandées par l'écran ; ici, une `SecurityException` veut
 * dire qu'elles ont été retirées depuis, et se traite comme un Bluetooth éteint.
 */
@SuppressLint("MissingPermission")
class GestionnaireInstruments(
    private val contexte: Context,
    private val connus: InstrumentsConnus,
) {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val adaptateur: BluetoothAdapter? =
        (contexte.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _decouvertes = MutableStateFlow<List<Decouverte>>(emptyList())
    val decouvertes: StateFlow<List<Decouverte>> = _decouvertes.asStateFlow()

    private val _recherche = MutableStateFlow(false)
    val recherche: StateFlow<Boolean> = _recherche.asStateFlow()

    private val _etats = MutableStateFlow<Map<String, EtatInstrument>>(emptyMap())
    val etats: StateFlow<Map<String, EtatInstrument>> = _etats.asStateFlow()

    private val connexions = ConcurrentHashMap<String, ConnexionInstrument>()

    init {
        // Un décalage réglé se voit tout de suite, sans attendre la prochaine trame.
        portee.launch {
            connus.liste.collect { liste ->
                val decalages = liste.associate { it.adresse to it.decalages }
                _etats.update { etats -> etats.mapValues { (a, e) -> e.copy(decalages = decalages[a].orEmpty()) } }
            }
        }
        // Des sondes rangées dans leur mallette ne doivent pas vider la batterie
        // la nuit : au bout d'une heure sans entendre personne, on renonce.
        // Une heure et non dix minutes, parce qu'on laisse un test de pression
        // tourner pendant qu'on va chercher une pièce, et qu'il doit reprendre.
        portee.launch {
            etats.map { e -> e.isNotEmpty() && e.values.none { it.liaison == EtatLiaison.CONNECTE } }
                .distinctUntilChanged()
                .collectLatest { personne ->
                    if (personne) {
                        delay(ABANDON_MS)
                        deconnecterTous()
                    }
                }
        }
    }

    val disponible: Boolean get() = adaptateur != null
    val active: Boolean get() = runCatching { adaptateur?.isEnabled == true }.getOrDefault(false)

    // — Recherche ————————————————————————————————————————————————————————————

    private val rappelRecherche = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val nom = runCatching { result.device.name }.getOrNull() ?: result.scanRecord?.deviceName
            val identite = Identification.identifier(nom, result.scanRecord?.bytes) ?: return
            val d = Decouverte(result.device.address, nom, identite, result.rssi)
            _decouvertes.update { liste -> (liste.filterNot { it.adresse == d.adresse } + d).sortedByDescending { it.rssi } }
            if (connus.trouver(d.adresse) != null && connexions[d.adresse] == null) connecter(d.adresse)
        }

        override fun onScanFailed(errorCode: Int) {
            _recherche.value = false
        }
    }

    private var finRecherche: Job? = null

    /** Écoute pendant [dureeMs] ; une recherche sans fin viderait la batterie en tournée. */
    fun chercher(dureeMs: Long = 20_000) {
        val scanner = runCatching { adaptateur?.bluetoothLeScanner }.getOrNull() ?: return
        arreterRecherche()
        _decouvertes.value = emptyList()
        val reglages = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val lance = runCatching { scanner.startScan(null, reglages, rappelRecherche) }.isSuccess
        _recherche.value = lance
        if (lance) finRecherche = portee.launch { delay(dureeMs); arreterRecherche() }
    }

    fun arreterRecherche() {
        finRecherche?.cancel()
        if (_recherche.value) runCatching { adaptateur?.bluetoothLeScanner?.stopScan(rappelRecherche) }
        _recherche.value = false
    }

    // — Connexions ——————————————————————————————————————————————————————————

    /** Se connecte à tous les instruments connus, pour la mesure en direct. */
    fun connecterTous() = connus.liste.value.forEach { connecter(it.adresse) }

    fun connecter(adresse: String) {
        val instrument = connus.trouver(adresse) ?: return
        if (connexions[adresse] != null) return
        val appareil = runCatching { adaptateur?.getRemoteDevice(adresse) }.getOrNull() ?: return
        val connexion = ConnexionInstrument(appareil, Pilote.pour(instrument)) { etat -> publier(adresse, etat) }
        connexions[adresse] = connexion
        connexion.ouvrir()
    }

    fun deconnecter(adresse: String) {
        connexions.remove(adresse)?.fermer()
        _etats.update { it - adresse }
    }

    fun deconnecterTous() {
        connexions.keys.toList().forEach(::deconnecter)
    }

    /** Fait changer de fluide un manifold Elitech qui l'affiche lui-même. */
    fun envoyerFluide(adresse: String, fluide: String) {
        val instrument = connus.trouver(adresse) ?: return
        if (instrument.marque != Marque.ELITECH || instrument.codeType == null) return
        connexions[adresse]?.envoyer(TramesElitech.choisirFluide(instrument.codeType, fluide))
    }

    private fun publier(adresse: String, transformation: (EtatInstrument) -> EtatInstrument) {
        _etats.update { etats ->
            val etat = transformation(etats[adresse] ?: EtatInstrument())
            etats + (adresse to etat.copy(decalages = connus.trouver(adresse)?.decalages.orEmpty()))
        }
    }

    // — Une connexion ———————————————————————————————————————————————————————

    private inner class ConnexionInstrument(
        private val appareil: BluetoothDevice,
        private val pilote: Pilote,
        private val emettre: ((EtatInstrument) -> EtatInstrument) -> Unit,
    ) {
        private var gatt: BluetoothGatt? = null
        private var ecriture: BluetoothGattCharacteristic? = null
        @Volatile
        private var fermee = false
        private var derniereMesure = 0L
        private var tentatives = 0
        private val file = Mutex()
        private var attente: CompletableDeferred<Boolean>? = null
        private var surveillance: Job? = null

        /** Une connexion fermée se tait : un dernier rappel d'Android ferait réapparaître l'instrument. */
        private fun publier(transformation: (EtatInstrument) -> EtatInstrument) {
            if (!fermee) emettre(transformation)
        }

        fun ouvrir() {
            publier { it.copy(liaison = EtatLiaison.CONNEXION) }
            gatt = runCatching {
                appareil.connectGatt(contexte, false, rappel, BluetoothDevice.TRANSPORT_LE)
            }.getOrNull()
            // Bluetooth éteint : on retentera, sans quoi le rallumer ne ferait
            // rien revenir — l'instrument passerait pour déjà suivi.
            if (gatt == null) perdue()
        }

        fun fermer() {
            fermee = true
            surveillance?.cancel()
            runCatching { gatt?.disconnect(); gatt?.close() }
            gatt = null
        }

        fun envoyer(trame: ByteArray) {
            portee.launch { ecrire(trame) }
        }

        /** Une écriture à la fois, et on attend qu'Android l'ait faite. */
        private suspend fun ecrire(trame: ByteArray): Boolean = file.withLock { ecrireSansFile(trame) }

        private suspend fun ecrireSansFile(trame: ByteArray): Boolean {
            val g = gatt ?: return false
            val c = ecriture ?: return false
            val sansReponse = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0
            val type = if (sansReponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            val fin = CompletableDeferred<Boolean>().also { attente = it }
            val lance = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(c, trame, type) == BluetoothGatt.GATT_SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    c.writeType = type
                    @Suppress("DEPRECATION")
                    c.value = trame
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(c)
                }
            }.getOrDefault(false)
            if (!lance) return false
            return withTimeoutOrNull(2_000) { fin.await() } ?: false
        }

        private suspend fun activerNotifications(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean =
            file.withLock { abonner(g, c) }

        private suspend fun abonner(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
            g.setCharacteristicNotification(c, true)
            val descripteur = c.getDescriptor(CCCD) ?: return true
            val valeur = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            }
            val fin = CompletableDeferred<Boolean>().also { attente = it }
            val lance = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeDescriptor(descripteur, valeur) == BluetoothGatt.GATT_SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    descripteur.value = valeur
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(descripteur)
                }
            }.getOrDefault(false)
            return lance && (withTimeoutOrNull(2_000) { fin.await() } ?: false)
        }

        /**
         * Trouve la paire notification / écriture. Le service attendu d'abord ;
         * sinon le premier service propriétaire qui offre les deux — c'est le cas
         * des anciens modules série, dont les identifiants varient d'un lot à l'autre.
         */
        private fun choisir(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
            g.getService(pilote.service)?.let { s ->
                val n = s.getCharacteristic(pilote.notification)
                val e = s.getCharacteristic(pilote.ecriture)
                if (n != null && e != null) return n to e
            }
            for (s in g.services) {
                if (s.uuid in SERVICES_STANDARD) continue
                val n = s.characteristics.firstOrNull { it.properties and (NOTIFY or INDICATE) != 0 }
                val e = s.characteristics.firstOrNull { it.properties and (WRITE or WRITE_NR) != 0 }
                if (n != null && e != null) return n to e
            }
            return null
        }

        private fun demarrer(g: BluetoothGatt) = portee.launch {
            val (n, e) = choisir(g) ?: run { g.disconnect(); return@launch }
            ecriture = e
            if (!activerNotifications(g, n)) { g.disconnect(); return@launch }
            tentatives = 0
            // La lecture repart de rien : celle d'avant la coupure n'est plus une mesure.
            publier { it.copy(liaison = EtatLiaison.CONNECTE, brute = Lecture.RIEN) }
            connus.vu(appareil.address, System.currentTimeMillis())
            derniereMesure = SystemClock.elapsedRealtime()
            pilote.ouverture().forEach { ecrire(it); delay(80) }
            surveillance?.cancel()
            surveillance = portee.launch {
                while (isActive) {
                    delay(1_000)
                    // Certains téléphones n'annoncent pas la coupure quand on
                    // éteint le Bluetooth : l'instrument resterait « connecté ».
                    if (!active) {
                        perdue()
                        return@launch
                    }
                    val silence = SystemClock.elapsedRealtime() - derniereMesure
                    val relance = pilote.relance(silence)
                    if (relance.isNotEmpty()) {
                        relance.forEach { ecrire(it); delay(80) }
                        derniereMesure = SystemClock.elapsedRealtime()
                    }
                }
            }
        }

        private fun recevoir(octets: ByteArray) {
            val lecture = pilote.recevoir(octets)
            if (lecture.vide) return
            derniereMesure = SystemClock.elapsedRealtime()
            publier { it.copy(brute = it.brute.fusionner(lecture), mesureLe = derniereMesure) }
        }

        private fun perdue() {
            surveillance?.cancel()
            runCatching { gatt?.close() }
            gatt = null
            if (fermee) return
            publier { it.copy(liaison = EtatLiaison.PERDU) }
            // Une sonde qui s'éloigne revient : on retente, de plus en plus espacé.
            tentatives++
            portee.launch {
                delay((tentatives * 2_000L).coerceAtMost(15_000))
                if (!fermee) ouvrir()
            }
        }

        private val rappel = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        gatt = g
                        if (!g.requestMtu(247)) g.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> perdue()
                }
            }

            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                g.discoverServices()
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) demarrer(g) else g.disconnect()
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                attente?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                attente?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                recevoir(value)
            }

            @Deprecated("Remplacée en API 33")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 33) c.value?.let { recevoir(it.copyOf()) }
            }
        }
    }

    private companion object {
        const val ABANDON_MS = 60 * 60_000L
        val CCCD: UUID = uuid16(0x2902)
        val SERVICES_STANDARD = setOf(uuid16(0x1800), uuid16(0x1801), uuid16(0x180A), uuid16(0x180F))
        const val NOTIFY = BluetoothGattCharacteristic.PROPERTY_NOTIFY
        const val INDICATE = BluetoothGattCharacteristic.PROPERTY_INDICATE
        const val WRITE = BluetoothGattCharacteristic.PROPERTY_WRITE
        const val WRITE_NR = BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
    }
}

/** Le registre dans les préférences du téléphone (voir [InstrumentsConnus]). */
class PreferencesInstruments(contexte: Context) : RangementInstruments {
    private val prefs = contexte.getSharedPreferences("instruments", Context.MODE_PRIVATE)
    override fun lire(): String? = prefs.getString("liste", null)
    override fun ecrire(contenu: String) {
        prefs.edit().putString("liste", contenu).apply()
    }
}
