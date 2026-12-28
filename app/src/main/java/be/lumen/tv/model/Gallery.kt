package be.lumen.tv.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import be.lumen.tv.R
import org.json.JSONObject
import kotlin.random.Random

// ---- v0.7 : album tournant, serveurs photo, mode Art, écran de veille ---------------------------

/** D'où viennent les photos de l'album tournant. */
enum class AlbumSource(@StringRes val labelRes: Int) {
    PHONE_PHOTOS(R.string.album_source_phone),
    TV_FOLDER(R.string.album_source_tv),
    IMMICH(R.string.album_source_immich),
    WEBDAV(R.string.album_source_webdav),
}

/**
 * Album tournant : [folder] est l'identifiant du dossier de la TV (bucket MediaStore), de l'album Immich
 * ou le chemin WebDAV, selon [source] ; [folderLabel] est son nom affiché.
 */
data class AlbumSettings(
    val source: AlbumSource = AlbumSource.PHONE_PHOTOS,
    val folder: String = "",
    val folderLabel: String = "",
    val shuffle: Boolean = true,
    val intervalMinutes: Int = 5,
) {
    val intervalMs: Long get() = intervalMinutes.coerceAtLeast(1) * 60_000L

    fun toJson(): JSONObject = JSONObject()
        .put("source", source.name)
        .put("folder", folder)
        .put("folderLabel", folderLabel)
        .put("shuffle", shuffle)
        .put("interval", intervalMinutes)

    companion object {
        val INTERVALS = listOf(1, 5, 15, 30, 60)

        fun fromJson(o: JSONObject?): AlbumSettings {
            if (o == null) return AlbumSettings()
            return AlbumSettings(
                source = enumOr(o.optString("source"), AlbumSource.PHONE_PHOTOS),
                folder = o.optString("folder"),
                folderLabel = o.optString("folderLabel"),
                shuffle = o.optBoolean("shuffle", true),
                intervalMinutes = o.optInt("interval", 5).takeIf { it in INTERVALS } ?: 5,
            )
        }
    }
}

/** Serveur Immich : adresse (https://photos.exemple.be) et clé d'API (en-tête x-api-key). */
data class ImmichConfig(val url: String = "", val apiKey: String = "") {
    val configured: Boolean get() = url.isNotBlank() && apiKey.isNotBlank()
    val baseUrl: String get() = url.trim().trimEnd('/')
}

/** Partage WebDAV (Nextcloud, NAS…) : adresse du dossier racine, identifiant, mot de passe. */
data class WebDavConfig(val url: String = "", val user: String = "", val password: String = "") {
    val configured: Boolean get() = url.isNotBlank()
    val baseUrl: String get() = url.trim().trimEnd('/')
}

/**
 * Accès aux serveurs photo. Stockés dans le DataStore privé de l'app (comme le code parental) :
 * ils ne quittent jamais la TV, mais une sauvegarde ADB de l'app les contiendrait.
 */
data class PhotoServers(val immich: ImmichConfig = ImmichConfig(), val webdav: WebDavConfig = WebDavConfig()) {
    fun toJson(): JSONObject = JSONObject()
        .put("immichUrl", immich.url)
        .put("immichKey", immich.apiKey)
        .put("davUrl", webdav.url)
        .put("davUser", webdav.user)
        .put("davPassword", webdav.password)

    companion object {
        fun fromJson(o: JSONObject?): PhotoServers {
            if (o == null) return PhotoServers()
            return PhotoServers(
                immich = ImmichConfig(o.optString("immichUrl"), o.optString("immichKey")),
                webdav = WebDavConfig(o.optString("davUrl"), o.optString("davUser"), o.optString("davPassword")),
            )
        }
    }
}

/** Cadre du mode Art (couleur de la baguette, aucune image embarquée). */
enum class FrameStyle(@StringRes val labelRes: Int, val color: Color, val edge: Color) {
    NONE(R.string.frame_none, Color.Transparent, Color.Transparent),
    BLACK(R.string.frame_black, Color(0xFF111111), Color(0xFF2A2A2A)),
    WHITE(R.string.frame_white, Color(0xFFF2F2EE), Color(0xFFD9D9D2)),
    OAK(R.string.frame_oak, Color(0xFF6B4A2B), Color(0xFF8A6640)),
    GOLD(R.string.frame_gold, Color(0xFFB08D3C), Color(0xFFD9B865)),
}

/** Couleur du passe-partout (le carton autour de l'image). */
enum class MatColor(@StringRes val labelRes: Int, val color: Color) {
    WHITE(R.string.mat_white, Color(0xFFF3F1EC)),
    CREAM(R.string.mat_cream, Color(0xFFE9E1D0)),
    CHARCOAL(R.string.mat_charcoal, Color(0xFF2B2B2E)),
    BLACK(R.string.mat_black, Color(0xFF050505)),
}

/** Encadrement : cadre, passe-partout (en % de la hauteur), plaque sous l'image, et où l'appliquer. */
data class ArtFrame(
    val style: FrameStyle = FrameStyle.NONE,
    val matPercent: Int = 0,
    val mat: MatColor = MatColor.WHITE,
    val plaque: Boolean = false,
    val onWallpaper: Boolean = true,
    val onScreensaver: Boolean = true,
) {
    /** Faux quand rien n'est choisi : le fond reste plein écran. */
    val active: Boolean get() = style != FrameStyle.NONE || matPercent > 0 || plaque

    fun toJson(): JSONObject = JSONObject()
        .put("style", style.name)
        .put("mat", matPercent)
        .put("matColor", mat.name)
        .put("plaque", plaque)
        .put("onWallpaper", onWallpaper)
        .put("onScreensaver", onScreensaver)

    companion object {
        val MAT_STEPS = listOf(0, 4, 8, 12, 16, 20)

        fun fromJson(o: JSONObject?): ArtFrame {
            if (o == null) return ArtFrame()
            return ArtFrame(
                style = enumOr(o.optString("style"), FrameStyle.NONE),
                matPercent = o.optInt("mat", 0).coerceIn(0, MAT_STEPS.last()),
                mat = enumOr(o.optString("matColor"), MatColor.WHITE),
                plaque = o.optBoolean("plaque", false),
                onWallpaper = o.optBoolean("onWallpaper", true),
                onScreensaver = o.optBoolean("onScreensaver", true),
            )
        }
    }
}

/** Ce que montre l'écran de veille. */
enum class ScreensaverSource(@StringRes val labelRes: Int) {
    WALLPAPER(R.string.saver_source_wallpaper),
    ALBUM(R.string.saver_source_album),
    PHONE_PHOTOS(R.string.saver_source_phone),
    VIDEO(R.string.saver_source_video),
}

/**
 * Écran de veille (Android TV et veille de Lumen) : source, horloge, météo animée, horloge au repos sur
 * l'accueil atténué, et délai de la veille de Lumen sur l'accueil (0 = jamais).
 * [video] : chemin d'une vidéo reçue du téléphone ; vide = la plus récente.
 */
data class ScreensaverSettings(
    val source: ScreensaverSource = ScreensaverSource.WALLPAPER,
    val clock: Boolean = true,
    val weather: Boolean = true,
    val idleClock: Boolean = false,
    val autoMinutes: Int = 0,
    val video: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("source", source.name)
        .put("clock", clock)
        .put("weather", weather)
        .put("idleClock", idleClock)
        .put("auto", autoMinutes)
        .put("video", video)

    companion object {
        val AUTO_STEPS = listOf(0, 5, 10, 15, 30)

        fun fromJson(o: JSONObject?): ScreensaverSettings {
            if (o == null) return ScreensaverSettings()
            return ScreensaverSettings(
                source = enumOr(o.optString("source"), ScreensaverSource.WALLPAPER),
                clock = o.optBoolean("clock", true),
                weather = o.optBoolean("weather", true),
                idleClock = o.optBoolean("idleClock", false),
                autoMinutes = o.optInt("auto", 0).takeIf { it in AUTO_STEPS } ?: 0,
                video = o.optString("video"),
            )
        }
    }
}

/**
 * Une image de galerie : [data] est ce que Coil charge (URL, fichier, Uri), [headers] les en-têtes
 * nécessaires (clé Immich, authentification WebDAV), [caption] le texte de la plaque.
 */
data class GalleryImage(
    val key: String,
    val data: Any,
    val headers: Map<String, String> = emptyMap(),
    val caption: String = "",
)

/** Ce que l'arrière-plan affiche : une image, une vidéo muette en boucle ou un diaporama. */
sealed interface BackdropSource {
    object Empty : BackdropSource

    data class Image(val image: GalleryImage) : BackdropSource

    data class Video(val uri: String, val caption: String = "") : BackdropSource

    data class Slideshow(val images: List<GalleryImage>, val intervalMs: Long, val shuffle: Boolean) : BackdropSource
}

/** Ordre de passage d'un diaporama : dans l'ordre, ou aléatoire sans répétition avant la fin du tour. */
class AlbumPlaylist(private val size: Int, private val shuffle: Boolean, private val random: Random = Random.Default) {
    private var order: List<Int> = newOrder(-1)
    private var position = 0

    /** Index de l'image affichée. */
    val current: Int get() = if (size == 0) -1 else order[position]

    /** Passe à l'image suivante et renvoie son index (-1 si la liste est vide). */
    fun next(): Int {
        if (size == 0) return -1
        position++
        if (position >= order.size) {
            order = newOrder(order.last())
            position = 0
        }
        return current
    }

    private fun newOrder(previous: Int): List<Int> {
        if (size == 0) return emptyList()
        if (!shuffle) return (0 until size).toList()
        val shuffled = (0 until size).shuffled(random)
        // Jamais deux fois la même image d'affilée entre deux tours.
        return if (size > 1 && shuffled.first() == previous) shuffled.drop(1) + shuffled.first() else shuffled
    }
}

/** Type de temps pour la météo animée (codes WMO d'Open-Meteo). */
enum class WeatherKind {
    CLEAR, CLOUDY, FOG, RAIN, SNOW, STORM, UNKNOWN;

    companion object {
        fun of(code: Int): WeatherKind = when (code) {
            0, 1 -> CLEAR
            2, 3 -> CLOUDY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> STORM
            else -> UNKNOWN
        }
    }
}

internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default
