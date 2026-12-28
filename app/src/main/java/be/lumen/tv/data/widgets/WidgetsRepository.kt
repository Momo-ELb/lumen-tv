package be.lumen.tv.data.widgets

import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.model.CalendarEvent
import be.lumen.tv.model.CryptoPrice
import be.lumen.tv.model.FxRate
import be.lumen.tv.model.NamedUrl
import be.lumen.tv.model.NewsItem
import be.lumen.tv.model.WidgetSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Une source illisible ou injoignable (le widget l'indique, les autres continuent). */
class WidgetSourceException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Données réseau des widgets v0.8 : agendas ICS, flux RSS / Atom, taux de référence de la BCE (1 € = …),
 * prix des cryptos en euros (API publique de CoinGecko, sans clé). Aucun compte ni jeton.
 */
@Singleton
class WidgetsRepository @Inject constructor(private val http: HttpClient) {

    /** Prochains événements de tous les agendas (fenêtre de [days] jours à partir de [from]). */
    suspend fun agenda(
        calendars: List<NamedUrl>,
        from: LocalDateTime,
        days: Int = AGENDA_DAYS,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CalendarEvent> = parallel(calendars) { cal ->
        IcsParser.parse(get(httpUrl(cal.url), ICS_TYPES), from, days, zone, cal.name.ifBlank { hostOf(cal.url) }).events
    }.sortedBy { it.start }.take(MAX_EVENTS)

    /** Titres de tous les flux, les plus récents d'abord (sans date : à la fin). */
    suspend fun news(feeds: List<NamedUrl>): List<NewsItem> = parallel(feeds) { feed ->
        FeedParser.parse(get(httpUrl(feed.url), FEED_TYPES), feed.name.ifBlank { hostOf(feed.url) }).items
    }.sortedWith(compareByDescending<NewsItem> { it.published ?: Long.MIN_VALUE }).take(MAX_NEWS)

    /** Taux du jour de la BCE pour [currencies], et leur date (AAAA-MM-JJ). */
    suspend fun rates(currencies: List<String>): Pair<String, List<FxRate>> = withContext(Dispatchers.IO) {
        if (currencies.isEmpty()) return@withContext "" to emptyList()
        val (date, all) = parseEcb(get(ECB_URL, "application/xml"))
        val byCode = all.associateBy { it.currency }
        date to currencies.mapNotNull { byCode[it] }
    }

    /** Prix en euros et variation sur 24 h des cryptos [ids] (identifiants CoinGecko). */
    suspend fun cryptos(ids: List<String>): List<CryptoPrice> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val url = "$COINGECKO_URL?ids=${ids.joinToString(",")}&vs_currencies=eur&include_24hr_change=true"
        parseCoinGecko(JSONObject(get(url, "application/json")), ids)
    }

    /** Toutes les sources en même temps ; une source en erreur fait échouer l'ensemble seulement si toutes échouent. */
    private suspend fun <S, T> parallel(sources: List<S>, read: (S) -> List<T>): List<T> = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) return@withContext emptyList()
        val results = coroutineScope { sources.map { s -> async { runCatching { read(s) } } }.awaitAll() }
        if (results.all { it.isFailure }) throw WidgetSourceException("all sources failed", results.first().exceptionOrNull())
        results.flatMap { it.getOrDefault(emptyList()) }
    }

    private fun get(url: String, accept: String): String {
        val response = try {
            http.execute(HttpRequest(url, headers = mapOf("Accept" to accept, "User-Agent" to USER_AGENT)))
        } catch (e: IOException) {
            throw WidgetSourceException("network", e)
        } catch (e: IllegalArgumentException) {
            throw WidgetSourceException("bad url", e)
        }
        if (!response.ok) throw WidgetSourceException("HTTP ${response.code}")
        return response.body
    }

    companion object {
        const val ECB_URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
        const val COINGECKO_URL = "https://api.coingecko.com/api/v3/simple/price"
        const val AGENDA_DAYS = 7
        private const val MAX_EVENTS = 20
        private const val MAX_NEWS = 40
        private const val ICS_TYPES = "text/calendar, */*"
        private const val FEED_TYPES = "application/rss+xml, application/atom+xml, application/xml, text/xml, */*"
        private const val USER_AGENT = "LumenTV/0.8 (Android TV launcher)"

        /** Les adresses « webcal:// » des agendas sont du HTTPS. */
        fun httpUrl(url: String): String {
            val u = url.trim()
            return when {
                u.startsWith("webcal://", ignoreCase = true) -> "https://" + u.substring("webcal://".length)
                u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true) -> u
                else -> "https://$u"
            }
        }

        /** Nom par défaut d'une source : son domaine sans « www. ». */
        fun hostOf(url: String): String =
            runCatching { URI(httpUrl(url)).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { url }

        /** eurofxref-daily.xml : <Cube time="…"><Cube currency="USD" rate="1.17"/>… */
        internal fun parseEcb(xml: String): Pair<String, List<FxRate>> {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(xml))
            var date = ""
            val rates = ArrayList<FxRate>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Cube") {
                    parser.getAttributeValue(null, "time")?.let { date = it }
                    val currency = parser.getAttributeValue(null, "currency")
                    val rate = parser.getAttributeValue(null, "rate")?.toDoubleOrNull()
                    if (currency != null && rate != null) rates += FxRate(currency, rate)
                }
                event = parser.next()
            }
            if (rates.isEmpty()) throw WidgetSourceException("no rate")
            return date to rates
        }

        /** {"bitcoin":{"eur":91240,"eur_24h_change":1.8}} → prix dans l'ordre de [ids]. */
        internal fun parseCoinGecko(o: JSONObject, ids: List<String>): List<CryptoPrice> = ids.mapNotNull { id ->
            val p = o.optJSONObject(id) ?: return@mapNotNull null
            if (!p.has("eur")) return@mapNotNull null
            val symbol = WidgetSettings.CRYPTOS.firstOrNull { it.id == id }?.symbol ?: id.uppercase()
            CryptoPrice(id, symbol, p.optDouble("eur"), p.optDouble("eur_24h_change").takeIf { !it.isNaN() })
        }
    }
}
