package com.frigopro.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant

/**
 * La mise à jour de l'application par elle-même, sans passer par un navigateur.
 *
 * L'application s'installe hors du Play Store : chaque version neuve demandait
 * d'aller sur GitHub, de retélécharger l'APK puis de l'ouvrir. Or la CI publie
 * déjà chaque build de `main` en **Release GitHub** (`build-<n>`, une seule
 * pièce jointe `app-release.apk`), signée par la clé stable du projet — si bien
 * qu'elle s'installe par-dessus la précédente sans rien perdre. Il ne manquait
 * que de savoir lire cette Release depuis le téléphone.
 *
 * **La comparaison se fait sur le numéro de build**, et non sur un nom de
 * version : la CI injecte son numéro de run à la fois dans le `versionCode` et
 * dans le tag, si bien que les deux se comparent sans rien interpréter. C'est
 * aussi la règle d'Android lui-même, qui refuse un `versionCode` inférieur.
 *
 * Tout ce qui décide de quelque chose est ici, pur Kotlin et éprouvé sur la
 * JVM ; seuls [MiseAJourEnLigne] et `InstallationApk` touchent au réseau et au
 * système, même partage que la météo.
 */
object MiseAJour {

    /** Le dépôt public d'où sortent les Releases. */
    const val DEPOT = "Anth0O6/frigo-app"

    /** La dernière Release publiée (ni brouillon, ni préversion). */
    const val URL_DERNIERE = "https://api.github.com/repos/$DEPOT/releases/latest"

    /** Le nom de la pièce jointe que la CI publie. */
    const val NOM_APK = "app-release.apk"

    /** GitHub refuse un appel sans `User-Agent`. */
    const val AGENT = "FrigoPro-MiseAJour"

    private val json = Json { ignoreUnknownKeys = true }

    /** `build-72` → 72 ; tout autre tag → `null`. */
    fun numeroDe(tag: String): Int? =
        Regex("""^build-(\d+)$""").matchEntire(tag.trim())?.groupValues?.get(1)?.toIntOrNull()

    /**
     * La réponse de GitHub, comparée au build installé.
     *
     * Une Release sans APK, ou dont le tag n'est pas un numéro de build, est
     * une réponse **illisible** et non « à jour » : dire « à jour » sur une
     * réponse qu'on n'a pas comprise ferait croire qu'il n'y a rien à faire.
     */
    fun lire(code: Int, corps: String, installe: Int): ResultatVerification {
        if (code == 403 || code == 429) return ResultatVerification.Echec(RaisonMiseAJour.TROP_DE_DEMANDES)
        if (code == 404) return ResultatVerification.Echec(RaisonMiseAJour.AUCUNE_VERSION)
        if (code in 500..599) return ResultatVerification.Echec(RaisonMiseAJour.SERVICE_INDISPONIBLE)
        if (code !in 200..299) return ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE)

        val racine = runCatching { json.parseToJsonElement(corps).jsonObject }.getOrNull()
            ?: return ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE)
        val numero = racine.texte("tag_name")?.let(::numeroDe)
            ?: return ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE)
        val apk = runCatching { racine["assets"]!!.jsonArray }.getOrNull()
            ?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { it.texte("name") == NOM_APK }
            ?: return ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE)
        val url = apk.texte("browser_download_url")
            ?.takeIf { it.startsWith("https://") }
            ?: return ResultatVerification.Echec(RaisonMiseAJour.REPONSE_ILLISIBLE)

        val version = VersionPubliee(
            numero = numero,
            urlApk = url,
            tailleOctets = apk["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            publieeLe = racine.texte("published_at")?.let { runCatching { Instant.parse(it) }.getOrNull() },
            notes = racine.texte("body").orEmpty().trim(),
        )
        return if (version.numero > installe) {
            ResultatVerification.Disponible(version)
        } else {
            ResultatVerification.AJour(version.numero)
        }
    }

    /**
     * « 55,5 Mo » : la taille se dit avant de télécharger, parce qu'elle se
     * paie sur le forfait quand on n'est pas en Wi-Fi.
     */
    fun taille(octets: Long): String {
        if (octets <= 0L) return "taille inconnue"
        val mo = octets / (1024.0 * 1024.0)
        return String.format(java.util.Locale.FRANCE, "%.1f Mo", mo)
    }

    /**
     * Le téléchargement est-il complet ? Une APK tronquée par une coupure de
     * réseau ferait répondre au système « paquet corrompu », ce qui accuse la
     * version alors que c'est la connexion.
     */
    fun complet(recus: Long, attendus: Long): Boolean = attendus <= 0L || recus == attendus

    private fun JsonObject.texte(cle: String): String? =
        runCatching { this[cle]?.jsonPrimitive?.content }.getOrNull()?.takeIf { it != "null" }
}

/** Une Release qu'on pourrait installer. */
data class VersionPubliee(
    val numero: Int,
    val urlApk: String,
    val tailleOctets: Long,
    val publieeLe: Instant?,
    val notes: String,
)

sealed interface ResultatVerification {
    data class Disponible(val version: VersionPubliee) : ResultatVerification
    data class AJour(val numeroPublie: Int) : ResultatVerification
    data class Echec(val raison: RaisonMiseAJour) : ResultatVerification
}

/** Un message par situation, parce que la suite n'est pas la même. */
enum class RaisonMiseAJour(val message: String) {
    PAS_DE_RESEAU("Pas de connexion : la recherche se refera au prochain lancement, ou d'ici."),
    TROP_DE_DEMANDES("GitHub limite les recherches répétées : réessayez dans une heure."),
    AUCUNE_VERSION("Aucune version publiée pour l'instant."),
    SERVICE_INDISPONIBLE("GitHub ne répond pas pour l'instant : réessayez plus tard."),
    REPONSE_ILLISIBLE("La réponse de GitHub n'a pas pu être lue."),
    TELECHARGEMENT_INCOMPLET("Le téléchargement a été coupé avant la fin : relancez-le."),
}
