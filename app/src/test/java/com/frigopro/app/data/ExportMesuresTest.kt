package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ExportMesuresTest {

    private val paris = ZoneId.of("Europe/Paris")

    private val mesure = MesureEnregistree(
        id = "m-1",
        prisLe = Instant.parse("2026-07-03T13:42:10Z"),
        fluide = "R32",
        mode = "Froid",
        bpBar = 9.4,
        hpBar = 27.15,
        liquideC = null,
        notes = "Groupe en plein soleil; capot ouvert",
        meteoTemperatureC = 33.0,
        meteoSource = Meteo.SOURCE,
        serie = serieEnTexte(listOf(PointSerie(0.0, bp = 9.3))),
    )

    /** Excel en français : point-virgule, virgule décimale, et la marque d'ordre des octets. */
    @Test
    fun `le csv se lit dans un tableur francais`() {
        val csv = ExportMesures.csv(listOf(mesure), paris)
        assertTrue(csv.startsWith("\uFEFFdate_heure_locale;"))
        val ligne = csv.lines()[1].split(";")
        assertEquals("2026-07-03 15:42:10", ligne[0])
        assertEquals("9,40", ligne[6])
        assertEquals("27,15", ligne[7])
    }

    /** Une sonde liquide non branchée et un liquide à 0 °C ne disent pas la même chose. */
    @Test
    fun `une valeur absente reste vide et jamais zero`() {
        val ligne = ExportMesures.csv(listOf(mesure), paris).lines()[1].split(";")
        assertEquals("", ligne[9])
    }

    @Test
    fun `un point-virgule dans une remarque ne decale pas les colonnes`() {
        val csv = ExportMesures.csv(listOf(mesure), paris)
        assertTrue(csv.contains("\"Groupe en plein soleil; capot ouvert\""))
    }

    /** Le JSON est fait pour une IA : il dit ses unités, et ce qui manque est absent. */
    @Test
    fun `le json dit ses unites et tait ce qui n'a pas ete mesure`() {
        val json = ExportMesures.json(listOf(mesure), Instant.parse("2026-07-04T08:00:00Z"))
        assertTrue(json.contains("bar relatifs"))
        assertTrue(json.contains("\"hpBar\": 27.15"))
        assertFalse("une valeur absente n'est pas écrite", json.contains("liquideC"))
        assertTrue(json.contains("\"temperatureC\": 33.0"))
        assertTrue("la session part entière", json.contains("\"serie\""))
        assertTrue("l'attribution du service suit la donnée", json.contains("MET Norway"))
    }
}
