package be.lumen.tv.data.gallery

import android.util.Base64
import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.data.net.OkHttpTransport
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.ImmichConfig
import be.lumen.tv.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/** Un album Immich. */
data class ImmichAlbum(val id: String, val name: String, val count: Int)

/** Contenu d'un dossier WebDAV : sous-dossiers (chemins) et images. */
data class DavListing(val path: String, val folders: List<DavEntry>, val images: List<DavEntry>)

/** Entrée WebDAV : [path] relatif à la racine configurée, [name] affiché, [url] absolue. */
data class DavEntry(val path: String, val name: String, val url: String)

/** Erreurs de serveur photo que l'écran explique : identifiants refusés, introuvable, réseau. */
enum class ServerError { AUTH, NOT_FOUND, NETWORK }

class ServerException(val error: ServerError, cause: Throwable? = null) : Exception(error.name, cause)

/**
 * Serveurs photo personnels pour l'album tournant : Immich (API REST, clé d'API) et WebDAV (Nextcloud,
 * Synology, ownCloud… : PROPFIND Depth 1, authentification Basic). Rien n'est copié sur la TV : Coil charge
 * les images avec les mêmes en-têtes ([GalleryImage.headers]) et les garde en cache.
 */
@Singleton
class PhotoServerRepository internal constructor(private val http: HttpClient) {

    @Inject constructor(transport: OkHttpTransport) : this(transport as HttpClient)

    // ---- Immich -------------------------------------------------------------------------------

    suspend fun immichAlbums(config: ImmichConfig): List<ImmichAlbum> = withContext(Dispatchers.IO) {
        val body = call(HttpRequest("${config.baseUrl}/api/albums", headers = immichHeaders(config)))
        parseImmichAlbums(JSONArray(body))
    }

    /** Photos d'un album (vignettes « preview », environ 1440 px, chargées avec la clé). */
    suspend fun immichImages(config: ImmichConfig, albumId: String): List<GalleryImage> = withContext(Dispatchers.IO) {
        val headers = immichHeaders(config)
        val album = JSONObject(call(HttpRequest("${config.baseUrl}/api/albums/$albumId?withoutAssets=false", headers = headers)))
        var ids = parseImmichAssets(album.optJSONArray("assets"))
        if (ids.isEmpty()) {
            // Versions récentes : les photos d'un album se lisent par la recherche.
            val query = JSONObject().put("albumIds", JSONArray().put(albumId)).put("type", "IMAGE").put("size", MAX_IMAGES)
            val found = JSONObject(call(HttpRequest("${config.baseUrl}/api/search/metadata", "POST", headers, query.toString())))
            ids = parseImmichAssets(found.optJSONObject("assets")?.optJSONArray("items"))
        }
        val caption = album.optString("albumName")
        ids.take(MAX_IMAGES).map { id ->
            GalleryImage("immich:$id", "${config.baseUrl}/api/assets/$id/thumbnail?size=preview", headers, caption)
        }
    }

    private fun immichHeaders(config: ImmichConfig) = mapOf("x-api-key" to config.apiKey.trim(), "Accept" to "application/json")

    // ---- WebDAV -------------------------------------------------------------------------------

    suspend fun davList(config: WebDavConfig, path: String = ""): DavListing = withContext(Dispatchers.IO) {
        val folderUrl = config.baseUrl + "/" + path.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val body = call(
            HttpRequest(
                url = folderUrl,
                method = "PROPFIND",
                headers = davHeaders(config) + ("Depth" to "1"),
                body = PROPFIND_BODY,
                contentType = "application/xml; charset=utf-8",
            ),
        )
        parseDav(body, config.baseUrl, path)
    }

    /** Images d'un dossier WebDAV, prêtes pour Coil (même authentification). */
    suspend fun davImages(config: WebDavConfig, path: String): List<GalleryImage> {
        val listing = davList(config, path)
        val headers = davHeaders(config)
        return listing.images.take(MAX_IMAGES).map { GalleryImage("dav:${it.path}", it.url, headers, "") }
    }

    private fun davHeaders(config: WebDavConfig): Map<String, String> =
        if (config.user.isBlank()) emptyMap() else mapOf("Authorization" to basic(config.user, config.password))

    private fun call(request: HttpRequest): String {
        val response = try {
            http.execute(request)
        } catch (e: IOException) {
            throw ServerException(ServerError.NETWORK, e)
        } catch (e: IllegalArgumentException) {
            // Adresse invalide (OkHttp refuse l'URL).
            throw ServerException(ServerError.NOT_FOUND, e)
        }
        return when {
            response.code == 401 || response.code == 403 -> throw ServerException(ServerError.AUTH)
            response.code == 404 -> throw ServerException(ServerError.NOT_FOUND)
            !response.ok -> throw ServerException(ServerError.NETWORK)
            else -> response.body
        }
    }

    companion object {
        const val MAX_IMAGES = 500

        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontenttype/><d:displayname/></d:prop></d:propfind>"""

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif")

        internal fun basic(user: String, password: String): String =
            "Basic " + Base64.encodeToString("$user:$password".toByteArray(), Base64.NO_WRAP)

        internal fun parseImmichAlbums(arr: JSONArray): List<ImmichAlbum> =
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ImmichAlbum(o.optString("id"), o.optString("albumName"), o.optInt("assetCount"))
            }.filter { it.id.isNotBlank() }

        internal fun parseImmichAssets(arr: JSONArray?): List<String> =
            (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                val o = arr?.optJSONObject(i) ?: return@mapNotNull null
                o.optString("id").takeIf { it.isNotBlank() && o.optString("type", "IMAGE") == "IMAGE" }
            }

        /**
         * Réponse multistatus d'un PROPFIND : la première entrée est le dossier lui-même (ignorée).
         * Les href sont des chemins absolus encodés ; [path] est le dossier demandé, relatif à [baseUrl].
         */
        internal fun parseDav(xml: String, baseUrl: String, path: String): DavListing {
            val base = URI(baseUrl.trimEnd('/') + "/")
            val basePath = base.rawPath.trimEnd('/')
            val folders = ArrayList<DavEntry>()
            val images = ArrayList<DavEntry>()
            val requested = path.trim('/')
            readDavResponses(xml).forEach { (href, collection, contentType) ->
                val rawPath = runCatching { URI(href).rawPath }.getOrNull() ?: href
                val decoded = URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8").trimEnd('/')
                val decodedBase = URLDecoder.decode(basePath.replace("+", "%2B"), "UTF-8")
                val relative = decoded.removePrefix(decodedBase).trim('/')
                if (relative == requested) return@forEach
                val name = relative.substringAfterLast('/')
                val url = base.resolve(rawPath).toString()
                if (collection) {
                    folders += DavEntry(relative, name, url)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (contentType.startsWith("image/") || ext in IMAGE_EXTENSIONS) images += DavEntry(relative, name, url)
                }
            }
            return DavListing(requested, folders.sortedBy { it.name.lowercase() }, images.sortedBy { it.name.lowercase() })
        }

        private data class DavItem(val href: String, val collection: Boolean, val contentType: String)

        private fun readDavResponses(xml: String): List<DavItem> {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            parser.setInput(StringReader(xml))
            val items = ArrayList<DavItem>()
            var href: String? = null
            var collection = false
            var contentType = ""
            var text = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        text = StringBuilder()
                        when (parser.name) {
                            "response" -> {
                                href = null
                                collection = false
                                contentType = ""
                            }
                            "collection" -> collection = true
                        }
                    }
                    XmlPullParser.TEXT -> text.append(parser.text)
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "href" -> if (href == null) href = text.toString().trim()
                        "getcontenttype" -> contentType = text.toString().trim().lowercase()
                        "response" -> href?.let { items += DavItem(it, collection, contentType) }
                    }
                }
                event = parser.next()
            }
            return items
        }
    }
}
