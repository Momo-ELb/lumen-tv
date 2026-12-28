package be.lumen.tv.data.house

import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.gallery.ServerException
import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.HaAction
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.HomeAssistantConfig
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Maison connectée sans compte en ligne : Home Assistant (API REST, jeton longue durée), webhooks de l'utilisateur,
 * éclairage d'ambiance WLED (API JSON) ou Hyperion (JSON-RPC sur HTTP). Tout passe par le réseau local.
 */
@Singleton
class HouseRepository @Inject constructor(private val http: HttpClient) {

    // ---- Home Assistant --------------------------------------------------------------------------

    /** Entités utiles sur la TV, avec leur pièce (vide si l'entité n'en a pas), triées par pièce puis par nom. */
    suspend fun entities(config: HomeAssistantConfig): List<HaEntity> = withContext(Dispatchers.IO) {
        val body = call(HttpRequest("${config.baseUrl}/api/states", headers = haHeaders(config)))
        // Une page HTML (mauvais port, proxy) au lieu de la liste JSON : l'adresse n'est pas celle de l'API.
        val states = parseStates(runCatching { JSONArray(body) }.getOrElse { throw ServerException(ServerError.NOT_FOUND, it) })
        val areas = runCatching {
            val template = JSONObject().put("template", AREA_TEMPLATE).toString()
            parseAreas(call(HttpRequest("${config.baseUrl}/api/template", "POST", haHeaders(config), template)))
        }.getOrDefault(emptyMap())
        states.map { it.copy(area = areas[it.id].orEmpty()) }.sortedWith(compareBy<HaEntity>({ it.area.ifBlank { "\uFFFF" } }, { it.name.lowercase() }))
    }

    /** Appelle le service qui correspond à [action] (light/toggle, cover/open_cover, lock/unlock…). */
    suspend fun run(config: HomeAssistantConfig, entity: HaEntity, action: HaAction = entity.action) {
        if (action == HaAction.NONE) return
        val body = JSONObject().put("entity_id", entity.id).toString()
        withContext(Dispatchers.IO) {
            call(HttpRequest("${config.baseUrl}/api/services/${entity.domain}/${action.service}", "POST", haHeaders(config), body))
        }
    }

    private fun haHeaders(config: HomeAssistantConfig) = mapOf("Authorization" to "Bearer ${config.token.trim()}")

    // ---- Webhooks ---------------------------------------------------------------------------------

    suspend fun fire(button: WebhookButton) {
        val body = if (button.method == WebhookMethod.POST) button.body.ifBlank { DEFAULT_BODY } else null
        val type = if (body?.trimStart()?.startsWith("{") == true) "application/json" else "text/plain; charset=utf-8"
        withContext(Dispatchers.IO) { call(HttpRequest(httpUrl(button.url), button.method.name, emptyMap(), body, type)) }
    }

    // ---- Éclairage d'ambiance ------------------------------------------------------------------------

    /** Toute la bande à la couleur [rgb] (0xRRGGBB), à la luminosité choisie. */
    suspend fun ambientColor(settings: AmbientSettings, rgb: Int) {
        if (!settings.active) return
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        val request = when (settings.provider) {
            AmbientProvider.WLED -> {
                val bri = (settings.brightness * 255 / 100).coerceIn(1, 255)
                val body = JSONObject().put("on", true).put("bri", bri)
                    .put("seg", JSONArray().put(JSONObject().put("col", JSONArray().put(JSONArray(listOf(r, g, b))))))
                HttpRequest("${wledBase(settings.url)}/json/state", "POST", emptyMap(), body.toString())
            }
            AmbientProvider.HYPERION -> {
                val k = settings.brightness / 100.0
                val color = JSONArray(listOf((r * k).toInt(), (g * k).toInt(), (b * k).toInt()))
                val body = JSONObject().put("command", "color").put("color", color).put("priority", HYPERION_PRIORITY).put("origin", ORIGIN)
                HttpRequest("${hyperionBase(settings.url)}/json-rpc", "POST", hyperionHeaders(settings), body.toString())
            }
            AmbientProvider.NONE -> return
        }
        withContext(Dispatchers.IO) { call(request) }
    }

    /** Lumen passe derrière : WLED s'éteint, Hyperion reprend sa source (capture, effet…). */
    suspend fun ambientOff(settings: AmbientSettings) {
        if (!settings.active) return
        val request = when (settings.provider) {
            AmbientProvider.WLED -> HttpRequest("${wledBase(settings.url)}/json/state", "POST", emptyMap(), """{"on":false}""")
            AmbientProvider.HYPERION -> {
                val body = JSONObject().put("command", "clear").put("priority", HYPERION_PRIORITY).toString()
                HttpRequest("${hyperionBase(settings.url)}/json-rpc", "POST", hyperionHeaders(settings), body)
            }
            AmbientProvider.NONE -> return
        }
        withContext(Dispatchers.IO) { call(request) }
    }

    private fun hyperionHeaders(settings: AmbientSettings) =
        if (settings.token.isBlank()) emptyMap() else mapOf("Authorization" to "token ${settings.token.trim()}")

    private fun call(request: HttpRequest): String {
        val response = try {
            http.execute(request)
        } catch (e: IOException) {
            throw ServerException(ServerError.NETWORK, e)
        } catch (e: IllegalArgumentException) {
            throw ServerException(ServerError.NOT_FOUND, e)
        }
        return when {
            response.code == 401 || response.code == 403 -> throw ServerException(ServerError.AUTH)
            response.code == 404 -> throw ServerException(ServerError.NOT_FOUND)
            !response.ok -> throw ServerException(ServerError.NETWORK)
            // Hyperion répond 200 avec {"success":false,"error":"No Authorization"} quand le jeton manque.
            response.body.contains("\"success\":false") && response.body.contains("Authorization") -> throw ServerException(ServerError.AUTH)
            else -> response.body
        }
    }

    companion object {
        const val HYPERION_PRIORITY = 64
        private const val ORIGIN = "Lumen TV"
        private const val DEFAULT_BODY = """{"source":"Lumen TV"}"""
        private const val AREA_TEMPLATE = "{% for s in states %}{{ s.entity_id }}|{{ area_name(s.entity_id) or '' }}\n{% endfor %}"

        fun httpUrl(url: String): String {
            val u = url.trim().trimEnd('/')
            return if (u.startsWith("http://", true) || u.startsWith("https://", true)) u else "http://$u"
        }

        internal fun wledBase(url: String) = httpUrl(url)

        /** Hyperion : port 8090 par défaut quand l'adresse n'en donne pas. */
        internal fun hyperionBase(url: String): String {
            val base = httpUrl(url)
            val host = base.substringAfter("://").substringBefore('/')
            return if (':' in host) base else base.replaceFirst(host, "$host:8090")
        }

        internal fun parseStates(arr: JSONArray): List<HaEntity> = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("entity_id")
            if (id.substringBefore('.') !in HaEntity.DOMAINS) return@mapNotNull null
            val attrs = o.optJSONObject("attributes")
            HaEntity(
                id = id,
                name = attrs?.optString("friendly_name").orEmpty().ifBlank { id.substringAfter('.').replace('_', ' ') },
                state = o.optString("state"),
                unit = attrs?.optString("unit_of_measurement").orEmpty(),
            )
        }

        internal fun parseAreas(text: String): Map<String, String> = text.lines().mapNotNull { line ->
            val (id, area) = line.split('|', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            id.trim().takeIf { it.isNotBlank() }?.let { it to area.trim() }
        }.toMap()
    }
}
