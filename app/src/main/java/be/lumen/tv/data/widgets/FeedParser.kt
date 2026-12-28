package be.lumen.tv.data.widgets

import androidx.core.text.HtmlCompat
import be.lumen.tv.model.NewsItem
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lecture d'un flux d'actualités RSS 2.0, RSS 1.0 (RDF) ou Atom : titre du flux, puis titre, lien, résumé (sans
 * HTML) et date de chaque article. Seul le premier titre d'un article compte (les flux vidéo ajoutent media:title).
 */
object FeedParser {

    data class Feed(val title: String, val items: List<NewsItem>)

    private class Draft {
        var title: String? = null
        var link: String? = null
        var summary: String? = null
        var date: String? = null
    }

    fun parse(xml: String, fallbackName: String, max: Int = MAX_ITEMS): Feed {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(StringReader(xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t')))
        var feedTitle: String? = null
        val drafts = ArrayList<Draft>()
        var item: Draft? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    when {
                        name == "item" || name == "entry" -> item = Draft()
                        item != null -> readItemField(parser, name, item)
                        // Titre du flux : <channel><title> (RSS) ou <feed><title> (Atom), pas celui d'une image.
                        name == "title" && feedTitle == null && parser.depth <= 3 -> feedTitle = text(parser)
                        else -> Unit
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" || parser.name == "entry") {
                        item?.let { drafts += it }
                        item = null
                    }
                }
                else -> Unit
            }
            event = parser.next()
        }
        val source = clean(feedTitle.orEmpty()).ifBlank { fallbackName }
        val items = drafts.mapNotNull { d ->
            val title = clean(d.title.orEmpty())
            if (title.isBlank()) return@mapNotNull null
            NewsItem(
                title = title,
                link = d.link.orEmpty().trim(),
                summary = clean(d.summary.orEmpty()).take(MAX_SUMMARY),
                published = d.date?.let(::parseDate),
                source = source,
            )
        }.take(max)
        return Feed(source, items)
    }

    private fun readItemField(parser: XmlPullParser, name: String, item: Draft) {
        when (name) {
            "title" -> if (item.title == null) item.title = text(parser)
            "link" -> {
                val href = parser.getAttributeValue(null, "href")
                val rel = parser.getAttributeValue(null, "rel")
                when {
                    href != null && (rel == null || rel == "alternate") && item.link == null -> item.link = href
                    href == null && item.link == null -> item.link = text(parser)
                    else -> Unit
                }
            }
            "description", "summary" -> if (item.summary == null) item.summary = text(parser)
            "content" -> if (item.summary == null && parser.namespace == ATOM) item.summary = text(parser)
            "pubDate", "published", "updated", "date" -> if (item.date == null) item.date = text(parser)
            else -> Unit
        }
    }

    /** Texte d'un élément (CDATA compris) ; avance jusqu'à sa fin. */
    private fun text(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var level = 1
        while (level > 0) {
            when (parser.nextToken()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> sb.append(parser.text)
                XmlPullParser.START_TAG -> level++
                XmlPullParser.END_TAG -> level--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
                else -> Unit
            }
        }
        return sb.toString()
    }

    /** Sans balises ni entités HTML, espaces regroupées. */
    internal fun clean(s: String): String =
        HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            .replace('\uFFFC', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    private val RFC_822_LOOSE = DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm[:ss] zzz", Locale.ENGLISH)

    /** Dates RSS (RFC 822 / 1123) ou Atom (ISO 8601), en millisecondes ; null si illisible. */
    internal fun parseDate(raw: String): Long? {
        val s = raw.trim()
        return runCatching { ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { ZonedDateTime.parse(s, RFC_822_LOOSE).toInstant().toEpochMilli() }
            .getOrNull()
    }

    private const val ATOM = "http://www.w3.org/2005/Atom"
    private const val MAX_ITEMS = 15
    private const val MAX_SUMMARY = 400
}
