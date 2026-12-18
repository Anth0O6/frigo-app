package com.frigopro.app.data.instruments

import kotlin.math.pow

/**
 * Le protocole « AA 55 » d'Elitech, et ses deux ancêtres.
 *
 * Toute la gamme actuelle — manifolds DMG, LMG, MS, EMG, manos PT-Pro, pinces
 * ICT, sondes IPT, vacuomètres, pompes, balances, détecteurs — parle le même
 * protocole sur le service BLE `FCFD` (notification sur `FCFD`, écriture sur
 * `FCFE`). Une trame se lit ainsi, gros-boutiste :
 *
 * ```
 * AA 55 | longueur totale (2) | type d'appareil (2) | 00 00 | fonction (1) | données… | CRC (2) | 0D 0A
 * ```
 *
 * La fonction 04 est la mesure poussée par l'appareil, une fois l'envoi
 * automatique activé (registre 0x0079). Les pressions arrivent en **psi × 10,
 * relatifs**, quelle que soit l'unité affichée sur l'appareil — l'octet d'unité
 * ne sert qu'à son écran — et les températures en **°C × 10**. Les valeurs
 * supérieures ou égales à 32 757 sont des codes (sonde absente, hors gamme).
 *
 * Tout ce qui suit a été relevé dans Elitech Tools 6.3 (code Java et module
 * JavaScript), voir le document « Protocoles Bluetooth Elitech et testo ».
 */
object TramesElitech {

    const val FONCTION_ECRITURE = 0x01
    const val FONCTION_LECTURE = 0x02
    const val FONCTION_ECRITURE_MULTIPLE = 0x03
    const val FONCTION_MESURE = 0x04
    const val FONCTION_FLUIDES = 0x10

    /** Registre de l'envoi automatique ; 5 est la valeur que pose l'application Elitech. */
    const val REGISTRE_ENVOI_AUTO = 0x0079
    const val REGISTRE_FLUIDE = 0x03E8

    private const val CODE_MIN = 32757

    // — Commandes ———————————————————————————————————————————————————————————

    fun trame(type: Int, fonction: Int, donnees: ByteArray): ByteArray {
        val longueur = 2 + 2 + 2 + 2 + 1 + donnees.size + 2 + 2
        val t = ByteArray(longueur)
        t[0] = 0xAA.toByte(); t[1] = 0x55
        t[2] = (longueur shr 8).toByte(); t[3] = longueur.toByte()
        t[4] = (type shr 8).toByte(); t[5] = type.toByte()
        t[8] = fonction.toByte()
        donnees.copyInto(t, 9)
        val crc = Crc16Modbus.calculer(t, 0, longueur - 4)
        t[longueur - 4] = (crc shr 8).toByte()
        t[longueur - 3] = crc.toByte()
        t[longueur - 2] = 0x0D; t[longueur - 1] = 0x0A
        return t
    }

    fun ecrireRegistre(type: Int, registre: Int, valeur: Int): ByteArray =
        trame(type, FONCTION_ECRITURE, octets16(registre, valeur))

    fun lireRegistres(type: Int, registre: Int, nombre: Int): ByteArray =
        trame(type, FONCTION_LECTURE, octets16(registre, nombre))

    /** Ce qui déclenche l'envoi des mesures, environ deux fois par seconde. */
    fun demarrerEnvoi(type: Int): ByteArray = ecrireRegistre(type, REGISTRE_ENVOI_AUTO, 5)

    /** Les fluides embarqués dans l'appareil, huit caractères chacun. */
    fun demanderFluides(type: Int): ByteArray = trame(type, FONCTION_FLUIDES, byteArrayOf(1))

    /** Choisit le fluide sur l'appareil : quatre registres, huit caractères ASCII. */
    fun choisirFluide(type: Int, fluide: String): ByteArray {
        val nom = fluide.uppercase().take(8).toByteArray(Charsets.US_ASCII).copyOf(8)
        return trame(type, FONCTION_ECRITURE_MULTIPLE, octets16(REGISTRE_FLUIDE, 4) + nom)
    }

    /** Ancien protocole FF 55 (EMG d'avant 2023, MS-2000, LMG-10W d'origine). */
    fun demarrerEnvoiAncien(type: Int): ByteArray {
        val t = ByteArray(11)
        t[0] = 0xFF.toByte(); t[1] = 0x55; t[2] = (t.size - 7).toByte()
        t[3] = (type shr 8).toByte(); t[4] = type.toByte()
        t[5] = 3; t[6] = 2
        val crc = Crc16Modbus.calculer(t, 0, t.size - 4)
        t[7] = (crc shr 8).toByte(); t[8] = crc.toByte()
        t[9] = 0x0D; t[10] = 0x0A
        return t
    }

    /** Protocole ASCII des PGW, PT-500/800 et VGW-760 : « AT+SEAR=0 ». */
    fun demarrerEnvoiAt(): ByteArray {
        val t = ByteArray(14)
        t[0] = 0xFF.toByte()
        "AT+SEAR=0".toByteArray(Charsets.US_ASCII).copyInto(t, 2)
        t[1] = (t.size - 5).toByte()
        var somme = 0
        for (i in 0 until t.size - 3) somme += t[i].toInt()
        t[t.size - 3] = somme.toByte()
        t[t.size - 2] = 0x55; t[t.size - 1] = 0xAA.toByte()
        return t
    }

    private fun octets16(vararg valeurs: Int): ByteArray =
        ByteArray(valeurs.size * 2) { i -> (if (i % 2 == 0) valeurs[i / 2] shr 8 else valeurs[i / 2]).toByte() }

    // — Lecture ——————————————————————————————————————————————————————————————

    /**
     * Ce que dit une trame complète, d'après la famille de l'appareil.
     *
     * Une trame qui n'est pas une mesure (acquittement, réglages) rend
     * [Lecture.RIEN] : elle est normale, et l'ignorer vaut mieux que l'interpréter.
     */
    fun lire(famille: Famille, t: ByteArray): Lecture = runCatching {
        when (famille) {
            Famille.ELITECH_ANCIEN_SMG -> lireAncienSmg(t)
            Famille.ELITECH_ANCIEN_LMG -> lireAncienLmg(t)
            Famille.ELITECH_AT -> lireAt(t)
            else -> {
                if (t.size < 13 || t.u8(0) != 0xAA || t.u8(8) != FONCTION_MESURE) return Lecture.RIEN
                when (famille) {
                    Famille.ELITECH_DMG -> lireDmg(t)
                    Famille.ELITECH_LMG -> lireLmg(t)
                    Famille.ELITECH_EMG -> lireEmg(t)
                    Famille.ELITECH_PT -> lirePt(t)
                    Famille.ELITECH_ICT -> lireIct(t)
                    Famille.ELITECH_IPT -> lireIpt(t)
                    Famille.ELITECH_IPT01 -> lireIpt01(t)
                    Famille.ELITECH_VIDE -> lireVide(t)
                    Famille.ELITECH_POMPE -> lirePompe(t)
                    Famille.ELITECH_BALANCE -> lireBalance(t)
                    Famille.ELITECH_FUITE -> lireFuite(t)
                    else -> Lecture.RIEN
                }
            }
        }
    }.getOrDefault(Lecture.RIEN)

    /** Accumule les grandeurs d'une trame, codes d'anomalie compris. */
    private class Collecte {
        val mesures = mutableListOf<Mesure>()
        val anomalies = mutableMapOf<Grandeur, Anomalie>()
        var batterie: Int? = null
        var fluide: String? = null

        fun pression(g: Grandeur, brut: Int) {
            if (brut >= CODE_MIN) {
                anomalies[g] = when (brut) {
                    32760 -> Anomalie.HORS_GAMME_HAUT
                    32767 -> Anomalie.ABSENTE
                    else -> Anomalie.ERREUR
                }
            } else {
                mesures += Mesure(g, Unites.psiEnBar(brut / 10.0))
            }
        }

        fun temperature(g: Grandeur, brut: Int, diviseur: Double = 10.0) {
            if (brut >= CODE_MIN) {
                anomalies[g] = when (brut) {
                    32760, 32767 -> Anomalie.ABSENTE
                    32761 -> Anomalie.HORS_GAMME_HAUT
                    32762 -> Anomalie.HORS_GAMME_BAS
                    else -> Anomalie.ERREUR
                }
            } else {
                mesures += Mesure(g, brut / diviseur)
            }
        }

        fun ajouter(g: Grandeur, valeur: Double) {
            mesures += Mesure(g, valeur)
        }

        fun lecture() = Lecture(mesures.toList(), anomalies.toMap(), batterie, fluide)
    }

    private fun lireDmg(t: ByteArray): Lecture {
        if (t.size < 35) return Lecture.RIEN
        val c = Collecte()
        c.pression(Grandeur.BASSE_PRESSION, t.s16be(9))
        c.pression(Grandeur.HAUTE_PRESSION, t.s16be(11))
        c.fluide = t.ascii(13, 8).ifBlank { null }
        c.temperature(Grandeur.EVAPORATION_INSTRUMENT, t.s16be(21))
        c.temperature(Grandeur.CONDENSATION_INSTRUMENT, t.s16be(23))
        // Les deux températures de ligne ne sont présentes que si des sondes sont
        // liées au manifold ; une trame courte n'en porte pas.
        if (t.size > 40) {
            if (t.u16be(35) > 0) c.temperature(Grandeur.TEMPERATURE_1, t.s16be(31))
            if (t.u16be(37) > 0) c.temperature(Grandeur.TEMPERATURE_2, t.s16be(33))
        }
        return c.lecture()
    }

    private fun lireLmg(t: ByteArray): Lecture {
        if (t.size <= 32) return Lecture.RIEN
        val c = Collecte()
        c.pression(Grandeur.BASSE_PRESSION, t.s16be(9))
        c.temperature(Grandeur.TEMPERATURE_1, t.s16be(11))
        c.pression(Grandeur.HAUTE_PRESSION, t.s16be(13))
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(15))
        c.fluide = t.ascii(17, 8).ifBlank { null }
        return c.lecture()
    }

    /** EMG nouvelle génération (EMG-40V Pro…) : manifold, vacuomètre et balance. */
    private fun lireEmg(t: ByteArray): Lecture {
        if (t.size <= 52) return Lecture.RIEN
        val c = Collecte()
        c.pression(Grandeur.BASSE_PRESSION, t.s16be(15))
        c.temperature(Grandeur.TEMPERATURE_1, t.s16be(17))
        c.pression(Grandeur.HAUTE_PRESSION, t.s16be(19))
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(21))
        c.fluide = t.ascii(23, 8).ifBlank { null }
        val vide = t.u32be(33)
        if (vide < HORS_GAMME_32) c.ajouter(Grandeur.VIDE, vide.toDouble()) else c.anomalies[Grandeur.VIDE] = Anomalie.ABSENTE
        val poids = t.u32be(39)
        if (poids < HORS_GAMME_32) c.ajouter(Grandeur.POIDS, poids / 1000.0)
        return c.lecture()
    }

    private fun lirePt(t: ByteArray): Lecture {
        if (t.size <= 32) return Lecture.RIEN
        val c = Collecte()
        c.pression(Grandeur.PRESSION, t.s16be(11))
        c.temperature(Grandeur.TEMPERATURE, t.s16be(13))
        c.fluide = t.ascii(15, 8).ifBlank { null }
        return c.lecture()
    }

    private fun lireIct(t: ByteArray): Lecture {
        if (t.size <= 30) return Lecture.RIEN
        val c = Collecte()
        c.temperature(Grandeur.TEMPERATURE_1, t.s16be(19))
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(27))
        return c.lecture()
    }

    private fun lireIpt(t: ByteArray): Lecture {
        if (t.size <= 32) return Lecture.RIEN
        val c = Collecte()
        c.temperature(Grandeur.TEMPERATURE_AIR, t.s16be(9))
        c.temperature(Grandeur.HUMIDITE, t.s16be(15))
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(21))
        return c.lecture()
    }

    private fun lireIpt01(t: ByteArray): Lecture {
        if (t.size <= 20) return Lecture.RIEN
        val c = Collecte()
        c.temperature(Grandeur.TEMPERATURE_AIR, t.s16be(9))
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(11))
        c.temperature(Grandeur.HUMIDITE, t.s16be(13))
        return c.lecture()
    }

    private fun lireVide(t: ByteArray): Lecture {
        if (t.size <= 28) return Lecture.RIEN
        val c = Collecte()
        val microns = t.u32be(9)
        if (microns < HORS_GAMME_32) c.ajouter(Grandeur.VIDE, microns.toDouble()) else c.anomalies[Grandeur.VIDE] = Anomalie.HORS_GAMME_HAUT
        c.batterie = t.u8(28).takeIf { it in 0..100 }
        return c.lecture()
    }

    private fun lirePompe(t: ByteArray): Lecture {
        if (t.size <= 26) return Lecture.RIEN
        val c = Collecte()
        c.ajouter(Grandeur.VIDE, t.u16be(11).toDouble())
        c.temperature(Grandeur.TEMPERATURE, t.s16be(13))
        c.batterie = t.u16be(15).takeIf { it in 0..100 }
        return c.lecture()
    }

    private fun lireBalance(t: ByteArray): Lecture {
        if (t.size <= 38) return Lecture.RIEN
        val c = Collecte()
        c.ajouter(Grandeur.POIDS, (t.u32be(9).toInt()) / 1000.0)
        c.batterie = t.u8(32).takeIf { it in 0..100 }
        return c.lecture()
    }

    private fun lireFuite(t: ByteArray): Lecture {
        val c = Collecte()
        c.ajouter(Grandeur.FUITE, t.u16be(9).toDouble())
        return c.lecture()
    }

    /** Facteur vers le bar d'une valeur affichée dans une unité de l'ancien protocole. */
    private fun versBar(codeUnite: Int): Double = when (codeUnite) {
        1 -> Unites.BAR_PAR_PSI
        2 -> 0.980665
        5 -> 1.0
        6 -> 0.01
        7 -> 10.0
        else -> Unites.BAR_PAR_PSI
    }

    private fun lireAncienSmg(t: ByteArray): Lecture {
        if (t.size < 30 || t.u8(0) != 0xFF || t.u8(1) != 0x55 || t.u8(5) != 3) return Lecture.RIEN
        val facteur = versBar(t.u8(6))
        val c = Collecte()
        fun p(g: Grandeur, i: Int) {
            val brut = t.s16be(i)
            if (brut >= 32764) c.anomalies[g] = Anomalie.ERREUR else c.ajouter(g, brut / 10.0 * facteur)
        }
        p(Grandeur.BASSE_PRESSION, 8)
        c.temperature(Grandeur.TEMPERATURE_1, t.s16be(10))
        p(Grandeur.HAUTE_PRESSION, 16)
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(18))
        return c.lecture()
    }

    private fun lireAncienLmg(t: ByteArray): Lecture {
        if (t.size < 30 || t.u8(0) != 0xFF || t.u8(1) != 0x55) return Lecture.RIEN
        val facteur = versBar(t.u8(22))
        val precisionP = 10.0.pow(t.u8(24).coerceIn(0, 3))
        val precisionT = 10.0.pow(t.u8(25).coerceIn(0, 3))
        val c = Collecte()
        c.ajouter(Grandeur.BASSE_PRESSION, t.s16be(6) / precisionP * facteur)
        c.ajouter(Grandeur.HAUTE_PRESSION, t.s16be(8) / precisionP * facteur)
        c.temperature(Grandeur.TEMPERATURE_1, t.s16be(18), precisionT)
        c.temperature(Grandeur.TEMPERATURE_2, t.s16be(20), precisionT)
        return c.lecture()
    }

    private fun lireAt(t: ByteArray): Lecture {
        if (t.size < 25 || t.ascii(5, 4) != "PRES") return Lecture.RIEN
        val c = Collecte()
        val brut = t.u16be(18) * (if (t.u8(20) == '-'.code) -1 else 1)
        val bar = when (t.u8(17).toChar()) {
            '0' -> Unites.psiEnBar(brut / 10.0)
            '2' -> brut / 100.0 * 0.980665
            '4' -> brut / 100.0
            '5' -> brut / 100.0
            '6' -> brut / 1000.0 * 10.0
            else -> Unites.psiEnBar(brut / 10.0)
        }
        c.ajouter(Grandeur.PRESSION, bar)
        if (t.u8(16) == '2'.code || t.u8(16) == '3'.code) {
            val temp = t.u16be(22) * (if (t.u8(24) == '-'.code) -1 else 1)
            c.ajouter(Grandeur.TEMPERATURE, temp / 10.0)
        }
        return c.lecture()
    }

    /** Un entier 32 bits au-delà de 2²⁷ est le code « pas de mesure » d'Elitech. */
    private const val HORS_GAMME_32 = 134_217_728L
}

/**
 * Recolle les trames Elitech découpées en paquets BLE.
 *
 * Une notification BLE porte 20 octets tant que la taille de paquet n'a pas été
 * renégociée, et une trame d'EMG en fait 57 : elle arrive en trois morceaux. On
 * accumule, on cherche un en-tête, on attend la longueur annoncée, puis on vérifie
 * le contrôle. Une trame au contrôle faux est jetée octet par octet jusqu'au
 * prochain en-tête plausible, plutôt que de faire perdre tout le tampon.
 */
class AssembleurElitech {

    private var tampon = ByteArray(0)

    fun ajouter(paquet: ByteArray): List<ByteArray> {
        tampon += paquet
        val sorties = mutableListOf<ByteArray>()
        while (true) {
            val debut = (0 until tampon.size).firstOrNull { tampon.u8(it) == 0xAA || tampon.u8(it) == 0xFF } ?: run {
                tampon = ByteArray(0); return sorties
            }
            if (debut > 0) tampon = tampon.copyOfRange(debut, tampon.size)
            val longueur = longueurAttendue() ?: return sorties
            if (longueur < 8 || longueur > 512) { tampon = tampon.copyOfRange(1, tampon.size); continue }
            if (tampon.size < longueur) return sorties
            val trame = tampon.copyOfRange(0, longueur)
            if (valide(trame)) {
                sorties += trame
                tampon = tampon.copyOfRange(longueur, tampon.size)
            } else {
                tampon = tampon.copyOfRange(1, tampon.size)
            }
        }
    }

    private fun longueurAttendue(): Int? {
        if (tampon.size < 4) return null
        return when {
            tampon.u8(0) == 0xAA && tampon.u8(1) == 0x55 -> tampon.u16be(2)
            tampon.u8(0) == 0xFF && tampon.size >= 5 && tampon.ascii(2, 3) == "AT+" -> tampon.u8(1) + 5
            tampon.u8(0) == 0xFF && tampon.u8(1) == 0x55 -> tampon.u8(2) + 7
            tampon.u8(0) == 0xAA -> 0 // faux départ : un AA qui n'est pas suivi de 55
            else -> if (tampon.size >= 5) 0 else null
        }
    }

    private fun valide(t: ByteArray): Boolean = when {
        t.u8(0) == 0xAA || (t.u8(0) == 0xFF && t.u8(1) == 0x55 && t.ascii(2, 3) != "AT+") -> {
            val crc = Crc16Modbus.calculer(t, 0, t.size - 4)
            t.u16be(t.size - 4) == crc
        }
        else -> {
            var somme = 0
            for (i in 0 until t.size - 3) somme += t[i].toInt()
            (somme and 0xFF) == t.u8(t.size - 3) && t.u8(t.size - 2) == 0x55 && t.u8(t.size - 1) == 0xAA
        }
    }
}
