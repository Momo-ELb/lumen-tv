package be.lumen.tv.model

import androidx.annotation.StringRes
import be.lumen.tv.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

// ---- v0.8 : widgets (villes, agendas, flux, marchés, Wi-Fi invités) ---------------------------

/** Une adresse nommée : agenda ICS ou flux d'actualités. */
data class NamedUrl(val name: String, val url: String) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("url", url)

    companion object {
        fun listToJson(list: List<NamedUrl>): JSONArray = JSONArray().apply { list.forEach { put(it.toJson()) } }

        fun listFromJson(arr: JSONArray?): List<NamedUrl> =
            (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                val o = arr?.optJSONObject(i) ?: return@mapNotNull null
                o.optString("url").takeIf { it.isNotBlank() }?.let { NamedUrl(o.optString("name"), it) }
            }
    }
}

/** Sécurité du réseau Wi-Fi invités (code utilisé dans le QR « WIFI: »). */
enum class WifiSecurity(@StringRes val labelRes: Int, val code: String) {
    WPA(R.string.wifi_wpa, "WPA"),
    WEP(R.string.wifi_wep, "WEP"),
    OPEN(R.string.wifi_open, "nopass"),
}

/** Wi-Fi invités : le QR code que les téléphones scannent pour se connecter. */
data class GuestWifi(
    val ssid: String = "",
    val password: String = "",
    val security: WifiSecurity = WifiSecurity.WPA,
    val hidden: Boolean = false,
) {
    val configured: Boolean get() = ssid.isNotBlank()

    /** Format reconnu par les appareils photo Android et iOS : WIFI:T:WPA;S:nom;P:mot de passe;H:true;; */
    fun qrPayload(): String = buildString {
        append("WIFI:T:").append(security.code).append(';')
        append("S:").append(escape(ssid)).append(';')
        if (security != WifiSecurity.OPEN) append("P:").append(escape(password)).append(';')
        if (hidden) append("H:true;")
        append(';')
    }

    fun toJson(): JSONObject = JSONObject()
        .put("ssid", ssid)
        .put("password", password)
        .put("security", security.name)
        .put("hidden", hidden)

    companion object {
        fun escape(s: String): String = s.fold(StringBuilder()) { b, c ->
            if (c in "\\;,:\"") b.append('\\')
            b.append(c)
        }.toString()

        fun fromJson(o: JSONObject?): GuestWifi {
            if (o == null) return GuestWifi()
            return GuestWifi(
                ssid = o.optString("ssid"),
                password = o.optString("password"),
                security = enumOr(o.optString("security"), WifiSecurity.WPA),
                hidden = o.optBoolean("hidden", false),
            )
        }
    }
}

/** Une crypto proposée : identifiant CoinGecko, nom et symbole. */
data class CryptoCoin(val id: String, val name: String, val symbol: String)

/**
 * Réglages des widgets : 3 villes au plus pour la météo, 3 agendas ICS, 6 flux RSS / Atom,
 * devises (taux de référence de la BCE, base 1 €), cryptos (prix en € via CoinGecko), Wi-Fi invités.
 */
data class WidgetSettings(
    val cities: List<String> = emptyList(),
    val calendars: List<NamedUrl> = emptyList(),
    val feeds: List<NamedUrl> = emptyList(),
    val currencies: List<String> = DEFAULT_CURRENCIES,
    val cryptos: List<String> = listOf("bitcoin"),
    val wifi: GuestWifi = GuestWifi(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("cities", JSONArray(cities))
        .put("calendars", NamedUrl.listToJson(calendars))
        .put("feeds", NamedUrl.listToJson(feeds))
        .put("currencies", JSONArray(currencies))
        .put("cryptos", JSONArray(cryptos))
        .put("wifi", wifi.toJson())

    companion object {
        const val MAX_CITIES = 3
        const val MAX_CALENDARS = 3
        const val MAX_FEEDS = 6

        val DEFAULT_CURRENCIES = listOf("USD", "GBP", "CHF", "TRY")

        /** Devises publiées chaque jour par la BCE (sélection). */
        val CURRENCIES = listOf("USD", "GBP", "CHF", "TRY", "JPY", "CAD", "AUD", "CNY", "PLN", "CZK", "HUF", "SEK", "NOK", "DKK", "RON")

        val CRYPTOS = listOf(
            CryptoCoin("bitcoin", "Bitcoin", "BTC"),
            CryptoCoin("ethereum", "Ethereum", "ETH"),
            CryptoCoin("solana", "Solana", "SOL"),
            CryptoCoin("ripple", "XRP", "XRP"),
            CryptoCoin("cardano", "Cardano", "ADA"),
        )

        /** Flux proposés en un appui (on peut aussi ajouter n'importe quel flux RSS ou Atom). */
        val FEED_PRESETS = listOf(
            NamedUrl("RTBF Info", "https://rss.rtbf.be/article/rss/highlight_rtbf_info.xml"),
            NamedUrl("VRT NWS", "https://www.vrt.be/vrtnws/nl.rss.headlines.xml"),
            NamedUrl("L'Echo", "https://www.lecho.be/rss/top_stories.xml"),
            NamedUrl("BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
            NamedUrl("The Guardian", "https://www.theguardian.com/world/rss"),
            NamedUrl("Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml"),
        )

        private fun strings(arr: JSONArray?): List<String> =
            (0 until (arr?.length() ?: 0)).mapNotNull { arr?.optString(it)?.takeIf { s -> s.isNotBlank() } }

        fun fromJson(o: JSONObject?): WidgetSettings {
            if (o == null) return WidgetSettings()
            return WidgetSettings(
                cities = strings(o.optJSONArray("cities")).take(MAX_CITIES),
                calendars = NamedUrl.listFromJson(o.optJSONArray("calendars")).take(MAX_CALENDARS),
                feeds = NamedUrl.listFromJson(o.optJSONArray("feeds")).take(MAX_FEEDS),
                currencies = if (o.has("currencies")) strings(o.optJSONArray("currencies")) else DEFAULT_CURRENCIES,
                cryptos = if (o.has("cryptos")) strings(o.optJSONArray("cryptos")) else listOf("bitcoin"),
                wifi = GuestWifi.fromJson(o.optJSONObject("wifi")),
            )
        }
    }
}

/** Un événement d'agenda (une occurrence, déjà dans le fuseau de la TV). */
data class CalendarEvent(
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime?,
    val allDay: Boolean,
    val location: String = "",
    val calendar: String = "",
)

/** Un titre d'actualité. [published] en millisecondes depuis 1970, null si le flux ne le donne pas. */
data class NewsItem(val title: String, val link: String, val summary: String, val published: Long?, val source: String)

/** Taux de référence de la BCE : 1 € = [rate] [currency]. */
data class FxRate(val currency: String, val rate: Double)

/** Prix d'une crypto en euros et variation sur 24 h (en %). */
data class CryptoPrice(val id: String, val symbol: String, val eur: Double, val change24h: Double?)

/** Sources des widgets rafraîchies par le réseau. */
enum class WidgetSource { CITIES, AGENDA, NEWS, RATES, CRYPTO }

/** Données des widgets ; [failed] = sources dont la dernière lecture a échoué. */
data class WidgetsState(
    val cities: List<Weather> = emptyList(),
    val events: List<CalendarEvent> = emptyList(),
    val news: List<NewsItem> = emptyList(),
    val rates: List<FxRate> = emptyList(),
    val ratesDate: String = "",
    val cryptos: List<CryptoPrice> = emptyList(),
    val failed: Set<WidgetSource> = emptySet(),
    val loading: Boolean = false,
    val updatedAt: Long = 0L,
)

/** Sources dont dépend chaque widget (rien pour l'horloge, le système, le réseau, la note, le Wi-Fi). */
fun WidgetKind.sources(): Set<WidgetSource> = when (this) {
    WidgetKind.CITIES -> setOf(WidgetSource.CITIES)
    WidgetKind.AGENDA -> setOf(WidgetSource.AGENDA)
    WidgetKind.NEWS -> setOf(WidgetSource.NEWS)
    WidgetKind.MARKETS -> setOf(WidgetSource.RATES, WidgetSource.CRYPTO)
    else -> emptySet()
}

/** Widgets présents sur l'accueil (toutes rangées confondues). */
fun HomeLayout.widgetKinds(): Set<WidgetKind> =
    rows.flatMap { row -> row.items.mapNotNull { (it as? HomeItem.Widget)?.kind } }.toSet()
