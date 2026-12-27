package be.lumen.tv.data

import java.util.Locale
import be.lumen.tv.R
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
        assertEquals(R.string.weather_snow, weather.labelRes)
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
            0 to R.string.weather_clear, 2 to R.string.weather_partly_cloudy, 3 to R.string.weather_overcast,
            45 to R.string.weather_fog, 53 to R.string.weather_drizzle, 63 to R.string.weather_rain,
            75 to R.string.weather_snow, 81 to R.string.weather_showers, 86 to R.string.weather_snow_showers,
            95 to R.string.weather_thunderstorm, 42 to 0,
        )
        expected.forEach { (code, label) -> assertEquals("code $code", label, r.describe(code)) }
    }

    @Test
    fun la_ville_est_cherchee_dans_la_langue_de_la_tv() = runBlocking {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("nl-BE"))
            repo("""{"results":[{"name":"Brussel","latitude":50.85,"longitude":4.35}]}""").geocode("Brussel")
            assertTrue(calls.single().contains("language=nl"))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
