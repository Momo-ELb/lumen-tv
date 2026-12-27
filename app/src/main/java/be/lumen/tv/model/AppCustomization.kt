package be.lumen.tv.model

import org.json.JSONArray
import org.json.JSONObject

/** Forme des tuiles d'app. DEFAULT = forme globale du launcher (arrondi). */
enum class TileShape { DEFAULT, ROUNDED, CAPSULE, SQUARE, SQUIRCLE }

/** Catégories automatiques de « Toutes les apps ». */
enum class AppCategory { VIDEO, MUSIC, GAMES, NEWS, PHOTOS, EDUCATION, TOOLS, OTHER }

/** Personnalisation d'une app par l'utilisateur (nom, image, forme, couleur du nom). */
data class AppCustom(
    val name: String = "",
    /** Image choisie par l'utilisateur (fichier dans filesDir/tile_images), vide = bannière ou icône de l'app. */
    val imagePath: String = "",
    val shape: TileShape = TileShape.DEFAULT,
    /** Couleur du nom en ARGB ; null = blanc. */
    val labelColor: Long? = null,
    val hideLabel: Boolean = false,
) {
    val isEmpty: Boolean get() = this == AppCustom()

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("image", imagePath)
        .put("shape", shape.name)
        .put("labelColor", labelColor ?: JSONObject.NULL)
        .put("hideLabel", hideLabel)

    companion object {
        fun fromJson(o: JSONObject): AppCustom = AppCustom(
            name = o.optString("name", ""),
            imagePath = o.optString("image", ""),
            shape = runCatching { TileShape.valueOf(o.optString("shape")) }.getOrDefault(TileShape.DEFAULT),
            labelColor = if (o.isNull("labelColor")) null else o.optLong("labelColor"),
            hideLabel = o.optBoolean("hideLabel", false),
        )

        /** Couleurs proposées pour le nom (blanc, gris clair, jaune doux, bleu doux). */
        val LABEL_COLORS: List<Long> = listOf(0xFFFFFFFF, 0xFFA1A1AA, 0xFFFDE68A, 0xFF93C5FD)
    }
}

/** Catégorie créée par l'utilisateur dans « Toutes les apps ». */
data class UserCategory(val id: String, val name: String, val apps: List<String> = emptyList()) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("apps", JSONArray().apply { apps.forEach { put(it) } })

    companion object {
        fun fromJson(o: JSONObject): UserCategory? = UserCategory(
            id = o.optString("id").ifBlank { return null },
            name = o.optString("name", ""),
            apps = o.optJSONArray("apps").strings(),
        )
    }
}

/**
 * Catégorie automatique d'une app : d'abord la catégorie déclarée par l'app (ApplicationInfo.category),
 * puis quelques paquets courants sur les TV belges, sinon « Autres ».
 */
object AppCategories {

    private val known: List<Pair<String, AppCategory>> = listOf(
        "netflix" to AppCategory.VIDEO, "youtube" to AppCategory.VIDEO, "disney" to AppCategory.VIDEO,
        "amazon.avod" to AppCategory.VIDEO, "primevideo" to AppCategory.VIDEO, "plexapp" to AppCategory.VIDEO,
        "kodi" to AppCategory.VIDEO, "videolan" to AppCategory.VIDEO, "rtbf" to AppCategory.VIDEO,
        "vrt" to AppCategory.VIDEO, "vtm" to AppCategory.VIDEO, "streamz" to AppCategory.VIDEO,
        "twitch" to AppCategory.VIDEO, "pluto" to AppCategory.VIDEO, "molotov" to AppCategory.VIDEO,
        "canalplus" to AppCategory.VIDEO, "proximus" to AppCategory.VIDEO, "telenet" to AppCategory.VIDEO,
        "spotify" to AppCategory.MUSIC, "deezer" to AppCategory.MUSIC, "tidal" to AppCategory.MUSIC,
        "music" to AppCategory.MUSIC, "radio" to AppCategory.MUSIC, "podcast" to AppCategory.MUSIC,
        "steam" to AppCategory.GAMES, "xbox" to AppCategory.GAMES, "playstation" to AppCategory.GAMES,
        "geforce" to AppCategory.GAMES, "game" to AppCategory.GAMES,
        "news" to AppCategory.NEWS, "euronews" to AppCategory.NEWS,
        "photos" to AppCategory.PHOTOS, "gallery" to AppCategory.PHOTOS,
        "kids" to AppCategory.EDUCATION, "khan" to AppCategory.EDUCATION, "com.ted" to AppCategory.EDUCATION,
        "settings" to AppCategory.TOOLS, "browser" to AppCategory.TOOLS, "chrome" to AppCategory.TOOLS,
        "file" to AppCategory.TOOLS, "vpn" to AppCategory.TOOLS, "speedtest" to AppCategory.TOOLS,
    )

    /**
     * @param declared valeur de ApplicationInfo.category (−1 = non déclarée), passée en Int pour rester testable
     * sur la JVM : 0 jeu, 1 audio, 2 vidéo, 3 image, 4 social, 5 actualités, 6 cartes, 7 productivité.
     */
    fun of(packageName: String, declared: Int, isGame: Boolean = false): AppCategory {
        when {
            isGame || declared == 0 -> return AppCategory.GAMES
            declared == 1 -> return AppCategory.MUSIC
            declared == 2 -> return AppCategory.VIDEO
            declared == 3 -> return AppCategory.PHOTOS
            declared == 5 -> return AppCategory.NEWS
            declared == 6 || declared == 7 -> return AppCategory.TOOLS
        }
        val pkg = packageName.lowercase()
        return known.firstOrNull { (fragment, _) -> fragment in pkg }?.second ?: AppCategory.OTHER
    }
}
