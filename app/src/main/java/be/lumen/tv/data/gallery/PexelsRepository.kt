package be.lumen.tv.data.gallery

import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpException
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.data.net.OkHttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Une photo Pexels : vignette pour la grille, image 1920×1080 pour le fond, crédit du photographe. */
data class PexelsPhoto(
    val id: Long,
    val thumb: String,
    val full: String,
    val photographer: String,
    val page: String,
    val alt: String,
    val avgColor: String,
)

/** Une vidéo Pexels : image d'aperçu, fichier MP4 choisi (≤ 1920 px de large), auteur. */
data class PexelsVideo(
    val id: Long,
    val thumb: String,
    val file: String,
    val width: Int,
    val height: Int,
    val duration: Int,
    val author: String,
    val page: String,
)

/** Une page de résultats et le nombre de requêtes restantes dans l'heure (en-tête X-Ratelimit-Remaining). */
data class PexelsPage<T>(val items: List<T>, val page: Int, val hasMore: Boolean, val remaining: Int? = null)

/** Erreurs que l'écran distingue : clé refusée, quota atteint, réseau. */
enum class PexelsError { BAD_KEY, RATE_LIMIT, NETWORK }

class PexelsException(val error: PexelsError, cause: Throwable? = null) : Exception(error.name, cause)

/**
 * API Pexels (https://www.pexels.com/api/) : recherche de photos et de vidéos avec la clé gratuite de
 * l'utilisateur (en-tête Authorization). Sans recherche : photos « curated » et vidéos populaires.
 * Règles de Pexels : lien visible vers Pexels et crédit du photographe à chaque image.
 */
@Singleton
class PexelsRepository internal constructor(private val http: HttpClient, private val baseUrl: String = BASE_URL) {

    @Inject constructor(transport: OkHttpTransport) : this(transport as HttpClient)

    suspend fun photos(key: String, query: String, color: String? = null, page: Int = 1): PexelsPage<PexelsPhoto> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            val url = if (q.isEmpty() && color == null) {
                "$baseUrl/v1/curated?per_page=$PER_PAGE&page=$page"
            } else {
                buildString {
                    append("$baseUrl/v1/search?query=").append(encode(q.ifEmpty { DEFAULT_QUERY }))
                    append("&orientation=landscape&size=large&per_page=$PER_PAGE&page=$page")
                    if (color != null) append("&color=").append(encode(color))
                }
            }
            val (json, remaining) = get(key, url)
            parsePhotos(json, remaining)
        }

    suspend fun videos(key: String, query: String, page: Int = 1): PexelsPage<PexelsVideo> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val url = if (q.isEmpty()) {
            "$baseUrl/videos/popular?per_page=$PER_PAGE&page=$page&min_width=1280"
        } else {
            "$baseUrl/videos/search?query=${encode(q)}&orientation=landscape&size=medium&per_page=$PER_PAGE&page=$page"
        }
        val (json, remaining) = get(key, url)
        parseVideos(json, remaining)
    }

    /** Télécharge une vidéo choisie dans [dir] (fond d'écran hors-ligne) et renvoie le fichier. */
    suspend fun downloadVideo(video: PexelsVideo, dir: File, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val target = File(dir, "pexels_${video.id}.mp4")
        if (target.exists() && target.length() > 0) return@withContext target
        try {
            http.download(video.file, target) { done, total -> if (total > 0) onProgress(done.toFloat() / total) }
        } catch (e: java.io.IOException) {
            throw PexelsException(PexelsError.NETWORK, e)
        }
        target
    }

    private fun get(key: String, url: String): Pair<JSONObject, Int?> {
        val response = try {
            http.execute(HttpRequest(url, headers = mapOf("Authorization" to key.trim())))
        } catch (e: java.io.IOException) {
            throw PexelsException(if (e is HttpException && e.code == 401) PexelsError.BAD_KEY else PexelsError.NETWORK, e)
        }
        when (response.code) {
            401, 403 -> throw PexelsException(PexelsError.BAD_KEY)
            429 -> throw PexelsException(PexelsError.RATE_LIMIT)
        }
        if (!response.ok) throw PexelsException(PexelsError.NETWORK)
        val json = runCatching { JSONObject(response.body) }.getOrElse { throw PexelsException(PexelsError.NETWORK, it) }
        return json to response.header("x-ratelimit-remaining")?.toIntOrNull()
    }

    companion object {
        const val BASE_URL = "https://api.pexels.com"
        const val PER_PAGE = 24
        private const val DEFAULT_QUERY = "landscape"
        private const val MAX_VIDEO_WIDTH = 1920

        /** Couleurs proposées (valeurs acceptées par le paramètre color de Pexels). */
        val COLORS = listOf("green", "blue", "turquoise", "orange", "red", "pink", "violet", "white", "black")

        private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")

        internal fun parsePhotos(o: JSONObject, remaining: Int? = null): PexelsPage<PexelsPhoto> {
            val arr = o.optJSONArray("photos")
            val items = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                val p = arr?.optJSONObject(i) ?: return@mapNotNull null
                val src = p.optJSONObject("src") ?: return@mapNotNull null
                val original = src.optString("original").ifBlank { return@mapNotNull null }
                PexelsPhoto(
                    id = p.optLong("id"),
                    thumb = src.optString("medium").ifBlank { src.optString("small") },
                    full = original.substringBefore('?') + "?auto=compress&cs=tinysrgb&w=1920&h=1080&fit=crop",
                    photographer = p.optString("photographer"),
                    page = p.optString("url"),
                    alt = p.optString("alt"),
                    avgColor = p.optString("avg_color"),
                )
            }
            return PexelsPage(items, o.optInt("page", 1), o.optString("next_page").isNotBlank(), remaining)
        }

        internal fun parseVideos(o: JSONObject, remaining: Int? = null): PexelsPage<PexelsVideo> {
            val arr = o.optJSONArray("videos")
            val items = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                val v = arr?.optJSONObject(i) ?: return@mapNotNull null
                val files = v.optJSONArray("video_files") ?: return@mapNotNull null
                // Le plus grand fichier MP4 qui tient dans 1920 px de large (l'AG9 décode le 1080p sans peine).
                val best = (0 until files.length()).mapNotNull { files.optJSONObject(it) }
                    .filter { it.optString("file_type") == "video/mp4" && it.optInt("width") in 1..MAX_VIDEO_WIDTH }
                    .maxByOrNull { it.optInt("width") }
                    ?: return@mapNotNull null
                PexelsVideo(
                    id = v.optLong("id"),
                    thumb = v.optString("image"),
                    file = best.optString("link"),
                    width = best.optInt("width"),
                    height = best.optInt("height"),
                    duration = v.optInt("duration"),
                    author = v.optJSONObject("user")?.optString("name").orEmpty(),
                    page = v.optString("url"),
                )
            }
            return PexelsPage(items, o.optInt("page", 1), o.optString("next_page").isNotBlank(), remaining)
        }
    }
}
