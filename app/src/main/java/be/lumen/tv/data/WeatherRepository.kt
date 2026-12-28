package be.lumen.tv.data

import java.util.Locale
import be.lumen.tv.R
import androidx.annotation.StringRes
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
        // Nom de la ville dans la langue de la TV (Bruxelles, Brussel, Brussels).
        val language = Locale.getDefault().language.ifBlank { "en" }
        val o = get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=$language&format=json")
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
            labelRes = describe(current.optInt("weather_code", -1)),
            place = place.label,
            fetchedAt = System.currentTimeMillis(),
            code = current.optInt("weather_code", -1),
        )
    }

    /** Codes WMO utilisés par Open-Meteo → libellé court (strings.xml), 0 si inconnu. */
    @StringRes
    fun describe(code: Int): Int = when (code) {
        0 -> R.string.weather_clear
        1, 2 -> R.string.weather_partly_cloudy
        3 -> R.string.weather_overcast
        45, 48 -> R.string.weather_fog
        51, 53, 55, 56, 57 -> R.string.weather_drizzle
        61, 63, 65, 66, 67 -> R.string.weather_rain
        71, 73, 75, 77 -> R.string.weather_snow
        80, 81, 82 -> R.string.weather_showers
        85, 86 -> R.string.weather_snow_showers
        95, 96, 99 -> R.string.weather_thunderstorm
        else -> 0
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
