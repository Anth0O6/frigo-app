package com.frigopro.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Un point sur la carte, en degrés décimaux (WGS 84).
 *
 * Il se garde **entier** sur le téléphone, où il dit où la mesure a été prise,
 * et ne sort qu'**arrondi** ([versService]) : la météo d'un point et celle d'un
 * point situé à 500 m sont la même, et rien n'oblige à dire au service l'adresse
 * exacte d'un client.
 */
data class Position(val latitude: Double, val longitude: Double) {

    init {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Position hors du globe" }
    }

    /** Deux décimales, soit environ un kilomètre : la maille d'un modèle météo est plus large. */
    fun versService(): Position = Position(arrondi(latitude), arrondi(longitude))

    private fun arrondi(v: Double) = (v * 100).roundToLong() / 100.0
}

/** D'où vient la position d'une mesure : ce n'est pas la même précision. */
enum class OrigineLieu(val libelle: String) {
    /** Le téléphone lui-même, au moment de la mesure. */
    TELEPHONE("Position du téléphone"),

    /** L'adresse du client de l'intervention, géocodée : le bon site, à la rue près. */
    ADRESSE("Adresse du client"),

    /** Rien : pas d'autorisation, pas d'adresse, ou pas de réseau pour la chercher. */
    AUCUN("Lieu inconnu"),
}

/**
 * Le temps qu'il fait dehors, à un instant et en un lieu.
 *
 * Ce n'est **pas un relevé de station** : c'est la sortie d'un modèle de
 * prévision pour l'heure en cours, à la maille du kilomètre. Pour juger une
 * condensation ou un dégivrage, c'est le bon ordre de grandeur ; pour une
 * réception, la sonde d'air extérieur fait foi, et les deux sont gardés côte à
 * côte pour cette raison — leur écart dit d'ailleurs quelque chose (un groupe en
 * plein soleil, une toiture qui recycle son propre air chaud).
 *
 * La pression est **ramenée au niveau de la mer**, comme celle d'un bulletin :
 * c'est ce que publie le service, et la recalculer au sol demanderait l'altitude
 * du site, qu'on n'a pas. Elle ne sert donc à corriger aucun manomètre.
 */
data class ReleveMeteo(
    val temperatureC: Double?,
    val humiditePourcent: Double?,
    val pressionMerHpa: Double?,
    val ventMs: Double?,
    val ventDirectionDeg: Double?,
    val nebulositePourcent: Double?,
    /** Le pictogramme du service (« cloudy », « lightrain »…), traduit par [Meteo.ciel]. */
    val symbole: String,
    /** L'heure à laquelle la valeur du modèle s'applique. */
    val valableLe: Instant,
    val source: String = Meteo.SOURCE,
)

/** Pourquoi la météo manque, avec un message qui dit quoi faire. */
enum class RaisonMeteo(val message: String) {
    SANS_LIEU("Lieu inconnu : ni position du téléphone, ni adresse de client."),
    LIEU_INTROUVABLE("L'adresse du client n'a pas été trouvée."),
    PAS_DE_RESEAU("Pas de réseau : la météo pourra être ajoutée en sortant, dans l'heure."),
    SERVICE_INDISPONIBLE("Le service météo ne répond pas pour l'instant."),
    REPONSE_ILLISIBLE("Le service météo a répondu dans une forme inattendue."),
    TROP_TARD("Trop tard : le service ne donne que l'heure en cours et les suivantes, pas le passé."),
}

sealed interface ResultatMeteo {
    data class Reussi(val releve: ReleveMeteo) : ResultatMeteo
    data class Echec(val raison: RaisonMeteo) : ResultatMeteo
}

/** Une adresse devenue un point. */
data class LieuGeocode(val position: Position, val libelle: String)

/**
 * Ce qu'on demande au réseau pour une mesure : le point d'une adresse, et le
 * temps qu'il y fait.
 *
 * Le contrat est étroit, comme celui de [ServiceItineraire], et pour la même
 * raison : il s'éprouve sans réseau, et le fournisseur se change en un fichier.
 */
interface ServiceMeteo {

    /** La météo de l'heure la plus proche de [instant], en [position]. */
    suspend fun meteo(position: Position, instant: Instant): ResultatMeteo

    /** Le point d'une adresse postale française, ou `null`. */
    suspend fun localiser(adresse: String): LieuGeocode?
}

/**
 * La lecture des deux services, sans réseau : c'est ici que se décide ce qu'une
 * réponse veut dire, et c'est donc ici qu'on l'éprouve.
 *
 * - **MET Norway** (`api.met.no`, l'institut météorologique norvégien) pour le
 *   temps : gratuit, **usage commercial permis**, sans clé ni compte — seule
 *   l'attribution est demandée (CC BY 4.0), et elle est portée par [SOURCE]
 *   jusque dans l'export. Il couvre l'Europe à 1 km avec le modèle
 *   MetCoOp/AROME, et le monde au-delà. Open-Meteo, plus connu, réserve son
 *   accès gratuit à l'usage non commercial : un artisan qui facture n'y entre
 *   pas.
 * - **La Géoplateforme de l'IGN** (`data.geopf.fr`, qui a repris la Base Adresse
 *   Nationale) pour l'adresse d'un client : publique, gratuite, sans clé.
 */
object Meteo {

    const val SOURCE = "MET Norway (modèle), CC BY 4.0"

    /**
     * L'écart au-delà duquel la valeur du modèle ne dit plus rien de l'instant
     * de la mesure. Le service donne l'heure en cours et les suivantes : une
     * mesure de 10 h 40 se rattache à 11 h, une de 9 h ne se rattache plus à rien.
     */
    val ECART_MAXIMUM: Duration = Duration.ofMinutes(90)

    /**
     * MET Norway refuse une requête anonyme : il demande un `User-Agent` qui
     * nomme l'application et dise où la trouver. Rien sur l'utilisateur.
     */
    const val AGENT = "FrigoPro/0.2 github.com/Anth0O6/frigo-app"

    private val json = Json { ignoreUnknownKeys = true }

    fun urlMeteo(position: Position): String {
        val p = position.versService()
        return "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=${texte(p.latitude)}&lon=${texte(p.longitude)}"
    }

    fun urlGeocodage(adresse: String): String =
        "https://data.geopf.fr/geocodage/search?limit=1&q=" + URLEncoder.encode(adresse.trim(), "UTF-8")

    private fun texte(v: Double) = String.format(Locale.ROOT, "%.2f", v)

    /**
     * La réponse du service météo, rattachée à [instant].
     *
     * On prend le pas de temps **le plus proche** de l'instant de la mesure et
     * non le premier de la liste : une mesure consignée à 10 h 50 et dont la
     * météo n'arrive qu'à 11 h 05 doit garder celle de 11 h, pas prendre midi.
     */
    fun lire(code: Int, corps: String, instant: Instant): ResultatMeteo {
        if (code == 429 || code in 500..599) return ResultatMeteo.Echec(RaisonMeteo.SERVICE_INDISPONIBLE)
        if (code !in 200..299) return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)
        val serie = runCatching {
            json.parseToJsonElement(corps).jsonObject["properties"]!!.jsonObject["timeseries"]!!.jsonArray
        }.getOrNull() ?: return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)

        val pas = serie.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val quand = o.texte("time")?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
            quand to o
        }
        val (quand, o) = pas.minByOrNull { abs(Duration.between(instant, it.first).seconds) }
            ?: return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)
        if (abs(Duration.between(instant, quand).seconds) > ECART_MAXIMUM.seconds) {
            return ResultatMeteo.Echec(RaisonMeteo.TROP_TARD)
        }
        val donnees = o["data"]?.objet() ?: return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)
        val details = donnees["instant"]?.objet()?.get("details")?.objet()
            ?: return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)
        val symbole = listOf("next_1_hours", "next_6_hours", "next_12_hours").firstNotNullOfOrNull { cle ->
            donnees[cle]?.objet()?.get("summary")?.objet()?.texte("symbol_code")
        }.orEmpty()
        val releve = ReleveMeteo(
            temperatureC = details.nombre("air_temperature"),
            humiditePourcent = details.nombre("relative_humidity"),
            pressionMerHpa = details.nombre("air_pressure_at_sea_level"),
            ventMs = details.nombre("wind_speed"),
            ventDirectionDeg = details.nombre("wind_from_direction"),
            nebulositePourcent = details.nombre("cloud_area_fraction"),
            symbole = symbole,
            valableLe = quand,
        )
        // Une réponse sans température n'est pas une météo : c'est la seule
        // valeur dont on ne peut pas se passer.
        if (releve.temperatureC == null) return ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE)
        return ResultatMeteo.Reussi(releve)
    }

    /**
     * La première adresse trouvée par la Géoplateforme, si elle est assez sûre.
     *
     * Le score en dessous duquel on refuse est bas à dessein : une adresse de
     * client saisie « 12 av Jean Jaurès, Vénissieux » ressort à 0,6, et la
     * météo d'un point placé dans la bonne commune reste la bonne. Ce qu'il
     * écarte, c'est le hasard — une ville seule mal orthographiée qui ressort au
     * bout de la France.
     */
    fun lireGeocodage(corps: String): LieuGeocode? {
        val premiere = runCatching {
            json.parseToJsonElement(corps).jsonObject["features"]!!.jsonArray.firstOrNull()?.jsonObject
        }.getOrNull() ?: return null
        val coordonnees = premiere["geometry"]?.objet()?.get("coordinates")?.let { runCatching { it.jsonArray }.getOrNull() }
            ?: return null
        val longitude = coordonnees.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return null
        val latitude = coordonnees.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return null
        val proprietes = premiere["properties"]?.objet()
        val score = proprietes?.nombre("score") ?: 0.0
        if (score < SCORE_MINIMUM) return null
        val position = runCatching { Position(latitude, longitude) }.getOrNull() ?: return null
        return LieuGeocode(position, proprietes?.texte("label").orEmpty())
    }

    private const val SCORE_MINIMUM = 0.4

    /** Le pictogramme du service en français, sans le jour et la nuit qu'il distingue. */
    fun ciel(symbole: String): String {
        val s = symbole.substringBefore('_')
        return when {
            s.isBlank() -> ""
            s == "clearsky" -> "Ciel clair"
            s == "fair" -> "Beau temps"
            s == "partlycloudy" -> "Partiellement nuageux"
            s == "cloudy" -> "Couvert"
            s == "fog" -> "Brouillard"
            "thunder" in s -> "Orage"
            "sleet" in s -> "Neige fondue"
            "snow" in s -> "Neige"
            "rain" in s -> if ("light" in s) "Pluie faible" else if ("heavy" in s) "Forte pluie" else "Pluie"
            else -> s
        }
    }

    private fun JsonElement.objet(): JsonObject? = this as? JsonObject
    private fun JsonObject.nombre(cle: String): Double? = runCatching { this[cle]?.jsonPrimitive?.doubleOrNull }.getOrNull()
    private fun JsonObject.texte(cle: String): String? = runCatching { this[cle]?.jsonPrimitive?.contentOrNull }.getOrNull()
}
