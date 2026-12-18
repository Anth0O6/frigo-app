package com.frigopro.app.data.instruments

import java.util.UUID

/** Un identifiant Bluetooth court, déplié dans la base standard du SIG. */
fun uuid16(court: Int): UUID = UUID.fromString(String.format("0000%04x-0000-1000-8000-00805f9b34fb", court))

/**
 * Ce qu'il faut savoir pour parler à une famille d'instruments.
 *
 * Le pilote ne connaît ni Android ni le Bluetooth : il dit sur quelles
 * caractéristiques écouter et écrire, quoi envoyer à l'ouverture, et ce que
 * signifie un paquet reçu. La connexion ([com.frigopro.app.data.instruments]
 * côté Android) fait le reste. C'est ce qui permet d'éprouver tout le dialogue
 * — y compris le découpage en paquets — sur la JVM.
 */
interface Pilote {
    val service: UUID
    val notification: UUID
    val ecriture: UUID

    /** Les messages à envoyer, dans l'ordre, une fois les notifications ouvertes. */
    fun ouverture(): List<ByteArray>

    /** Un paquet reçu ; rend ce qu'il a appris, éventuellement rien. */
    fun recevoir(paquet: ByteArray): Lecture

    /** Ce qu'il faut renvoyer quand l'instrument se tait depuis [silenceMs]. */
    fun relance(silenceMs: Long): List<ByteArray>

    companion object {
        fun pour(instrument: InstrumentConnu): Pilote = when (instrument.famille) {
            Famille.TESTO_SACP -> PiloteTesto(instrument.modele)
            else -> PiloteElitech(instrument.famille, instrument.codeType ?: 0)
        }
    }
}

class PiloteElitech(private val famille: Famille, private val type: Int) : Pilote {

    private val balance = famille == Famille.ELITECH_BALANCE
    private val assembleur = AssembleurElitech()

    // Les anciens protocoles passent par un module série générique ; la connexion
    // retombe sur la première paire notification / écriture trouvée si le service
    // annoncé ici n'existe pas.
    override val service: UUID = when {
        balance -> uuid16(0xCDD0)
        famille.experimentale -> uuid16(0xFFE0)
        else -> uuid16(0xFCFD)
    }
    override val notification: UUID = when {
        balance -> uuid16(0xCDD1)
        famille.experimentale -> uuid16(0xFFE1)
        else -> uuid16(0xFCFD)
    }
    override val ecriture: UUID = when {
        balance -> uuid16(0xCDD2)
        famille.experimentale -> uuid16(0xFFE1)
        else -> uuid16(0xFCFE)
    }

    override fun ouverture(): List<ByteArray> = listOf(demarrer())

    override fun recevoir(paquet: ByteArray): Lecture =
        assembleur.ajouter(paquet).map { TramesElitech.lire(famille, it) }.fold(Lecture.RIEN) { a, b -> a.fusionner(b) }

    override fun relance(silenceMs: Long): List<ByteArray> = if (silenceMs > 5_000) listOf(demarrer()) else emptyList()

    private fun demarrer(): ByteArray = when (famille) {
        Famille.ELITECH_ANCIEN_SMG, Famille.ELITECH_ANCIEN_LMG -> TramesElitech.demarrerEnvoiAncien(type)
        Famille.ELITECH_AT -> TramesElitech.demarrerEnvoiAt()
        else -> TramesElitech.demarrerEnvoi(type)
    }
}

/**
 * Le dialogue SACP d'une sonde ou d'un manifold testo.
 *
 * L'ouverture reprend celle de testo Smart : CONNECT, ENDIANNESS, puis un
 * abonnement global. Si rien n'arrive, on s'abonne propriété par propriété, avec
 * et sans le préfixe de groupe — les deux graphies existent dans les listes de
 * fonctions et seule une vraie sonde dira laquelle elle attend.
 */
class PiloteTesto(private val modele: String) : Pilote {

    private val assembleur = AssembleurTesto()
    private var transaction = 2
    private var relances = 0

    override val service: UUID = uuid16(0xFFF0)
    override val notification: UUID = uuid16(0xFFF2)
    override val ecriture: UUID = uuid16(0xFFF1)

    override fun ouverture(): List<ByteArray> = listOf(
        TramesTesto.connecter(),
        TramesTesto.endianness(),
        TramesTesto.abonner(suivante()),
    )

    override fun recevoir(paquet: ByteArray): Lecture =
        assembleur.ajouter(paquet)
            .filter { it.typeConnu == TramesTesto.Type.NOTIFICATION || it.typeConnu == TramesTesto.Type.SUCCESS }
            .map { TramesTesto.lireNotification(it.charge) }
            .fold(Lecture.RIEN) { a, b -> a.fusionner(b) }

    override fun relance(silenceMs: Long): List<ByteArray> {
        if (silenceMs < 4_000) return emptyList()
        relances++
        val proprietes = Proprietes.pourModele(modele)
        return when (relances) {
            1 -> proprietes.map { TramesTesto.abonner(suivante(), "DeviceParam.$it") }
            2 -> proprietes.map { TramesTesto.abonner(suivante(), it) }
            // Puis on interroge, ce qui marche même sans abonnement.
            else -> proprietes.map { TramesTesto.lire(suivante(), "DeviceParam.$it") }
        }
    }

    private fun suivante(): Int {
        transaction = (transaction + 1) and 0xFF
        return transaction
    }
}
