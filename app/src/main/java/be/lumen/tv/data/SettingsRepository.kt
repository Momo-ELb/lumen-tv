package be.lumen.tv.data

import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lumen_tv_settings")

/** Persistance des réglages (DataStore Preferences). */
@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object K {
        val ASSIGNMENTS = stringPreferencesKey("assignments")
        val FAVORITES = stringPreferencesKey("favorites")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val DIM = intPreferencesKey("dim")
        val BLUR = booleanPreferencesKey("blur")
        val ROTATION = stringPreferencesKey("rotation")
        val OLED = booleanPreferencesKey("oled")
        val KIDS = booleanPreferencesKey("kids")
        val KIDS_PIN = stringPreferencesKey("kids_pin")
        val NON_LEANBACK = booleanPreferencesKey("non_leanback")
        val APP_BANNERS = booleanPreferencesKey("app_banners")
        val ROTATION_DAY = stringPreferencesKey("rotation_day")
        val ROTATION_INDEX = intPreferencesKey("rotation_index")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val WEATHER_LABEL = stringPreferencesKey("weather_label")
        val KEY_MAPPINGS = stringPreferencesKey("key_mappings")
        val REMAP_ENABLED = booleanPreferencesKey("remap_enabled")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { fromPrefs(it) }

    suspend fun update(block: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val updated = block(fromPrefs(prefs))
            write(prefs, updated)
        }
    }

    private fun fromPrefs(p: Preferences): AppSettings {
        val defaults = AppSettings()
        val assignments = LinkedHashMap<String, InputAssignment>()
        p[K.ASSIGNMENTS]?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                for (key in o.keys()) {
                    assignments[key] = InputAssignment.fromJson(o.getJSONObject(key))
                }
            }
        }
        val keyMappings = ArrayList<KeyMapping>()
        p[K.KEY_MAPPINGS]?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) keyMappings += KeyMapping.fromJson(arr.getJSONObject(i))
            }
        }
        return AppSettings(
            assignments = assignments,
            favorites = p[K.FAVORITES]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
            wallpaper = p[K.WALLPAPER]?.let { WallpaperChoice.parse(it) } ?: defaults.wallpaper,
            dimPercent = p[K.DIM] ?: defaults.dimPercent,
            blur = p[K.BLUR] ?: defaults.blur,
            rotation = p[K.ROTATION]?.let { r -> runCatching { WallpaperRotation.valueOf(r) }.getOrNull() } ?: defaults.rotation,
            oledProtection = p[K.OLED] ?: defaults.oledProtection,
            kidsMode = p[K.KIDS] ?: defaults.kidsMode,
            kidsPin = p[K.KIDS_PIN] ?: "",
            showNonLeanback = p[K.NON_LEANBACK] ?: defaults.showNonLeanback,
            appBanners = p[K.APP_BANNERS] ?: defaults.appBanners,
            rotationLastDay = p[K.ROTATION_DAY] ?: "",
            rotationIndex = p[K.ROTATION_INDEX] ?: 0,
            weatherCity = p[K.WEATHER_CITY] ?: defaults.weatherCity,
            weatherLat = p[K.WEATHER_LAT],
            weatherLon = p[K.WEATHER_LON],
            weatherLabel = p[K.WEATHER_LABEL] ?: "",
            keyMappings = keyMappings,
            remapEnabled = p[K.REMAP_ENABLED] ?: defaults.remapEnabled,
        )
    }

    private fun write(p: MutablePreferences, s: AppSettings) {
        val o = JSONObject()
        s.assignments.forEach { (id, a) -> o.put(id, a.toJson()) }
        p[K.ASSIGNMENTS] = o.toString()
        p[K.FAVORITES] = s.favorites.joinToString("\n")
        p[K.WALLPAPER] = s.wallpaper.serialize()
        p[K.DIM] = s.dimPercent
        p[K.BLUR] = s.blur
        p[K.ROTATION] = s.rotation.name
        p[K.OLED] = s.oledProtection
        p[K.KIDS] = s.kidsMode
        p[K.KIDS_PIN] = s.kidsPin
        p[K.NON_LEANBACK] = s.showNonLeanback
        p[K.APP_BANNERS] = s.appBanners
        p[K.ROTATION_DAY] = s.rotationLastDay
        p[K.ROTATION_INDEX] = s.rotationIndex
        p[K.WEATHER_CITY] = s.weatherCity
        val lat = s.weatherLat
        val lon = s.weatherLon
        if (lat != null && lon != null) {
            p[K.WEATHER_LAT] = lat
            p[K.WEATHER_LON] = lon
        } else {
            p.remove(K.WEATHER_LAT)
            p.remove(K.WEATHER_LON)
        }
        p[K.WEATHER_LABEL] = s.weatherLabel
        p[K.KEY_MAPPINGS] = JSONArray().apply { s.keyMappings.forEach { put(it.toJson()) } }.toString()
        p[K.REMAP_ENABLED] = s.remapEnabled
    }
}
