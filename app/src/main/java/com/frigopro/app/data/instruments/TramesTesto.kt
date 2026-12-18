package com.frigopro.app.data.instruments

/**
 * SACP, le protocole Bluetooth unique de testo.
 *
 * Sondes Smart Probes (115i, 549i, 605i, 805i…) comme manifolds (550i, 550s…)
 * le parlent tous, sur le service `FFF0` : commandes écrites sur `FFF1`,
 * réponses et mesures en notification sur `FFF2`. Le cadre a été relevé dans la
 * bibliothèque native de testo Smart 32.1 (`libcore_protocol`), où l'en-tête est
 * déclaré de huit octets et où une fonction nomme chaque type de message :
 *
 * ```
 * type (1) | transaction (1) | longueur (4, petit-boutiste) | CRC de l'en-tête (2) | charge… | CRC de la charge (2)
 * ```
 *
 * La longueur compte la charge **et** son CRC ; elle vaut zéro pour un message
 * sans charge, qui n'a alors pas de second CRC. Les deux CRC sont des CRC-16
 * Modbus écrits octet faible en premier — l'inverse d'Elitech.
 *
 * Le protocole **se décrit lui-même** : `FEATURES` rend la liste des propriétés
 * de l'appareil, avec leur nom et leur type. Les noms utiles sont connus d'avance
 * (voir [Proprietes]) mais l'application lit cette liste plutôt que de s'y fier
 * aveuglément : un firmware peut ajouter une propriété, en renommer une.
 */
object TramesTesto {

    enum class Type(val code: Int) {
        ACK(0x01), BUSY(0x02), CRC_ERROR(0x03), GET(0x04), PUT(0x05), CMD(0x06),
        SUCCESS(0x07), FAILED(0x08), EXCEPTION(0x09), NOTIFICATION(0x10),
        SUBSCRIBE(0x11), UNSUBSCRIBE(0x12), ENDIANNESS(0x20), SERIAL(0x30),
        DEVICE_ID(0x31), FEATURES(0x32), FIRMWARE_VERSION(0x33), CONNECT(0x56),
        DISCONNECT(0x57), PING(0x5A);

        companion object {
            fun de(code: Int): Type? = entries.firstOrNull { it.code == code }
        }
    }

    /** Un message reçu ou à envoyer. */
    class Message(val type: Int, val transaction: Int, val charge: ByteArray) {
        val typeConnu: Type? get() = Type.de(type)
    }

    const val TAILLE_EN_TETE = 8

    fun message(type: Type, transaction: Int, charge: ByteArray = ByteArray(0)): ByteArray {
        val longueur = if (charge.isEmpty()) 0 else charge.size + 2
        val t = ByteArray(TAILLE_EN_TETE + longueur)
        t[0] = type.code.toByte()
        t[1] = transaction.toByte()
        for (i in 0 until 4) t[2 + i] = (longueur shr (8 * i)).toByte()
        val crcTete = Crc16Modbus.calculer(t, 0, 6)
        t[6] = crcTete.toByte(); t[7] = (crcTete shr 8).toByte()
        if (charge.isNotEmpty()) {
            charge.copyInto(t, TAILLE_EN_TETE)
            val crc = Crc16Modbus.calculer(charge)
            t[t.size - 2] = crc.toByte(); t[t.size - 1] = (crc shr 8).toByte()
        }
        return t
    }

    /** Une chaîne SACP : sa longueur sur 32 bits petit-boutiste, puis ses caractères. */
    fun chaine(texte: String): ByteArray {
        val octets = texte.toByteArray(Charsets.US_ASCII)
        return ByteArray(4) { i -> (octets.size shr (8 * i)).toByte() } + octets
    }

    /** L'ouverture de session : CONNECT avec la charge `02`, comme le fait testo Smart. */
    fun connecter(): ByteArray = message(Type.CONNECT, 0, byteArrayOf(2))

    fun endianness(): ByteArray = message(Type.ENDIANNESS, 1)

    fun demander(type: Type, transaction: Int): ByteArray = message(type, transaction)

    /** S'abonner : à une propriété nommée, ou sans charge à toutes celles qui notifient. */
    fun abonner(transaction: Int, propriete: String? = null): ByteArray =
        message(Type.SUBSCRIBE, transaction, propriete?.let(::chaine) ?: ByteArray(0))

    fun lire(transaction: Int, propriete: String): ByteArray =
        message(Type.GET, transaction, chaine(propriete))

    fun ping(transaction: Int): ByteArray = message(Type.PING, transaction)

    /** Lit une chaîne à la position donnée ; rend le texte et la position qui suit. */
    internal fun lireChaine(octets: ByteArray, debut: Int): Pair<String, Int>? {
        if (debut + 4 > octets.size) return null
        val longueur = octets.u32le(debut)
        if (longueur < 0 || longueur > 256 || debut + 4 + longueur > octets.size) return null
        val fin = debut + 4 + longueur.toInt()
        return String(octets.copyOfRange(debut + 4, fin), Charsets.US_ASCII) to fin
    }

    /**
     * Ce que dit une notification de mesure.
     *
     * Deux formes ont été relevées. Celle d'une **sonde** : le nom de la propriété
     * puis sa valeur — une `ProbeValue` de six octets (flottant, état, décimales)
     * pour une mesure, un flottant pour la batterie. Celle d'un **manifold** :
     * `Measurement.Values`, un compte, puis autant d'entrées de dix octets — canal
     * sur 32 bits, puis la même `ProbeValue`. La propriété se reconnaît à son nom
     * seul, groupe ôté : « DeviceParam.LineTemperature » et « LineTemperature »
     * désignent la même chose.
     */
    fun lireNotification(charge: ByteArray): Lecture {
        val (nom, apres) = lireChaine(charge, 0) ?: return Lecture.RIEN
        val propriete = nom.substringAfterLast('.')
        if (nom.endsWith("Measurement.Values") || propriete == "Values") return lireCanaux(charge, apres)
        val reste = charge.size - apres
        if (propriete == "BatteryLevel" && reste >= 4) {
            val niveau = charge.f32le(apres)
            return Lecture(batteriePourcent = niveau.toInt().coerceIn(0, 100))
        }
        val grandeur = Proprietes.grandeur(propriete) ?: return Lecture.RIEN
        if (reste < 4) return Lecture.RIEN
        return lectureDe(grandeur, charge.f32le(apres))
    }

    private fun lireCanaux(charge: ByteArray, debut: Int): Lecture {
        if (debut + 4 > charge.size) return Lecture.RIEN
        val nombre = charge.u32le(debut).toInt().coerceIn(0, 64)
        val mesures = mutableListOf<Mesure>()
        val anomalies = mutableMapOf<Grandeur, Anomalie>()
        var batterie: Int? = null
        var i = debut + 4
        repeat(nombre) {
            if (i + 10 > charge.size) return@repeat
            val canal = charge.u32le(i).toInt()
            val valeur = charge.f32le(i + 4)
            val etat = charge.u16le(i + 8)
            i += 10
            if (canal in CANAUX_BATTERIE) {
                if (etat != ETAT_SANS_MESURE) batterie = valeur.toInt().coerceIn(0, 100)
                return@repeat
            }
            val grandeur = CANAUX_MANIFOLD[canal] ?: return@repeat
            if (etat == ETAT_SANS_MESURE || valeur.isNaN()) {
                anomalies[grandeur] = Anomalie.ABSENTE
            } else {
                mesures += Mesure(grandeur, convertir(grandeur, valeur.toDouble()))
            }
        }
        return Lecture(mesures, anomalies, batterie)
    }

    private fun lectureDe(grandeur: Grandeur, valeur: Float): Lecture {
        if (valeur.isNaN() || valeur.isInfinite()) {
            return Lecture(anomalies = mapOf(grandeur to Anomalie.ABSENTE))
        }
        return Lecture(mesures = listOf(Mesure(grandeur, convertir(grandeur, valeur.toDouble()))))
    }

    /**
     * Les pressions testo sont des flottants dont l'unité n'a pas pu être vérifiée
     * sous pression (bar ou pascal). Une valeur supérieure à 200 ne peut pas être en
     * bar pour un instrument du froid : c'est alors des pascals.
     */
    private fun convertir(grandeur: Grandeur, valeur: Double): Double = when (grandeur) {
        Grandeur.BASSE_PRESSION, Grandeur.HAUTE_PRESSION, Grandeur.PRESSION ->
            if (kotlin.math.abs(valeur) > 200) Unites.paEnBar(valeur) else valeur
        else -> valeur
    }

    private const val ETAT_SANS_MESURE = 0x0800
    private val CANAUX_BATTERIE = setOf(0x26, 0x27, 0x31)

    /** Les canaux d'un manifold testo, relevés sur un 558s. */
    private val CANAUX_MANIFOLD = mapOf(
        0x01 to Grandeur.BASSE_PRESSION,
        0x02 to Grandeur.HAUTE_PRESSION,
        0x03 to Grandeur.TEMPERATURE_1,
        0x04 to Grandeur.TEMPERATURE_2,
        0x0F to Grandeur.EVAPORATION_INSTRUMENT,
        0x10 to Grandeur.CONDENSATION_INSTRUMENT,
    )
}

/**
 * Les propriétés de mesure des sondes testo, telles que les nomment les listes de
 * fonctions embarquées dans testo Smart (bibliothèque `libembedded_devices`).
 */
object Proprietes {

    private val GRANDEURS = mapOf(
        "LineTemperature" to Grandeur.TEMPERATURE,
        "Temperature" to Grandeur.TEMPERATURE,
        "SurfaceTemperature" to Grandeur.TEMPERATURE_SURFACE,
        "PlungeTemperature" to Grandeur.TEMPERATURE,
        "AirTemperature" to Grandeur.TEMPERATURE_AIR,
        "WaterTemperature" to Grandeur.TEMPERATURE,
        "Humidity" to Grandeur.HUMIDITE,
        "Velocity" to Grandeur.VITESSE_AIR,
        "DifferentialPressure" to Grandeur.PRESSION,
        "PressureLow" to Grandeur.BASSE_PRESSION,
        "PressureHigh" to Grandeur.HAUTE_PRESSION,
        "VacuumPressure" to Grandeur.VIDE,
    )

    fun grandeur(propriete: String): Grandeur? = GRANDEURS[propriete]

    /** Ce à quoi s'abonner, modèle par modèle, si l'abonnement global ne donne rien. */
    fun pourModele(modele: String): List<String> = when {
        "115" in modele -> listOf("LineTemperature")
        "915" in modele -> listOf("Temperature")
        "805" in modele -> listOf("SurfaceTemperature")
        "605" in modele -> listOf("AirTemperature", "Humidity")
        "905" in modele -> listOf("AirTemperature")
        "405" in modele || "410" in modele -> listOf("Temperature", "Velocity")
        "510" in modele || "549" in modele -> listOf("DifferentialPressure")
        "550" in modele -> listOf("PressureLow", "PressureHigh")
        "552" in modele -> listOf("VacuumPressure", "AirTemperature")
        "104" in modele -> listOf("SurfaceTemperature", "PlungeTemperature")
        else -> GRANDEURS.keys.toList()
    } + "BatteryLevel"
}

/** Recolle les messages SACP découpés en paquets BLE, à partir de la longueur annoncée. */
class AssembleurTesto {

    private var tampon = ByteArray(0)

    fun ajouter(paquet: ByteArray): List<TramesTesto.Message> {
        tampon += paquet
        val sorties = mutableListOf<TramesTesto.Message>()
        while (tampon.size >= TramesTesto.TAILLE_EN_TETE) {
            val crcTete = Crc16Modbus.calculer(tampon, 0, 6)
            if (tampon.u16le(6) != crcTete) {
                tampon = tampon.copyOfRange(1, tampon.size)
                continue
            }
            val longueur = tampon.u32le(2)
            if (longueur > 65_536) { tampon = tampon.copyOfRange(1, tampon.size); continue }
            val total = TramesTesto.TAILLE_EN_TETE + longueur.toInt()
            if (tampon.size < total) break
            val charge = if (longueur >= 2) tampon.copyOfRange(TramesTesto.TAILLE_EN_TETE, total - 2) else ByteArray(0)
            val crcOk = longueur < 2 || Crc16Modbus.calculer(charge) == tampon.u16le(total - 2)
            if (crcOk) sorties += TramesTesto.Message(tampon.u8(0), tampon.u8(1), charge)
            tampon = tampon.copyOfRange(total, tampon.size)
        }
        return sorties
    }
}
