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
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.PhotoServers
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.Appearance
import be.lumen.tv.model.SavedLook
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.UserCategory
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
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
        val CRASH_REPORTS = booleanPreferencesKey("crash_reports")
        val HOME_LAYOUT = stringPreferencesKey("home_layout")
        val APP_CUSTOM = stringPreferencesKey("app_custom")
        val HIDDEN_APPS = stringPreferencesKey("hidden_apps")
        val LOCKED_APPS = stringPreferencesKey("locked_apps")
        val LOCKED_INPUTS = stringPreferencesKey("locked_inputs")
        val USER_CATEGORIES = stringPreferencesKey("user_categories")
        val LAST_APP = stringPreferencesKey("last_app")
        val LAST_INPUT = stringPreferencesKey("last_input")
        val HOME_NOTE = stringPreferencesKey("home_note")
        val APPEARANCE = stringPreferencesKey("appearance")
        val SAVED_LOOKS = stringPreferencesKey("saved_looks")
        val PEXELS_KEY = stringPreferencesKey("pexels_key")
        val ALBUM = stringPreferencesKey("album")
        val PHOTO_SERVERS = stringPreferencesKey("photo_servers")
        val ART = stringPreferencesKey("art_frame")
        val SCREENSAVER = stringPreferencesKey("screensaver")
        val WIDGETS = stringPreferencesKey("widgets")
        val HOUSE = stringPreferencesKey("house")
        val AMBIENT = stringPreferencesKey("ambient")
        val BRAVIA_PSK = stringPreferencesKey("bravia_psk")
        val KIDS_TIMER = stringPreferencesKey("kids_timer")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { fromPrefs(it) }

    /**
     * Une seule voie d'écriture : les modifications partent dans l'ordre où elles sont demandées
     * (« code parental » puis « mode enfants » restent dans cet ordre).
     */
    private val writes = Dispatchers.IO.limitedParallelism(1)

    /**
     * Modifie les réglages. DataStore exécute la transformation sur le dispatcher de l'appelant : on passe donc sur
     * [writes], pour que le JSON ne soit jamais lu ou écrit sur le thread principal (et ne dépende pas de lui).
     */
    suspend fun update(block: (AppSettings) -> AppSettings) {
        withContext(writes) {
            context.dataStore.edit { prefs ->
                val updated = block(fromPrefs(prefs))
                write(prefs, updated)
            }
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
        val favorites = p[K.FAVORITES]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        // v0.3 → v0.4 : sans mise en page enregistrée, les anciens favoris deviennent le Dock.
        val layout = p[K.HOME_LAYOUT]?.let { raw -> runCatching { HomeLayout.fromJson(JSONObject(raw)) }.getOrNull() }
            ?: HomeLayout.default(favorites)
        val custom = LinkedHashMap<String, AppCustom>()
        p[K.APP_CUSTOM]?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                for (key in o.keys()) custom[key] = AppCustom.fromJson(o.getJSONObject(key))
            }
        }
        val categories = p[K.USER_CATEGORIES]?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { UserCategory.fromJson(arr.getJSONObject(it)) }
            }.getOrNull()
        } ?: emptyList()
        return AppSettings(
            assignments = assignments,
            favorites = favorites,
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
            crashReports = p[K.CRASH_REPORTS] ?: defaults.crashReports,
            homeLayout = layout,
            appCustom = custom,
            hiddenApps = p[K.HIDDEN_APPS].toLineSet(),
            lockedApps = p[K.LOCKED_APPS].toLineSet(),
            lockedInputs = p[K.LOCKED_INPUTS].toLineSet(),
            userCategories = categories,
            lastApp = p[K.LAST_APP] ?: "",
            lastInput = p[K.LAST_INPUT] ?: "",
            homeNote = p[K.HOME_NOTE]?.let { runCatching { HomeNote.fromJson(JSONObject(it)) }.getOrNull() },
            appearance = p[K.APPEARANCE]?.let { runCatching { Appearance.fromJson(JSONObject(it)) }.getOrNull() } ?: Appearance(),
            savedLooks = SavedLook.listFromJson(p[K.SAVED_LOOKS]),
            pexelsKey = p[K.PEXELS_KEY] ?: "",
            album = AlbumSettings.fromJson(p[K.ALBUM].json()),
            servers = PhotoServers.fromJson(p[K.PHOTO_SERVERS].json()),
            art = ArtFrame.fromJson(p[K.ART].json()),
            screensaver = ScreensaverSettings.fromJson(p[K.SCREENSAVER].json()),
            widgets = WidgetSettings.fromJson(p[K.WIDGETS].json()),
            house = HouseSettings.fromJson(p[K.HOUSE].json()),
            ambient = AmbientSettings.fromJson(p[K.AMBIENT].json()),
            braviaPsk = p[K.BRAVIA_PSK] ?: "",
            kidsTimer = KidsTimer.fromJson(p[K.KIDS_TIMER].json()),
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
        p[K.CRASH_REPORTS] = s.crashReports
        p[K.HOME_LAYOUT] = s.homeLayout.toJson().toString()
        p[K.APP_CUSTOM] = JSONObject().apply {
            s.appCustom.filterValues { !it.isEmpty }.forEach { (pkg, c) -> put(pkg, c.toJson()) }
        }.toString()
        p[K.HIDDEN_APPS] = s.hiddenApps.joinToString("\n")
        p[K.LOCKED_APPS] = s.lockedApps.joinToString("\n")
        p[K.LOCKED_INPUTS] = s.lockedInputs.joinToString("\n")
        p[K.USER_CATEGORIES] = JSONArray().apply { s.userCategories.forEach { put(it.toJson()) } }.toString()
        p[K.LAST_APP] = s.lastApp
        p[K.LAST_INPUT] = s.lastInput
        val note = s.homeNote
        if (note == null) p.remove(K.HOME_NOTE) else p[K.HOME_NOTE] = note.toJson().toString()
        p[K.APPEARANCE] = s.appearance.toJson().toString()
        p[K.SAVED_LOOKS] = SavedLook.listToJson(s.savedLooks)
        p[K.PEXELS_KEY] = s.pexelsKey
        p[K.ALBUM] = s.album.toJson().toString()
        p[K.PHOTO_SERVERS] = s.servers.toJson().toString()
        p[K.ART] = s.art.toJson().toString()
        p[K.SCREENSAVER] = s.screensaver.toJson().toString()
        p[K.WIDGETS] = s.widgets.toJson().toString()
        p[K.HOUSE] = s.house.toJson().toString()
        p[K.AMBIENT] = s.ambient.toJson().toString()
        p[K.BRAVIA_PSK] = s.braviaPsk
        p[K.KIDS_TIMER] = s.kidsTimer.toJson().toString()
    }

    private fun String?.json(): JSONObject? = this?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun String?.toLineSet(): Set<String> = this?.split('\n')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
}
