package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MeteoTest {

    private fun reponse(vararg pas: Pair<String, Double>): String = """
        {"type":"Feature","properties":{"timeseries":[
        ${pas.joinToString(",") { (t, temp) ->
            """{"time":"$t","data":{"instant":{"details":{"air_pressure_at_sea_level":985.8,"air_temperature":$temp,
            "cloud_area_fraction":99.2,"relative_humidity":82.1,"wind_from_direction":172.4,"wind_speed":5.8}},
            "next_1_hours":{"summary":{"symbol_code":"lightrain"},"details":{"precipitation_amount":0.2}}}}"""
        }}
        ]}}
    """.trimIndent()

    @Test
    fun `le pas le plus proche de la mesure est retenu, pas le premier`() {
        val corps = reponse("2026-12-19T10:00:00Z" to 6.0, "2026-12-19T11:00:00Z" to 8.0, "2026-12-19T12:00:00Z" to 9.5)
        val r = Meteo.lire(200, corps, Instant.parse("2026-12-19T10:50:00Z"))
        r as ResultatMeteo.Reussi
        assertEquals(8.0, r.releve.temperatureC!!, 0.0)
        assertEquals(82.1, r.releve.humiditePourcent!!, 0.0)
        assertEquals(985.8, r.releve.pressionMerHpa!!, 0.0)
        assertEquals(5.8, r.releve.ventMs!!, 0.0)
        assertEquals("lightrain", r.releve.symbole)
        assertEquals(Instant.parse("2026-12-19T11:00:00Z"), r.releve.valableLe)
    }

    /** Le service ne donne pas le passé : prendre 16 h pour une mesure de 9 h serait inventer. */
    @Test
    fun `une mesure trop ancienne ne recoit pas la meteo d'une autre heure`() {
        val corps = reponse("2026-12-19T16:00:00Z" to 6.0, "2026-12-19T17:00:00Z" to 5.0)
        val r = Meteo.lire(200, corps, Instant.parse("2026-12-19T09:00:00Z"))
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.TROP_TARD), r)
    }

    @Test
    fun `chaque echec garde son sens`() {
        val maintenant = Instant.parse("2026-12-19T10:00:00Z")
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.SERVICE_INDISPONIBLE), Meteo.lire(429, "", maintenant))
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.SERVICE_INDISPONIBLE), Meteo.lire(503, "", maintenant))
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE), Meteo.lire(200, "<html>", maintenant))
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE), Meteo.lire(200, """{"properties":{"timeseries":[]}}""", maintenant))
    }

    @Test
    fun `une reponse sans temperature n'est pas une meteo`() {
        val corps = """{"properties":{"timeseries":[{"time":"2026-12-19T10:00:00Z","data":{"instant":{"details":{"relative_humidity":80}}}}]}}"""
        assertEquals(ResultatMeteo.Echec(RaisonMeteo.REPONSE_ILLISIBLE), Meteo.lire(200, corps, Instant.parse("2026-12-19T10:00:00Z")))
    }

    /** Ce qui sort du téléphone est arrondi au kilomètre : l'adresse exacte du client ne part pas. */
    @Test
    fun `la position envoyee est arrondie a deux decimales`() {
        val url = Meteo.urlMeteo(Position(45.757812, 4.832011))
        assertTrue(url, url.endsWith("lat=45.76&lon=4.83"))
        assertTrue(url.startsWith("https://api.met.no/"))
    }

    @Test
    fun `une adresse se geocode, et le hasard est ecarte`() {
        val trouve = """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point",
            "coordinates":[2.331303,48.869141]},"properties":{"label":"12 Rue de la Paix 75002 Paris","score":0.96}}]}"""
        val lieu = Meteo.lireGeocodage(trouve)!!
        assertEquals(48.869141, lieu.position.latitude, 0.0)
        assertEquals(2.331303, lieu.position.longitude, 0.0)
        assertEquals("12 Rue de la Paix 75002 Paris", lieu.libelle)

        assertNull(Meteo.lireGeocodage(trouve.replace("0.96", "0.2")))
        assertNull(Meteo.lireGeocodage("""{"features":[]}"""))
        assertNull(Meteo.lireGeocodage("pas du json"))
    }

    @Test
    fun `le ciel se dit en francais, sans le jour et la nuit`() {
        assertEquals("Ciel clair", Meteo.ciel("clearsky_night"))
        assertEquals("Pluie faible", Meteo.ciel("lightrain"))
        assertEquals("Neige", Meteo.ciel("heavysnowshowers_day"))
        assertEquals("", Meteo.ciel(""))
    }
}
