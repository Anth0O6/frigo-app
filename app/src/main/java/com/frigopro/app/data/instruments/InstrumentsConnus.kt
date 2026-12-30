package com.frigopro.app.data.instruments

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Où une sonde est posée : c'est ce qui dit au calcul quoi faire de sa mesure. */
enum class Role(val libelle: String, val court: String) {
    ASPIRATION("Ligne d'aspiration", "Aspiration"),
    LIQUIDE("Ligne liquide", "Liquide"),
    REFOULEMENT("Refoulement", "Refoulement"),
    REPRISE("Reprise d'air", "Reprise"),
    SOUFFLAGE("Soufflage", "Soufflage"),
    EXTERIEUR("Air extérieur", "Extérieur"),
    AMBIANCE("Ambiance", "Ambiance"),
    EAU_ALLER("Eau glacée, aller", "Eau aller"),
    EAU_RETOUR("Eau glacée, retour", "Eau retour"),
    LIBRE("Non attribuée", "Libre"),
}

/**
 * Un instrument appairé, tel que le technicien l'a nommé.
 *
 * L'adresse Bluetooth est l'identité : le nom diffusé par l'appareil (« T115i »,
 * « EMG-40V ») est le même pour toutes les sondes d'un modèle, et deux pinces
 * identiques sur la même installation sont le cas ordinaire. C'est pourquoi on
 * les renomme — « Pince aspi », « Pince liquide » — et on leur donne une couleur.
 */
@Serializable
data class InstrumentConnu(
    val adresse: String,
    val marque: Marque,
    val famille: Famille,
    val modele: String,
    val categorie: Categorie,
    val codeType: Int? = null,
    val nom: String,
    val role: Role = Role.LIBRE,
    val couleur: Int = 0,
    val vuLe: Long = 0,
    /** Ce qu'on ajoute à ce que la sonde lit, zéro des pressions compris (voir [Corrections]). */
    val decalages: Map<Grandeur, Double> = emptyMap(),
)

/** Où le registre est écrit : une chaîne, n'importe où. */
interface RangementInstruments {
    fun lire(): String?
    fun ecrire(contenu: String)
}

/**
 * Les instruments connus du téléphone.
 *
 * Ils ne vont **pas en base**, et c'est délibéré : une sonde appairée est un
 * réglage du téléphone, pas une donnée de l'entreprise — elle ne part pas dans
 * une sauvegarde destinée à un autre téléphone, qui aurait d'autres sondes, et
 * l'adresse Bluetooth d'un appareil n'a pas de sens ailleurs. Les mettre en base
 * aurait demandé une migration, un schéma, un cas de test et un format de
 * sauvegarde pour quelque chose qui se refait en deux gestes. Un JSON dans les
 * préférences suffit, et se lit sans Android dans les tests.
 */
class InstrumentsConnus(private val rangement: RangementInstruments) {

    private val json = Json { ignoreUnknownKeys = true }

    private val _liste = MutableStateFlow(charger())
    val liste: StateFlow<List<InstrumentConnu>> = _liste.asStateFlow()

    fun trouver(adresse: String): InstrumentConnu? = _liste.value.firstOrNull { it.adresse == adresse }

    fun enregistrer(instrument: InstrumentConnu) {
        val propre = instrument.copy(nom = instrument.nom.trim().ifEmpty { instrument.modele })
        _liste.update { liste -> (liste.filterNot { it.adresse == propre.adresse } + propre).sortedBy { it.nom.lowercase() } }
        ecrire()
    }

    /** Le premier nom libre : « T115i », puis « T115i 2 »… */
    fun nomPropose(modele: String): String {
        val pris = _liste.value.map { it.nom }.toSet()
        if (modele !in pris) return modele
        return (2..99).map { "$modele $it" }.first { it !in pris }
    }

    /** La première couleur qu'aucun instrument ne porte encore. */
    fun couleurProposee(): Int {
        val prises = _liste.value.map { it.couleur }.toSet()
        return (0 until NOMBRE_COULEURS).firstOrNull { it !in prises } ?: (_liste.value.size % NOMBRE_COULEURS)
    }

    fun oublier(adresse: String) {
        _liste.update { liste -> liste.filterNot { it.adresse == adresse } }
        ecrire()
    }

    fun vu(adresse: String, instant: Long) {
        if (trouver(adresse) == null) return
        _liste.update { liste -> liste.map { if (it.adresse == adresse) it.copy(vuLe = instant) else it } }
        ecrire()
    }

    /** Pose ces décalages et laisse les autres ; un décalage nul se retire. */
    fun decaler(adresse: String, decalages: Map<Grandeur, Double>) {
        _liste.update { liste ->
            liste.map { i ->
                if (i.adresse == adresse) i.copy(decalages = (i.decalages + decalages).filterValues { it != 0.0 }) else i
            }
        }
        ecrire()
    }

    private fun charger(): List<InstrumentConnu> =
        rangement.lire()?.let { runCatching { json.decodeFromString<List<InstrumentConnu>>(it) }.getOrNull() } ?: emptyList()

    private fun ecrire() = rangement.ecrire(json.encodeToString(_liste.value))

    companion object {
        const val NOMBRE_COULEURS = 6
    }
}
