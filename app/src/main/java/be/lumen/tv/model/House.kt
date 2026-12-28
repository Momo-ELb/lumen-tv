package be.lumen.tv.model

import androidx.annotation.StringRes
import be.lumen.tv.R
import org.json.JSONArray
import org.json.JSONObject

// ---- v0.9 : maison (Home Assistant, webhooks), ambiance, TV Bravia, minuteur enfant ------------

/** Serveur Home Assistant : adresse (http://homeassistant.local:8123) et jeton longue durée (profil HA). */
data class HomeAssistantConfig(val url: String = "", val token: String = "") {
    val configured: Boolean get() = url.isNotBlank() && token.isNotBlank()
    val baseUrl: String get() = url.trim().trimEnd('/').removeSuffix("/api")
}

enum class WebhookMethod { GET, POST }

/** Un bouton qui appelle une adresse (n8n, IFTTT, Node-RED, webhook Home Assistant…). */
data class WebhookButton(
    val id: String,
    val name: String,
    val url: String,
    val method: WebhookMethod = WebhookMethod.POST,
    val body: String = "",
    /** Demande le code parental avant l'appel. */
    val protected: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("url", url).put("method", method.name).put("body", body).put("protected", protected)

    companion object {
        fun fromJson(o: JSONObject): WebhookButton? {
            val url = o.optString("url").takeIf { it.isNotBlank() } ?: return null
            return WebhookButton(
                id = o.optString("id").ifBlank { url },
                name = o.optString("name").ifBlank { url },
                url = url,
                method = enumOr(o.optString("method"), WebhookMethod.POST),
                body = o.optString("body"),
                protected = o.optBoolean("protected", false),
            )
        }
    }
}

/** Réglages de l'écran Maison : serveur, favoris (widget Maison) et webhooks. */
data class HouseSettings(
    val homeAssistant: HomeAssistantConfig = HomeAssistantConfig(),
    val favorites: List<String> = emptyList(),
    val webhooks: List<WebhookButton> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("haUrl", homeAssistant.url)
        .put("haToken", homeAssistant.token)
        .put("favorites", JSONArray(favorites))
        .put("webhooks", JSONArray().apply { webhooks.forEach { put(it.toJson()) } })

    companion object {
        const val MAX_FAVORITES = 12
        const val MAX_WEBHOOKS = 8

        fun fromJson(o: JSONObject?): HouseSettings {
            if (o == null) return HouseSettings()
            val fav = o.optJSONArray("favorites")
            val hooks = o.optJSONArray("webhooks")
            return HouseSettings(
                homeAssistant = HomeAssistantConfig(o.optString("haUrl"), o.optString("haToken")),
                favorites = (0 until (fav?.length() ?: 0)).mapNotNull { fav?.optString(it)?.takeIf { s -> s.isNotBlank() } }.take(MAX_FAVORITES),
                webhooks = (0 until (hooks?.length() ?: 0)).mapNotNull { hooks?.optJSONObject(it)?.let(WebhookButton::fromJson) }.take(MAX_WEBHOOKS),
            )
        }
    }
}

/** Ce qu'une entité Home Assistant sait faire depuis la TV. */
enum class HaAction(val service: String) {
    TOGGLE("toggle"),
    TURN_ON("turn_on"),
    PRESS("press"),
    OPEN("open_cover"),
    CLOSE("close_cover"),
    LOCK("lock"),
    UNLOCK("unlock"),
    NONE(""),
}

/** Une entité Home Assistant (lumière, prise, scène, volet, serrure, capteur…). */
data class HaEntity(
    val id: String,
    val name: String,
    val state: String,
    val area: String = "",
    val unit: String = "",
) {
    val domain: String get() = id.substringBefore('.')

    /** Allumé, ouvert, déverrouillé… (pour la couleur de la tuile). */
    val active: Boolean get() = state in setOf("on", "open", "opening", "unlocked", "playing", "home")

    /** Action de l'appui sur OK ; NONE pour les capteurs (lecture seule). */
    val action: HaAction
        get() = when (domain) {
            "light", "switch", "fan", "input_boolean", "automation", "media_player", "humidifier" -> HaAction.TOGGLE
            "scene", "script" -> HaAction.TURN_ON
            "button", "input_button" -> HaAction.PRESS
            "cover" -> if (state == "open" || state == "opening") HaAction.CLOSE else HaAction.OPEN
            "lock" -> if (state == "locked") HaAction.UNLOCK else HaAction.LOCK
            else -> HaAction.NONE
        }

    /** Serrures, portes de garage et volets : code parental avant d'agir. */
    val risky: Boolean get() = domain == "lock" || domain == "alarm_control_panel" || (domain == "cover" && "garage" in id)

    companion object {
        /** Domaines montrés sur la TV (le reste — zones, mises à jour, appareils internes — est ignoré). */
        val DOMAINS = setOf(
            "light", "switch", "fan", "input_boolean", "automation", "media_player", "humidifier", "scene", "script",
            "button", "input_button", "cover", "lock", "climate", "sensor", "binary_sensor", "alarm_control_panel",
        )
    }
}

/** Fournisseur de l'éclairage d'ambiance. */
enum class AmbientProvider(@StringRes val labelRes: Int) {
    NONE(R.string.ambient_none),
    WLED(R.string.ambient_wled),
    HYPERION(R.string.ambient_hyperion),
}

/**
 * Éclairage d'ambiance : la couleur dominante du fond de Lumen envoyée à WLED (API JSON) ou Hyperion (JSON-RPC).
 * [brightness] de 10 à 100 % ; [offWhenLeaving] éteint (WLED) ou rend la main (Hyperion) quand Lumen passe derrière.
 */
data class AmbientSettings(
    val provider: AmbientProvider = AmbientProvider.NONE,
    val url: String = "",
    val token: String = "",
    val brightness: Int = 60,
    val offWhenLeaving: Boolean = true,
) {
    val active: Boolean get() = provider != AmbientProvider.NONE && url.isNotBlank()

    fun toJson(): JSONObject = JSONObject()
        .put("provider", provider.name).put("url", url).put("token", token).put("brightness", brightness).put("offWhenLeaving", offWhenLeaving)

    companion object {
        val BRIGHTNESS = listOf(20, 40, 60, 80, 100)

        fun fromJson(o: JSONObject?): AmbientSettings {
            if (o == null) return AmbientSettings()
            return AmbientSettings(
                provider = enumOr(o.optString("provider"), AmbientProvider.NONE),
                url = o.optString("url"),
                token = o.optString("token"),
                brightness = o.optInt("brightness", 60).coerceIn(10, 100),
                offWhenLeaving = o.optBoolean("offWhenLeaving", true),
            )
        }
    }
}

/**
 * Minuteur enfant : [endsAt] = fin du temps d'écran (0 = arrêté), [minutes] = durée choisie, [finished] = l'écran
 * « C'est fini ! » est affiché et les apps et entrées restent fermées jusqu'au code parental.
 */
data class KidsTimer(val endsAt: Long = 0L, val minutes: Int = 30, val finished: Boolean = false) {
    val running: Boolean get() = endsAt > 0L && !finished

    fun remainingMs(now: Long): Long = if (running) (endsAt - now).coerceAtLeast(0L) else 0L

    fun toJson(): JSONObject = JSONObject().put("endsAt", endsAt).put("minutes", minutes).put("finished", finished)

    companion object {
        val DURATIONS = listOf(15, 30, 45, 60, 90, 120)
        val EXTRA = listOf(5, 15, 30)

        fun fromJson(o: JSONObject?): KidsTimer {
            if (o == null) return KidsTimer()
            return KidsTimer(o.optLong("endsAt", 0L), o.optInt("minutes", 30).takeIf { it > 0 } ?: 30, o.optBoolean("finished", false))
        }
    }
}

/** Un appareil Bluetooth appairé ; [battery] en %, -1 si la TV ne la donne pas. */
data class BtDevice(val name: String, val address: String, val connected: Boolean, val battery: Int, val kind: BtKind)

enum class BtKind(@StringRes val labelRes: Int) {
    REMOTE(R.string.bt_remote),
    GAMEPAD(R.string.bt_gamepad),
    AUDIO(R.string.bt_audio),
    KEYBOARD(R.string.bt_keyboard),
    OTHER(R.string.bt_other),
}

/** Une sortie audio de la TV (HDMI ARC / eARC, Bluetooth, haut-parleurs, USB…). */
data class AudioOutput(val name: String, @StringRes val typeRes: Int)
