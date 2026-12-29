package com.frigopro.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

/**
 * Une mesure gardée : ce que disaient les manomètres et les sondes à un instant,
 * où c'était, et le temps qu'il faisait dehors.
 *
 * Elle répond à un besoin que le relevé d'intervention ([Releve]) ne couvre pas :
 * **comparer**. Le relevé est une ligne du compte-rendu, quatre chiffres signés
 * par le client ; une mesure enregistrée est une donnée d'analyse — les sept
 * postes, les saturations, le fluide, le mode, et la météo extérieure qui
 * explique la moitié d'une haute pression. C'est ce qui permet, six mois plus
 * tard, de dire si une HP de 22 bar était anormale *par 34 °C* ou *par 12 °C*, et
 * c'est ce qu'on donne à une IA ou à un tableur pour qu'ils aient de quoi juger.
 *
 * Tout ce qui vient d'ailleurs est **recopié**, comme au journal des visites :
 * le libellé de l'intervention, le client, la machine. La mesure reste lisible
 * quand l'intervention est supprimée, et c'est le couple lien / copie du projet.
 *
 * **Une valeur absente est `null`, jamais zéro** : une sonde liquide non
 * branchée et un liquide à 0 °C ne disent pas la même chose, et une analyse qui
 * les confondrait conclurait à un sous-refroidissement énorme.
 */
@Entity(
    tableName = "mesures_enregistrees",
    indices = [Index("prisLe"), Index("interventionId"), Index("equipementId")],
)
data class MesureEnregistree(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val prisLe: Instant,
    val fluide: String,
    /** « Froid » ou « Chaud · PAC » : qui évapore, et donc où se lit la surchauffe. */
    val mode: String,
    /** L'usage et le détendeur choisis au diagnostic, en clair ; vides depuis la mesure en direct. */
    val application: String = "",
    val detendeur: String = "",
    // Les sept postes, en bar relatifs et en °C, comme à l'écran.
    val bpBar: Double? = null,
    val hpBar: Double? = null,
    val aspirationC: Double? = null,
    val liquideC: Double? = null,
    val repriseC: Double? = null,
    val soufflageC: Double? = null,
    val exterieurC: Double? = null,
    // Ce que FrigoPro en a calculé sur ses courbes, jamais celles de l'instrument.
    val evaporationC: Double? = null,
    val condensationC: Double? = null,
    val surchauffeK: Double? = null,
    val sousRefroidissementK: Double? = null,
    /** Les postes tapés à la main plutôt que lus sur une sonde, par leur code (« BP,EXTERIEUR »). */
    val saisiesManuelles: String = "",
    val interventionId: String? = null,
    val interventionLibelle: String = "",
    val equipementId: String? = null,
    val equipementNom: String = "",
    val clientNom: String = "",
    val notes: String = "",
    // Le lieu.
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lieu: String = "",
    val origineLieu: OrigineLieu = OrigineLieu.AUCUN,
    // La météo extérieure, du modèle et non d'une station (voir [ReleveMeteo]).
    val meteoTemperatureC: Double? = null,
    val meteoHumiditePourcent: Double? = null,
    val meteoPressionMerHpa: Double? = null,
    val meteoVentMs: Double? = null,
    val meteoVentDirectionDeg: Double? = null,
    val meteoNebulositePourcent: Double? = null,
    val meteoSymbole: String = "",
    val meteoValableLe: Instant? = null,
    val meteoSource: String = "",
    /**
     * La session du diagnostic qui a précédé, en JSON ([PointSerie]) : une
     * courbe dit si la mesure a été prise régime établi, et c'est la première
     * question qu'un formateur — ou une IA — pose. Vide pour une mesure ponctuelle ;
     * la mesure entière pour un [EnregistrementContinu].
     */
    val serie: String = "",
    val modifieLe: Instant = Instant.EPOCH,
) {
    /**
     * Écrite toute seule par l'[EnregistrementContinu]. Déduit et non stocké : une
     * courbe ne vient sinon que du diagnostic, qui dit toujours son usage.
     */
    val enContinu: Boolean get() = serie.isNotBlank() && application.isBlank()

    val aMeteo: Boolean get() = meteoTemperatureC != null
    val position: Position? get() {
        val la = latitude ?: return null
        val lo = longitude ?: return null
        return runCatching { Position(la, lo) }.getOrNull()
    }

    fun avecMeteo(m: ReleveMeteo): MesureEnregistree = copy(
        meteoTemperatureC = m.temperatureC,
        meteoHumiditePourcent = m.humiditePourcent,
        meteoPressionMerHpa = m.pressionMerHpa,
        meteoVentMs = m.ventMs,
        meteoVentDirectionDeg = m.ventDirectionDeg,
        meteoNebulositePourcent = m.nebulositePourcent,
        meteoSymbole = m.symbole,
        meteoValableLe = m.valableLe,
        meteoSource = m.source,
    )

    val points: List<PointSerie> get() =
        if (serie.isBlank()) emptyList() else runCatching { JSON_SERIE.decodeFromString<List<PointSerie>>(serie) }.getOrDefault(emptyList())
}

/** Un point de la session, à cinq secondes d'intervalle au moins. */
@Serializable
data class PointSerie(
    val s: Double,
    val bp: Double? = null,
    val hp: Double? = null,
    val sh: Double? = null,
    val sc: Double? = null,
    val tEvap: Double? = null,
    val tCond: Double? = null,
    val tAsp: Double? = null,
    val tLiq: Double? = null,
    val tRep: Double? = null,
    val tSouf: Double? = null,
    val tExt: Double? = null,
)

internal val JSON_SERIE = Json { ignoreUnknownKeys = true; explicitNulls = false }

fun serieEnTexte(points: List<PointSerie>): String =
    if (points.isEmpty()) "" else JSON_SERIE.encodeToString(points)

@Dao
interface MesureEnregistreeDao {

    @Query("SELECT * FROM mesures_enregistrees ORDER BY prisLe DESC")
    fun observerToutes(): Flow<List<MesureEnregistree>>

    @Query("SELECT * FROM mesures_enregistrees ORDER BY prisLe")
    suspend fun toutes(): List<MesureEnregistree>

    @Query("SELECT * FROM mesures_enregistrees WHERE id = :id")
    suspend fun lire(id: String): MesureEnregistree?

    @Upsert
    suspend fun enregistrer(mesure: MesureEnregistree)

    @Upsert
    suspend fun enregistrerToutes(mesures: List<MesureEnregistree>)

    @Query("DELETE FROM mesures_enregistrees WHERE id = :id")
    suspend fun effacer(id: String)
}

/** Ce qu'a donné l'enregistrement : la mesure telle qu'en base, et pourquoi la météo manque. */
data class ResultatMesure(val mesure: MesureEnregistree, val raisonSansMeteo: RaisonMeteo?)

/**
 * Les mesures enregistrées, et le seul endroit où une mesure rencontre le réseau.
 *
 * **La ligne d'abord, la météo ensuite**, et c'est la règle qui compte : une
 * mesure prise au fond d'une chambre froide, sans signal, est écrite aussitôt et
 * reçoit sa météo plus tard — elle ne se perd jamais parce que le réseau manque.
 * Même ordre que la base et les fichiers de photos, pour la même raison : ce qui
 * est écrit se voit, ce qui attendait le réseau ne se voyait nulle part.
 *
 * **Rattraper la météo ne se fait que dans l'heure** : le service donne l'heure
 * en cours et les suivantes, pas le passé, et prendre la météo de 16 h pour une
 * mesure de 9 h serait inventer une donnée — exactement ce que le projet refuse
 * partout. Au-delà, la mesure reste sans météo, et le dit.
 */
class MesuresRepository(
    private val dao: MesureEnregistreeDao,
    private val service: ServiceMeteo,
    private val maintenant: () -> Instant = { Instant.now() },
) {

    val toutes: Flow<List<MesureEnregistree>> = dao.observerToutes()

    /**
     * Écrit la mesure, puis cherche où elle a été prise et le temps qu'il y fait.
     *
     * La position du téléphone l'emporte ; à défaut, l'adresse du client de
     * l'intervention ([adresseRepli]) est géocodée — c'est le bon site, même si
     * le technicien a refusé la localisation. Sans [meteo], rien ne sort du
     * téléphone.
     */
    suspend fun enregistrer(
        mesure: MesureEnregistree,
        meteo: Boolean,
        position: Position?,
        adresseRepli: String,
    ): ResultatMesure {
        var m = mesure.copy(modifieLe = maintenant())
        dao.enregistrer(m)
        if (!meteo) return ResultatMesure(m, null)

        if (position != null) {
            m = m.copy(latitude = position.latitude, longitude = position.longitude, origineLieu = OrigineLieu.TELEPHONE)
        } else if (adresseRepli.isNotBlank()) {
            val lieu = service.localiser(adresseRepli)
            if (lieu == null) {
                m = m.copy(lieu = adresseRepli.trim())
                dao.enregistrer(m)
                return ResultatMesure(m, RaisonMeteo.LIEU_INTROUVABLE)
            }
            m = m.copy(
                latitude = lieu.position.latitude,
                longitude = lieu.position.longitude,
                lieu = lieu.libelle.ifBlank { adresseRepli.trim() },
                origineLieu = OrigineLieu.ADRESSE,
            )
        }
        val point = m.position
        if (point == null) {
            return ResultatMesure(m, RaisonMeteo.SANS_LIEU)
        }
        val (complete, raison) = completer(m, point)
        dao.enregistrer(complete)
        return ResultatMesure(complete, raison)
    }

    /** Rattrape la météo d'une mesure qui n'a pas pu la recevoir, dans l'heure qui suit. */
    suspend fun reessayerMeteo(id: String): ResultatMesure? {
        val m = dao.lire(id) ?: return null
        if (m.aMeteo) return ResultatMesure(m, null)
        var lieu = m
        if (lieu.position == null && lieu.lieu.isNotBlank()) {
            service.localiser(lieu.lieu)?.let { trouve ->
                lieu = lieu.copy(
                    latitude = trouve.position.latitude,
                    longitude = trouve.position.longitude,
                    lieu = trouve.libelle.ifBlank { lieu.lieu },
                    origineLieu = OrigineLieu.ADRESSE,
                )
            }
        }
        val point = lieu.position ?: return ResultatMesure(m, RaisonMeteo.SANS_LIEU)
        val (complete, raison) = completer(lieu, point)
        if (complete != m) dao.enregistrer(complete.copy(modifieLe = maintenant()))
        return ResultatMesure(complete, raison)
    }

    private suspend fun completer(m: MesureEnregistree, point: Position): Pair<MesureEnregistree, RaisonMeteo?> =
        when (val r = service.meteo(point, m.prisLe)) {
            is ResultatMeteo.Reussi -> m.avecMeteo(r.releve) to null
            is ResultatMeteo.Echec -> m to r.raison
        }

    suspend fun supprimer(id: String) = dao.effacer(id)
}
