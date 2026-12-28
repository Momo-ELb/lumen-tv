package be.lumen.tv.model

import be.lumen.tv.R
import androidx.annotation.StringRes
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/** Type d'appareil branché sur une entrée HDMI : initiales + couleur de la marque, nom traduit dans strings.xml. */
enum class DeviceType(val initials: String, @StringRes val labelRes: Int, private val argb: Long) {
    PS5("PS5", R.string.device_ps5, 0xFF0070D1),
    PS4("PS4", R.string.device_ps4, 0xFF003791),
    XSX("XSX", R.string.device_xsx, 0xFF107C10),
    XSS("XSS", R.string.device_xss, 0xFF107C10),
    XB1("XB1", R.string.device_xb1, 0xFF107C10),
    SW2("SW2", R.string.device_sw2, 0xFFE60012),
    SW("SW", R.string.device_sw, 0xFFE60012),
    ATV("ATV", R.string.device_atv, 0xFF2C2C2E),
    PC("PC", R.string.device_pc, 0xFF1B2838),
    BOX("BOX", R.string.device_box, 0xFF4B5563),
    OTHER("HDMI", R.string.device_other, 0xFF3F3F46);

    val color: Color get() = Color(argb)

    companion object {
        /** Devine le type à partir du nom HDMI-CEC annoncé par l'appareil. */
        fun guessFromCec(name: String?): DeviceType? {
            val n = name?.lowercase() ?: return null
            return when {
                "playstation 5" in n || "ps5" in n -> PS5
                "playstation 4" in n || "ps4" in n -> PS4
                "playstation" in n -> PS5
                "xbox" in n -> XSX
                "switch" in n || "nintendo" in n -> SW
                "apple" in n -> ATV
                "chromecast" in n || "google tv" in n || "shield" in n -> BOX
                else -> null
            }
        }
    }
}

enum class InputState { ON, STANDBY, DISCONNECTED }

/** Une entrée HDMI physique de la TV, telle que vue par le TV Input Framework. */
data class HdmiInput(
    val inputId: String,
    val portNumber: Int,
    val cecDeviceName: String?,
    val state: InputState,
    val isDemo: Boolean = false,
) {
    val portLabel: String get() = "HDMI $portNumber"
}

/** Ce que l'utilisateur a assigné à une entrée. */
data class InputAssignment(
    val type: DeviceType,
    val customName: String = "",
    val cecWake: Boolean = true,
    val gameMode: Boolean = true,
    val hideInKids: Boolean = false,
    /**
     * Image choisie par l'utilisateur pour la tuile (fichier dans filesDir/tile_images), vide = initiales + couleur.
     * L'app n'embarque aucun logo de marque : l'image vient toujours de l'utilisateur.
     */
    val imagePath: String = "",
) {
    /** Nom donné par l'utilisateur, sinon le nom du type d'appareil dans la langue de la TV. */
    fun displayName(res: Resources): String = customName.ifBlank { res.getString(type.labelRes) }

    val hasImage: Boolean get() = imagePath.isNotBlank()

    fun toJson(): JSONObject = JSONObject()
        .put("type", type.name)
        .put("name", customName)
        .put("cecWake", cecWake)
        .put("gameMode", gameMode)
        .put("hideInKids", hideInKids)
        .put("image", imagePath)

    companion object {
        fun fromJson(o: JSONObject): InputAssignment = InputAssignment(
            type = runCatching { DeviceType.valueOf(o.optString("type", "OTHER")) }.getOrDefault(DeviceType.OTHER),
            customName = o.optString("name", ""),
            cecWake = o.optBoolean("cecWake", true),
            gameMode = o.optBoolean("gameMode", true),
            hideInKids = o.optBoolean("hideInKids", false),
            imagePath = o.optString("image", ""),
        )
    }
}

/** Une application installée, lançable depuis le launcher. */
data class TvApp(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val banner: Drawable?,
    val isLeanback: Boolean,
    val category: AppCategory = AppCategory.OTHER,
    /** Activité de lancement (clé des packs d'icônes : « paquet/activité »). */
    val activityName: String = "",
)

/** Fond d'écran choisi. Sérialisé en texte dans DataStore. */
sealed class WallpaperChoice {
    object None : WallpaperChoice()
    data class BuiltIn(val id: String) : WallpaperChoice()
    data class Local(val uri: String) : WallpaperChoice()

    /** Photo envoyée depuis le téléphone (fichier dans filesDir/phone_photos). */
    data class Uploaded(val path: String) : WallpaperChoice()

    /** Photo du web (Pexels), avec le crédit du photographe et la page de la photo. */
    data class Web(val url: String, override val credit: String = "", val page: String = "") : WallpaperChoice()

    /** Vidéo muette en boucle : fichier reçu (chemin) ou vidéo Pexels (URL), avec son crédit. */
    data class Video(val uri: String, override val credit: String = "", val page: String = "") : WallpaperChoice()

    /** Album tournant (réglages dans AppSettings.album). */
    object Album : WallpaperChoice()

    /** Crédit à afficher (plaque du mode Art, mention Pexels). */
    open val credit: String
        get() = ""

    fun serialize(): String = when (this) {
        None -> "none"
        is BuiltIn -> "builtin:$id"
        is Local -> "local:$uri"
        is Uploaded -> "upload:$path"
        is Web -> "web:" + JSONObject().put("url", url).put("credit", credit).put("page", page)
        is Video -> "video:" + JSONObject().put("uri", uri).put("credit", credit).put("page", page)
        Album -> "album"
    }

    companion object {
        fun parse(s: String?): WallpaperChoice = when {
            s == null || s == "none" -> None
            s == "album" -> Album
            s.startsWith("builtin:") -> BuiltIn(s.removePrefix("builtin:"))
            s.startsWith("local:") -> Local(s.removePrefix("local:"))
            s.startsWith("upload:") -> Uploaded(s.removePrefix("upload:"))
            s.startsWith("web:") -> runCatching {
                val o = JSONObject(s.removePrefix("web:"))
                Web(o.getString("url"), o.optString("credit"), o.optString("page"))
            }.getOrDefault(None)
            s.startsWith("video:") -> runCatching {
                val o = JSONObject(s.removePrefix("video:"))
                Video(o.getString("uri"), o.optString("credit"), o.optString("page"))
            }.getOrDefault(None)
            else -> None
        }
    }
}

/** Une photo du catalogue intégré (assets/wallpapers.json). */
data class BuiltInWallpaper(
    val id: String,
    val title: String,
    val url: String,
    val author: String,
    val page: String,
)

enum class WallpaperRotation(@StringRes val labelRes: Int) {
    NEVER(R.string.rotation_never),
    DAILY(R.string.rotation_daily),
    EACH_START(R.string.rotation_each_start),
}

/** Action déclenchée par une touche remappée de la télécommande. */
sealed class KeyAction {
    object Default : KeyAction()
    object LumenHome : KeyAction()
    object QuickSettings : KeyAction()
    object Decoration : KeyAction()
    object AllApps : KeyAction()
    object Search : KeyAction()
    object NextInput : KeyAction()
    object Mute : KeyAction()
    object AndroidSettings : KeyAction()
    object Block : KeyAction()
    data class Hdmi(val port: Int) : KeyAction()
    data class OpenApp(val packageName: String, val appLabel: String) : KeyAction()

    /** Libellé de l'action dans la langue de la TV. */
    fun label(res: Resources): String = when (this) {
        Default -> res.getString(R.string.key_action_default)
        LumenHome -> res.getString(R.string.key_action_home)
        QuickSettings -> res.getString(R.string.quick_settings)
        Decoration -> res.getString(R.string.decoration)
        AllApps -> res.getString(R.string.all_apps)
        Search -> res.getString(R.string.search_title)
        NextInput -> res.getString(R.string.key_action_next_input)
        Mute -> res.getString(R.string.key_action_mute)
        AndroidSettings -> res.getString(R.string.key_action_android_settings)
        Block -> res.getString(R.string.key_action_block)
        is Hdmi -> "HDMI $port"
        is OpenApp -> res.getString(R.string.key_action_open_app, appLabel)
    }

    fun serialize(): String = when (this) {
        Default -> "default"
        LumenHome -> "lumen_home"
        QuickSettings -> "lumen_settings"
        Decoration -> "lumen_decoration"
        AllApps -> "lumen_apps"
        Search -> "lumen_search"
        NextInput -> "next_input"
        Mute -> "mute"
        AndroidSettings -> "android_settings"
        Block -> "block"
        is Hdmi -> "hdmi:$port"
        is OpenApp -> "app:$packageName|$appLabel"
    }

    companion object {
        fun parse(s: String?): KeyAction? = when {
            s.isNullOrBlank() -> null
            s == "default" -> Default
            s == "lumen_home" -> LumenHome
            s == "lumen_settings" -> QuickSettings
            s == "lumen_decoration" -> Decoration
            s == "lumen_apps" -> AllApps
            s == "lumen_search" -> Search
            s == "next_input" -> NextInput
            s == "mute" -> Mute
            s == "android_settings" -> AndroidSettings
            s == "block" -> Block
            s.startsWith("hdmi:") -> s.removePrefix("hdmi:").toIntOrNull()?.let { Hdmi(it) }
            s.startsWith("app:") -> s.removePrefix("app:").split('|', limit = 2).let { p ->
                OpenApp(p[0], p.getOrElse(1) { p[0] })
            }
            else -> null
        }
    }
}

/**
 * Une touche remappée. Identifiée par son keyCode, ou par son scanCode quand Android ne lui
 * donne pas de keyCode (touches propres à Sony : KEYCODE_UNKNOWN).
 */
data class KeyMapping(
    val keyCode: Int,
    val scanCode: Int = 0,
    val short: KeyAction = KeyAction.Default,
    val long: KeyAction? = null,
) {
    val id: String get() = idFor(keyCode, scanCode)

    /** Une touche sans action courte ni longue n'est pas interceptée. */
    val isActive: Boolean get() = short != KeyAction.Default || long != null

    fun toJson(): JSONObject = JSONObject()
        .put("keyCode", keyCode)
        .put("scanCode", scanCode)
        .put("short", short.serialize())
        .put("long", long?.serialize() ?: "")

    companion object {
        fun idFor(keyCode: Int, scanCode: Int): String =
            if (keyCode != KeyEvent.KEYCODE_UNKNOWN) "k$keyCode" else "s$scanCode"

        fun fromJson(o: JSONObject): KeyMapping = KeyMapping(
            keyCode = o.optInt("keyCode", KeyEvent.KEYCODE_UNKNOWN),
            scanCode = o.optInt("scanCode", 0),
            short = KeyAction.parse(o.optString("short")) ?: KeyAction.Default,
            long = KeyAction.parse(o.optString("long")),
        )
    }
}

/** Météo courante (Open-Meteo). */
data class Weather(
    val temperatureC: Int,
    /** Libellé du temps (code WMO traduit), 0 si le code est inconnu. */
    @StringRes val labelRes: Int,
    val place: String,
    val fetchedAt: Long,
    /** Code WMO brut (météo animée de l'écran de veille), -1 si inconnu. */
    val code: Int = -1,
)

/** Tous les réglages persistés. */
data class AppSettings(
    val assignments: Map<String, InputAssignment> = emptyMap(),
    val favorites: List<String> = emptyList(),
    val wallpaper: WallpaperChoice = WallpaperChoice.BuiltIn("montagne"),
    val dimPercent: Int = 55,
    val blur: Boolean = false,
    val rotation: WallpaperRotation = WallpaperRotation.NEVER,
    val oledProtection: Boolean = true,
    val kidsMode: Boolean = false,
    val kidsPin: String = "",
    val showNonLeanback: Boolean = true,
    val appBanners: Boolean = true,
    val rotationLastDay: String = "",
    val rotationIndex: Int = 0,
    val weatherCity: String = "Bruxelles",
    val weatherLat: Double? = null,
    val weatherLon: Double? = null,
    val weatherLabel: String = "",
    val keyMappings: List<KeyMapping> = emptyList(),
    val remapEnabled: Boolean = true,
    val homeLayout: HomeLayout = HomeLayout.default(),
    val appCustom: Map<String, AppCustom> = emptyMap(),
    val hiddenApps: Set<String> = emptySet(),
    val lockedApps: Set<String> = emptySet(),
    val lockedInputs: Set<String> = emptySet(),
    val userCategories: List<UserCategory> = emptyList(),
    /** Dernière app ouverte depuis Lumen (widget « Dernière app »). */
    val lastApp: String = "",
    /** Dernière entrée HDMI ouverte depuis Lumen (capsule d'état). */
    val lastInput: String = "",
    /** Note envoyée depuis le téléphone, affichée sur l'accueil jusqu'à son expiration. */
    val homeNote: HomeNote? = null,
    /** Thème, focus, police, surfaces, icônes (v0.6). */
    val appearance: Appearance = Appearance(),
    val savedLooks: List<SavedLook> = emptyList(),
    /** v0.7 : clé API Pexels (gratuite), album tournant, accès aux serveurs photo, mode Art, écran de veille. */
    val pexelsKey: String = "",
    val album: AlbumSettings = AlbumSettings(),
    val servers: PhotoServers = PhotoServers(),
    val art: ArtFrame = ArtFrame(),
    val screensaver: ScreensaverSettings = ScreensaverSettings(),
    /** v0.8 : villes, agendas, flux, devises, cryptos et Wi-Fi invités des widgets. */
    val widgets: WidgetSettings = WidgetSettings(),
    /** v0.9 : Home Assistant et webhooks, éclairage d'ambiance, clé du contrôle IP de la TV, minuteur enfant. */
    val house: HouseSettings = HouseSettings(),
    val ambient: AmbientSettings = AmbientSettings(),
    val braviaPsk: String = "",
    val kidsTimer: KidsTimer = KidsTimer(),
    /** v1.0 : rapports de plantage Firebase Crashlytics (À propos et confidentialité). */
    val crashReports: Boolean = true,
) {
    /** Apps autorisées en mode enfants : celles placées sur l'accueil hors rangées masquées pour les enfants. */
    val kidsAllowedApps: Set<String> get() = homeLayout.allPackages(includeKidsHidden = false)

    fun custom(packageName: String): AppCustom = appCustom[packageName] ?: AppCustom()

    /** Toutes les images de tuiles encore utilisées (entrées HDMI et apps). */
    val usedTileImages: Set<String>
        get() = (assignments.values.map { it.imagePath } + appCustom.values.map { it.imagePath })
            .filter { it.isNotBlank() }
            .toSet()
}
