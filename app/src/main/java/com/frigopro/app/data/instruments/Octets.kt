package com.frigopro.app.data.instruments

/**
 * Le CRC-16 « Modbus » : registre initial 0xFFFF, polynôme réfléchi 0xA001.
 *
 * Les deux marques s'en servent, Elitech comme testo, et c'est un hasard
 * heureux plutôt qu'un standard du métier : les deux l'ont pris parce qu'il est
 * dans toutes les bibliothèques de microcontrôleur. Ce qui diffère est l'ordre
 * des deux octets sur le fil — Elitech écrit l'octet fort en premier, testo
 * l'octet faible — et c'est à l'appelant de le dire, pas à ce calcul.
 */
internal object Crc16Modbus {

    fun calculer(octets: ByteArray, debut: Int = 0, fin: Int = octets.size): Int {
        var crc = 0xFFFF
        for (i in debut until fin) {
            crc = crc xor (octets[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1
            }
        }
        return crc and 0xFFFF
    }
}

/** Un octet lu sans signe : `0xFF` vaut 255, pas -1. */
internal fun ByteArray.u8(i: Int): Int = this[i].toInt() and 0xFF

/** Entier 16 bits gros-boutiste, sans signe. */
internal fun ByteArray.u16be(i: Int): Int = (u8(i) shl 8) or u8(i + 1)

/** Entier 16 bits gros-boutiste, signé : c'est ainsi qu'Elitech code ses mesures. */
internal fun ByteArray.s16be(i: Int): Int = u16be(i).toShort().toInt()

/** Entier 32 bits gros-boutiste, sans signe, rendu en `Long` pour ne pas déborder. */
internal fun ByteArray.u32be(i: Int): Long =
    (u16be(i).toLong() shl 16) or u16be(i + 2).toLong()

/** Entier 16 bits petit-boutiste, sans signe : l'ordre de testo. */
internal fun ByteArray.u16le(i: Int): Int = u8(i) or (u8(i + 1) shl 8)

/** Entier 32 bits petit-boutiste, sans signe. */
internal fun ByteArray.u32le(i: Int): Long =
    u16le(i).toLong() or (u16le(i + 2).toLong() shl 16)

/** Flottant IEEE 754 simple précision, petit-boutiste. */
internal fun ByteArray.f32le(i: Int): Float = Float.fromBits(u32le(i).toInt())

/** Texte ASCII terminé par des zéros ou des espaces, comme le nom d'un fluide. */
internal fun ByteArray.ascii(debut: Int, longueur: Int): String =
    String(copyOfRange(debut, debut + longueur), Charsets.US_ASCII)
        .trimEnd('\u0000', ' ')
        .trim()

/** Représentation hexadécimale, pour l'écran de diagnostic et les tests. */
fun ByteArray.enHex(): String = joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

/** L'inverse de [enHex] : espaces tolérés. */
fun hexEnOctets(hex: String): ByteArray {
    val propre = hex.filterNot { it.isWhitespace() }
    require(propre.length % 2 == 0) { "Nombre impair de chiffres hexadécimaux" }
    return ByteArray(propre.length / 2) { i -> propre.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
}
