package com.frigopro.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Les mesures enregistrées, mises en fichier pour qui veut les analyser : une IA,
 * un tableur, un formateur.
 *
 * Deux formats, parce que ce sont deux lecteurs :
 *
 * - le **CSV** pour un tableur français — point-virgule, virgule décimale, et
 *   la marque d'ordre des octets en tête, sans laquelle Excel lit « Â°C » ;
 * - le **JSON** pour une IA ou un script : les unités y sont **dites** dans un
 *   en-tête plutôt que supposées, la série de la session y est entière, et un
 *   champ manquant est absent plutôt que zéro. C'est ce qui permet à un modèle de
 *   raisonner sur « HP 21,8 bar relatifs en R32 par 31 °C dehors » au lieu de
 *   deviner ce que veut dire `21.8`.
 *
 * Rien n'y est calculé qui ne soit déjà à l'écran : un export qui dirait autre
 * chose que l'application ferait deux vérités. Et rien n'y est caché non plus —
 * le lieu en fait partie, puisque c'était l'objet de la demande ; c'est au
 * technicien de juger à qui il envoie le fichier.
 */
object ExportMesures {

    private val FORMAT_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private val COLONNES = listOf(
        "date_heure_locale", "date_heure_utc", "fluide", "mode", "usage", "detendeur",
        "bp_bar_rel", "hp_bar_rel", "t_aspiration_c", "t_liquide_c", "t_reprise_c", "t_soufflage_c", "t_air_exterieur_sonde_c",
        "t_evaporation_c", "t_condensation_c", "surchauffe_k", "sous_refroidissement_k", "postes_saisis_a_la_main",
        "intervention", "client", "machine", "notes",
        "latitude", "longitude", "lieu", "origine_lieu",
        "meteo_t_exterieure_c", "meteo_humidite_pct", "meteo_pression_mer_hpa", "meteo_vent_ms", "meteo_vent_direction_deg",
        "meteo_nebulosite_pct", "meteo_ciel", "meteo_valable_utc", "meteo_source", "points_de_session",
    )

    fun nomFichier(extension: String, zone: ZoneId = ZoneId.systemDefault()): String =
        "mesures-frigopro-" + java.time.LocalDate.now(zone) + "." + extension

    fun csv(mesures: List<MesureEnregistree>, zone: ZoneId = ZoneId.systemDefault()): String {
        val lignes = mesures.sortedBy { it.prisLe }.map { m ->
            listOf(
                m.prisLe.atZone(zone).format(FORMAT_DATE),
                m.prisLe.toString(),
                m.fluide, m.mode, m.application, m.detendeur,
                n(m.bpBar), n(m.hpBar), n(m.aspirationC), n(m.liquideC), n(m.repriseC), n(m.soufflageC), n(m.exterieurC),
                n(m.evaporationC), n(m.condensationC), n(m.surchauffeK), n(m.sousRefroidissementK), m.saisiesManuelles,
                m.interventionLibelle, m.clientNom, m.equipementNom, m.notes,
                n(m.latitude, 5), n(m.longitude, 5), m.lieu, m.origineLieu.libelle,
                n(m.meteoTemperatureC), n(m.meteoHumiditePourcent, 0), n(m.meteoPressionMerHpa, 1), n(m.meteoVentMs, 1),
                n(m.meteoVentDirectionDeg, 0), n(m.meteoNebulositePourcent, 0), Meteo.ciel(m.meteoSymbole),
                m.meteoValableLe?.toString().orEmpty(), m.meteoSource, m.points.size.toString(),
            ).joinToString(";") { champ(it) }
        }
        return "\uFEFF" + (listOf(COLONNES.joinToString(";")) + lignes).joinToString("\r\n") + "\r\n"
    }

    /** Un nombre à la française, vide s'il manque — jamais « 0 ». */
    private fun n(v: Double?, decimales: Int = 2): String =
        v?.let { String.format(Locale.FRANCE, "%.${decimales}f", it) }.orEmpty()

    private fun champ(texte: String): String {
        val propre = texte.replace("\r", " ").replace("\n", " ")
        return if (propre.any { it == ';' || it == '"' }) "\"" + propre.replace("\"", "\"\"") + "\"" else propre
    }

    fun json(mesures: List<MesureEnregistree>, exporteLe: java.time.Instant = java.time.Instant.now()): String =
        JSON.encodeToString(
            Document(
                exporteLe = exporteLe.toString(),
                mesures = mesures.sortedBy { it.prisLe }.map { it.versExport() },
            ),
        )

    private val JSON = Json { prettyPrint = true; explicitNulls = false; encodeDefaults = true }

    @Serializable
    data class Document(
        val application: String = "FrigoPro",
        val exporteLe: String,
        val unites: Map<String, String> = mapOf(
            "pressions" to "bar relatifs (lus au manomètre, pas absolus)",
            "temperatures" to "°C",
            "ecarts" to "K (surchauffe, sous-refroidissement)",
            "meteo.pressionMerHpa" to "hPa, ramenée au niveau de la mer",
            "meteo.ventMs" to "m/s",
            "serie.s" to "secondes depuis le début de la session",
            "serie.tRep, tSouf, tExt" to "°C : reprise, soufflage, air extérieur",
        ),
        val avertissements: List<String> = listOf(
            "Les saturations, la surchauffe et le sous-refroidissement sont calculés par FrigoPro sur ses courbes (CoolProp) : rosée à l'aspiration, bulle au liquide.",
            "Une valeur absente n'a pas été mesurée ; elle ne vaut pas zéro.",
            "La météo est la sortie d'un modèle de prévision (MET Norway) pour l'heure de la mesure, à la maille du kilomètre, et non le relevé d'une station.",
            "airExterieurSondeC est la sonde du technicien à l'entrée de l'unité extérieure ; elle fait foi sur la météo pour le condenseur.",
        ),
        val mesures: List<MesureExport>,
    )

    @Serializable
    data class MesureExport(
        val id: String,
        val prisLe: String,
        val fluide: String,
        val mode: String,
        val usage: String? = null,
        val detendeur: String? = null,
        val bpBar: Double? = null,
        val hpBar: Double? = null,
        val aspirationC: Double? = null,
        val liquideC: Double? = null,
        val repriseC: Double? = null,
        val soufflageC: Double? = null,
        val airExterieurSondeC: Double? = null,
        val evaporationC: Double? = null,
        val condensationC: Double? = null,
        val surchauffeK: Double? = null,
        val sousRefroidissementK: Double? = null,
        val postesSaisisALaMain: List<String> = emptyList(),
        val intervention: String? = null,
        val client: String? = null,
        val machine: String? = null,
        val notes: String? = null,
        val lieu: LieuExport? = null,
        val meteo: MeteoExport? = null,
        val serie: List<PointSerie> = emptyList(),
    )

    @Serializable
    data class LieuExport(val latitude: Double? = null, val longitude: Double? = null, val libelle: String? = null, val origine: String)

    @Serializable
    data class MeteoExport(
        val temperatureC: Double? = null,
        val humiditePourcent: Double? = null,
        val pressionMerHpa: Double? = null,
        val ventMs: Double? = null,
        val ventDirectionDeg: Double? = null,
        val nebulositePourcent: Double? = null,
        val ciel: String? = null,
        val valableLe: String? = null,
        val source: String,
    )

    private fun String.ouNul() = ifBlank { null }

    private fun MesureEnregistree.versExport() = MesureExport(
        id = id,
        prisLe = prisLe.toString(),
        fluide = fluide,
        mode = mode,
        usage = application.ouNul(),
        detendeur = detendeur.ouNul(),
        bpBar = bpBar, hpBar = hpBar, aspirationC = aspirationC, liquideC = liquideC,
        repriseC = repriseC, soufflageC = soufflageC, airExterieurSondeC = exterieurC,
        evaporationC = evaporationC, condensationC = condensationC,
        surchauffeK = surchauffeK, sousRefroidissementK = sousRefroidissementK,
        postesSaisisALaMain = saisiesManuelles.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        intervention = interventionLibelle.ouNul(),
        client = clientNom.ouNul(),
        machine = equipementNom.ouNul(),
        notes = notes.ouNul(),
        lieu = if (latitude == null && lieu.isBlank()) null else LieuExport(latitude, longitude, lieu.ouNul(), origineLieu.libelle),
        meteo = if (!aMeteo) null else MeteoExport(
            temperatureC = meteoTemperatureC,
            humiditePourcent = meteoHumiditePourcent,
            pressionMerHpa = meteoPressionMerHpa,
            ventMs = meteoVentMs,
            ventDirectionDeg = meteoVentDirectionDeg,
            nebulositePourcent = meteoNebulositePourcent,
            ciel = Meteo.ciel(meteoSymbole).ouNul(),
            valableLe = meteoValableLe?.toString(),
            source = meteoSource.ifBlank { Meteo.SOURCE },
        ),
        serie = points,
    )
}
