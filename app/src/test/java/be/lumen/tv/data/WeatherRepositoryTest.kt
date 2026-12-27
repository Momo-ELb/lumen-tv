package be.lumen.tv.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Open-Meteo hors-ligne : géocodage, météo courante et libellés des codes WMO. */
class WeatherRepositoryTest {

    private val calls = mutableListOf<String>()

    private fun repo(geocoding: String, forecast: String = """{"current":{"temperature_2m":-2.6,"weather_code":71}}""") =
        WeatherRepository { url ->
            calls += url
            if ("geocoding" in url) geocoding else forecast
        }

    @Test
    fun la_ville_est_geocodee_puis_la_temperature_arrondie() = runBlocking {
        val r = repo("""{"results":[{"name":"Liège","latitude":50.63,"longitude":5.57}]}""")
        val place = r.geocode(" Liège ")!!
        assertEquals("Liège", place.label)
        assertTrue("ville encodée dans l'URL", calls.single().contains("name=Li%C3%A8ge"))
        val weather = r.current(place)
        assertEquals(-3, weather.temperatureC)
        assertEquals("Neige", weather.description)
        assertEquals("Liège", weather.place)
    }

    @Test
    fun une_ville_inconnue_ne_donne_pas_de_lieu() = runBlocking {
        assertNull(repo("""{"results":[]}""").geocode("Nulle-part"))
        assertNull(repo("""{}""").geocode("Nulle-part"))
    }

    @Test
    fun chaque_code_wmo_a_un_libelle() {
        val r = repo("{}")
        val expected = mapOf(
            0 to "Ciel dégagé", 2 to "Peu nuageux", 3 to "Couvert", 45 to "Brouillard", 53 to "Bruine",
            63 to "Pluie", 75 to "Neige", 81 to "Averses", 86 to "Averses de neige", 95 to "Orage", 42 to "",
        )
        expected.forEach { (code, label) -> assertEquals("code $code", label, r.describe(code)) }
    }
}
