package be.lumen.tv.model

import android.graphics.drawable.Drawable
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/** Type d'appareil branché sur une entrée HDMI : initiales + couleur de la marque. */
enum class DeviceType(val initials: String, val label: String, private val argb: Long) {
    PS5("PS5", "PlayStation 5", 0xFF0070D1),
    PS4("PS4", "PlayStation 4", 0xFF003791),
    XSX("XSX", "Xbox Series X", 0xFF107C10),
    XSS("XSS", "Xbox Series S", 0xFF107C10),
    XB1("XB1", "Xbox One", 0xFF107C10),
    SW2("SW2", "Nintendo Switch 2", 0xFFE60012),
    SW("SW", "Nintendo Switch", 0xFFE60012),
    ATV("ATV", "Apple TV", 0xFF2C2C2E),
    PC("PC", "PC / Steam", 0xFF1B2838),
    BOX("BOX", "Décodeur TV", 0xFF4B5563),
    OTHER("HDMI", "Autre appareil", 0xFF3F3F46);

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
    val displayName: String get() = customName.ifBlank { type.label }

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
)

/** Fond d'écran choisi. Sérialisé en texte dans DataStore. */
sealed class WallpaperChoice {
    object None : WallpaperChoice()
    data class BuiltIn(val id: String) : WallpaperChoice()
    data class Local(val uri: String) : WallpaperChoice()

    /** Photo envoyée depuis le téléphone (fichier dans filesDir/phone_photos). */
    data class Uploaded(val path: String) : WallpaperChoice()

    fun serialize(): String = when (this) {
        None -> "none"
        is BuiltIn -> "builtin:$id"
        is Local -> "local:$uri"
        is Uploaded -> "upload:$path"
    }

    companion object {
        fun parse(s: String?): WallpaperChoice = when {
            s == null || s == "none" -> None
            s.startsWith("builtin:") -> BuiltIn(s.removePrefix("builtin:"))
            s.startsWith("local:") -> Local(s.removePrefix("local:"))
            s.startsWith("upload:") -> Uploaded(s.removePrefix("upload:"))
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

enum class WallpaperRotation(val label: String) {
    NEVER("Jamais"),
    DAILY("Chaque jour"),
    EACH_START("À chaque allumage"),
}

/** Action déclenchée par une touche remappée de la télécommande. */
sealed class KeyAction(val label: String) {
    object Default : KeyAction("Comportement normal")
    object LumenHome : KeyAction("Accueil Lumen TV")
    object QuickSettings : KeyAction("Réglages rapides")
    object Decoration : KeyAction("Décoration")
    object AllApps : KeyAction("Toutes les apps")
    object NextInput : KeyAction("Entrée HDMI suivante")
    object Mute : KeyAction("Couper / remettre le son")
    object AndroidSettings : KeyAction("Paramètres Android TV")
    object Block : KeyAction("Ne rien faire")
    data class Hdmi(val port: Int) : KeyAction("HDMI $port")
    data class OpenApp(val packageName: String, val appLabel: String) : KeyAction("Ouvrir $appLabel")

    fun serialize(): String = when (this) {
        Default -> "default"
        LumenHome -> "lumen_home"
        QuickSettings -> "lumen_settings"
        Decoration -> "lumen_decoration"
        AllApps -> "lumen_apps"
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
    val description: String,
    val place: String,
    val fetchedAt: Long,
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
