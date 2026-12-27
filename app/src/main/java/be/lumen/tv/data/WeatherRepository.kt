package be.lumen.tv.data

import javax.inject.Inject
import javax.inject.Singleton
import be.lumen.tv.model.Weather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Météo via Open-Meteo (gratuit, sans clé) : géocodage de la ville puis température courante.
 * [download] lit une URL et renvoie le corps de la réponse ; les tests en donnent une version hors-ligne.
 */
@Singleton
class WeatherRepository internal constructor(private val download: (String) -> String) {

    @Inject constructor() : this(::httpGet)

    data class Place(val latitude: Double, val longitude: Double, val label: String)

    suspend fun geocode(city: String): Place? = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(city.trim(), "UTF-8")
        val o = get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=fr&format=json")
        val results = o.optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null
        val r = results.getJSONObject(0)
        Place(
            latitude = r.getDouble("latitude"),
            longitude = r.getDouble("longitude"),
            label = r.optString("name", city),
        )
    }

    suspend fun current(place: Place): Weather = withContext(Dispatchers.IO) {
        val o = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
                "&current=temperature_2m,weather_code&timezone=auto",
        )
        val current = o.getJSONObject("current")
        Weather(
            temperatureC = current.getDouble("temperature_2m").roundToInt(),
            description = describe(current.optInt("weather_code", -1)),
            place = place.label,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    /** Codes WMO utilisés par Open-Meteo → libellé court en français. */
    fun describe(code: Int): String = when (code) {
        0 -> "Ciel dégagé"
        1, 2 -> "Peu nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55, 56, 57 -> "Bruine"
        61, 63, 65, 66, 67 -> "Pluie"
        71, 73, 75, 77 -> "Neige"
        80, 81, 82 -> "Averses"
        85, 86 -> "Averses de neige"
        95, 96, 99 -> "Orage"
        else -> ""
    }

    private fun get(url: String): JSONObject = JSONObject(download(url))
}

private fun httpGet(url: String): String {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 10_000
    }
    try {
        if (conn.responseCode !in 200..299) throw IOException("Open-Meteo ${conn.responseCode}")
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
