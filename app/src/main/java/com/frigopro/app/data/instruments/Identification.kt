package com.frigopro.app.data.instruments

/** Les deux marques que l'application sait lire. */
enum class Marque(val libelle: String) { ELITECH("Elitech"), TESTO("testo") }

/** Ce que fait l'instrument, pour l'icône et pour proposer un rôle. */
enum class Categorie(val libelle: String) {
    MANIFOLD("Manifold"),
    MANO("Manomètre"),
    PINCE("Pince de température"),
    THERMOMETRE("Thermomètre"),
    INFRAROUGE("Thermomètre infrarouge"),
    THERMO_HYGROMETRE("Thermo-hygromètre"),
    ANEMOMETRE("Anémomètre"),
    PRESSION_DIFFERENTIELLE("Manomètre différentiel"),
    VACUOMETRE("Vacuomètre"),
    POMPE("Pompe à vide"),
    BALANCE("Balance de charge"),
    DETECTEUR("Détecteur de fuite"),
}

/**
 * La façon dont un instrument range ses mesures dans ses trames.
 *
 * Chez Elitech, **le protocole est unique** (« AA 55 », voir [TramesElitech]) mais
 * la disposition des valeurs change d'une famille à l'autre : un DMG envoie ses
 * saturations, un LMG non, un EMG de nouvelle génération y ajoute le vide et le
 * poids. Les deux plus anciens protocoles de la marque, `FF 55` et l'ASCII
 * « AT+ », restent lus mais sont marqués expérimentaux : leurs échelles n'ont pas
 * pu être vérifiées sur un appareil. testo n'a qu'un protocole, SACP, qui se
 * décrit lui-même (voir [TramesTesto]).
 */
enum class Famille(val experimentale: Boolean = false) {
    ELITECH_DMG,
    ELITECH_LMG,
    ELITECH_EMG,
    ELITECH_PT,
    ELITECH_ICT,
    ELITECH_IPT,
    ELITECH_IPT01,
    ELITECH_VIDE,
    ELITECH_POMPE,
    ELITECH_BALANCE,
    ELITECH_FUITE,
    ELITECH_ANCIEN_SMG(experimentale = true),
    ELITECH_ANCIEN_LMG(experimentale = true),
    ELITECH_AT(experimentale = true),
    TESTO_SACP,
}

/** Ce que la publicité Bluetooth d'un instrument permet de savoir avant de s'y connecter. */
data class Identite(
    val marque: Marque,
    val modele: String,
    val categorie: Categorie,
    val famille: Famille,
    /** Le code de type Elitech, recopié dans chaque trame envoyée ; `null` chez testo. */
    val codeType: Int? = null,
)

/**
 * Reconnaître un instrument d'après ce qu'il annonce, **avant** toute connexion.
 *
 * Chez Elitech, le type est dans les deux premiers octets des données
 * constructeur de la publicité (type AD 0xFF), écrits gros-boutiste : `01 32` est
 * un EMG-40V de nouvelle génération. La table vient de l'application Elitech
 * Tools 6.3 ; un code inconnu n'est **pas** deviné d'après un voisin, il est
 * ignoré — se connecter à un appareil dont on ne sait pas lire les trames
 * afficherait des chiffres faux.
 *
 * testo n'annonce pas de type : on le reconnaît à son nom, et à défaut au
 * service `FFF0` qu'il est seul à annoncer parmi les instruments du métier.
 */
object Identification {

    fun identifier(nom: String?, publicite: ByteArray?): Identite? {
        val nomPropre = nom?.trim().orEmpty()
        val donnees = publicite?.let { ADs.donneesConstructeur(it) }
        if (donnees != null && donnees.size >= 2) {
            elitech(donnees.u16be(0))?.let { return it }
        }
        ancienElitech(nomPropre)?.let { return it }
        testo(nomPropre)?.let { return it }
        if (publicite != null && ADs.annonceService16(publicite, 0xFFF0)) {
            return Identite(Marque.TESTO, "testo", Categorie.THERMOMETRE, Famille.TESTO_SACP)
        }
        return null
    }

    /** Le modèle et la famille d'un code de type Elitech, ou `null` s'il est inconnu. */
    fun elitech(code: Int): Identite? {
        fun e(modele: String, categorie: Categorie, famille: Famille) =
            Identite(Marque.ELITECH, modele, categorie, famille, code)

        return when (code) {
            2, 3 -> e("VGW-mini", Categorie.VACUOMETRE, Famille.ELITECH_VIDE)
            4, 5 -> e("be cool V1 smart", Categorie.VACUOMETRE, Famille.ELITECH_VIDE)
            6 -> e("VGW-760Pro", Categorie.VACUOMETRE, Famille.ELITECH_VIDE)
            7 -> e("ROVAC Pro", Categorie.VACUOMETRE, Famille.ELITECH_VIDE)
            13 -> e("be cool M4", Categorie.VACUOMETRE, Famille.ELITECH_VIDE)
            256 -> e("EMG-20V", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            257 -> e("EMG-20VW", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            258 -> e("EMG-40V", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            259 -> e("EMG-40VW", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            260 -> e("MS-2000", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            261 -> e("MS-2000S", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            262 -> e("MS-4000", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            263 -> e("MS-4000S", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            in 264..273 -> e("Manifold Elitech", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_SMG)
            in 274..287 -> e("LMG-10W", Categorie.MANIFOLD, Famille.ELITECH_ANCIEN_LMG)
            288 -> e("DMG-4B", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            289, 293 -> e("MS-100", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            290 -> e("DMG-10X", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            291 -> e("DMG-4B-41", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            292 -> e("ROCOOL Mini", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            in 294..303 -> e("Manifold Elitech", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            305, 309 -> e("EMG-20V", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            306 -> e("EMG-40V", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            307 -> e("MS-2000", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            308 -> e("MS-4000", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            310 -> e("OMG-40V", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            304, in 311..319 -> e("MS-1000S", Categorie.MANIFOLD, Famille.ELITECH_EMG)
            322 -> e("LMG-10W-41", Categorie.MANIFOLD, Famille.ELITECH_LMG)
            in 320..335 -> e("LMG-10W", Categorie.MANIFOLD, Famille.ELITECH_LMG)
            336 -> e("DMG-5B", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            337 -> e("MS-100 Plus", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            338 -> e("MS-200Plus", Categorie.MANIFOLD, Famille.ELITECH_DMG)
            352 -> e("PT-500Pro", Categorie.MANO, Famille.ELITECH_PT)
            353 -> e("PT-800Pro", Categorie.MANO, Famille.ELITECH_PT)
            368 -> e("MS-810", Categorie.MANIFOLD, Famille.ELITECH_LMG)
            369, 372 -> e("MS-870", Categorie.MANIFOLD, Famille.ELITECH_LMG)
            370, 371 -> e("Manifold Elitech", Categorie.MANIFOLD, Famille.ELITECH_LMG)
            513 -> e("SRL-100", Categorie.BALANCE, Famille.ELITECH_BALANCE)
            in 514..550, 610, 611, 641, 753 -> e("Balance Elitech", Categorie.BALANCE, Famille.ELITECH_BALANCE)
            775 -> e("SVP-DC", Categorie.POMPE, Famille.ELITECH_POMPE)
            776 -> e("SVP-HS", Categorie.POMPE, Famille.ELITECH_POMPE)
            778 -> e("SVP-7plus", Categorie.POMPE, Famille.ELITECH_POMPE)
            1024 -> e("ICT-220", Categorie.PINCE, Famille.ELITECH_ICT)
            1025 -> e("ICT-220S", Categorie.PINCE, Famille.ELITECH_ICT)
            1056, 1090, 1091 -> e("IPT-01S", Categorie.THERMO_HYGROMETRE, Famille.ELITECH_IPT01)
            1057 -> e("IPT-01", Categorie.THERMO_HYGROMETRE, Famille.ELITECH_IPT01)
            1124, 1125 -> e("IPT-100", Categorie.THERMO_HYGROMETRE, Famille.ELITECH_IPT)
            in 1026..1279 -> e("Sonde Elitech", Categorie.THERMO_HYGROMETRE, Famille.ELITECH_IPT)
            1298, 1299 -> e("Inframate PPM", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            1301 -> e("Inframate 3in1", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            1302 -> e("TracePro 780", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            1303 -> e("TracePro 580", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            1304 -> e("TracePro 790", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            1312 -> e("Inframate X", Categorie.DETECTEUR, Famille.ELITECH_FUITE)
            else -> null
        }
    }

    /** Les appareils d'avant le protocole AA 55, qui n'annoncent qu'un nom. */
    private fun ancienElitech(nom: String): Identite? = when (nom.uppercase()) {
        "DPGW", "DPGW-S1" -> Identite(Marque.ELITECH, "PGW / PT", Categorie.MANO, Famille.ELITECH_AT)
        "VGW-760", "VACUUM_1" -> Identite(Marque.ELITECH, "VGW-760", Categorie.VACUOMETRE, Famille.ELITECH_AT)
        else -> null
    }

    private val MODELE_TESTO = Regex("""(?i)(?:testo\s*)?\bT?(104|115|405|410|510|549|550|552|557|558|570|605|805|905|915)([is]?)\b""")

    /** Le nom d'une sonde testo contient son numéro de modèle : « T115i », « testo 605i ». */
    fun testo(nom: String): Identite? {
        val trouve = MODELE_TESTO.find(nom) ?: return null
        val numero = trouve.groupValues[1]
        val suffixe = trouve.groupValues[2].lowercase()
        val modele = "testo $numero$suffixe"
        val categorie = when (numero) {
            "115" -> Categorie.PINCE
            "915", "104" -> Categorie.THERMOMETRE
            "805" -> Categorie.INFRAROUGE
            "605" -> Categorie.THERMO_HYGROMETRE
            "905" -> Categorie.THERMOMETRE
            "405", "410" -> Categorie.ANEMOMETRE
            "510" -> Categorie.PRESSION_DIFFERENTIELLE
            "549" -> Categorie.MANO
            "552" -> Categorie.VACUOMETRE
            else -> Categorie.MANIFOLD
        }
        return Identite(Marque.TESTO, modele, categorie, Famille.TESTO_SACP)
    }
}

/** Lecture des structures AD d'une publicité BLE : longueur, type, données. */
internal object ADs {

    private fun structures(octets: ByteArray): Sequence<Pair<Int, ByteArray>> = sequence {
        var i = 0
        while (i < octets.size) {
            val longueur = octets.u8(i)
            if (longueur == 0 || i + longueur > octets.size - 1) break
            val type = octets.u8(i + 1)
            yield(type to octets.copyOfRange(i + 2, i + 1 + longueur))
            i += longueur + 1
        }
    }

    /** Les données constructeur (type 0xFF), identifiant de société compris. */
    fun donneesConstructeur(octets: ByteArray): ByteArray? =
        structures(octets).firstOrNull { it.first == 0xFF }?.second

    /** La publicité annonce-t-elle ce service 16 bits (types 0x02 et 0x03) ? */
    fun annonceService16(octets: ByteArray, service: Int): Boolean =
        structures(octets).any { (type, donnees) ->
            (type == 0x02 || type == 0x03) &&
                (0 until donnees.size / 2).any { donnees.u16le(it * 2) == service }
        }
}
