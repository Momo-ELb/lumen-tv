package be.lumen.tv.data.widgets

import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.model.NamedUrl
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

/** Flux RSS / Atom, taux de la BCE, prix des cryptos et agendas lus par le dépôt des widgets (réseau factice). */
@RunWith(AndroidJUnit4::class)
class WidgetSourcesTest {

    private val http = FakeHttp(FakeGallery::allRoutes)
    private val repo = WidgetsRepository(http)

    @Test
    fun flux_rss_et_atom() {
        val rss = FeedParser.parse(FakeGallery.RSS, "secours")
        assertEquals("Info du test", rss.title)
        assertEquals(listOf("Premier titre & suite", "Deuxième titre"), rss.items.map { it.title })
        assertEquals("Résumé gras", rss.items.first().summary)
        assertEquals("https://news.test/1", rss.items.first().link)
        assertEquals(1_798_452_000_000L, rss.items.first().published)
        assertEquals(1_798_444_800_000L, rss.items[1].published)

        val atom = FeedParser.parse(FakeGallery.ATOM, "secours")
        assertEquals("Atom du test", atom.title)
        val entry = atom.items.single()
        assertEquals("https://news.test/a1", entry.link)
        assertEquals("Court résumé", entry.summary)
        assertEquals(1_798_457_400_000L, entry.published)

        val noTitle = FeedParser.parse("""<rss><channel><item><title>Seul</title><pubDate>hier</pubDate></item></channel></rss>""", "Mon flux")
        assertEquals("Mon flux", noTitle.title)
        assertNull(noTitle.items.single().published)
        assertEquals(3, FeedParser.parse(FakeGallery.RSS.replace("<item><title></title>", "<item><title>x</title>"), "f").items.size)
        assertEquals(1_798_452_000_000L, FeedParser.parseDate("Mon, 28 Dec 2026 11:00:00 CET"))
    }

    @Test
    fun actualites_de_plusieurs_flux_triees_et_tolerantes() = runBlocking {
        val news = repo.news(
            listOf(
                NamedUrl("RSS", FakeGallery.RSS_URL),
                NamedUrl("", FakeGallery.ATOM_URL),
                NamedUrl("Cassé", "https://news.test/casse.xml"),
            ),
        )
        assertEquals(listOf("Titre Atom", "Premier titre & suite", "Deuxième titre"), news.map { it.title })
        assertEquals("Atom du test", news.first().source)
        assertTrue(repo.news(emptyList()).isEmpty())
        try {
            repo.news(listOf(NamedUrl("Cassé", "https://news.test/casse.xml")))
            fail("toutes les sources en erreur")
        } catch (_: WidgetSourceException) {
            // attendu
        }
    }

    @Test
    fun agendas_et_adresses() = runBlocking {
        val events = repo.agenda(listOf(NamedUrl("", "webcal://calendar.test/famille.ics")), LocalDate.now().atStartOfDay(), zone = ZoneId.of("Europe/Brussels"))
        assertTrue(events.any { it.title == "Anniversaire Yüsra" })
        assertEquals("https://calendar.test/famille.ics", http.requests.last().url)
        assertEquals("https://cal.test/a.ics", WidgetsRepository.httpUrl("webcal://cal.test/a.ics"))
        assertEquals("http://cal.test/a.ics", WidgetsRepository.httpUrl(" http://cal.test/a.ics "))
        assertEquals("https://cal.test/a.ics", WidgetsRepository.httpUrl("cal.test/a.ics"))
        assertEquals("lesoir.be", WidgetsRepository.hostOf("https://www.lesoir.be/rss"))
        assertEquals("::", WidgetsRepository.hostOf("::"))
    }

    @Test
    fun taux_de_la_bce_et_cryptos() = runBlocking {
        val (date, rates) = repo.rates(listOf("TRY", "USD", "MAD"))
        assertEquals("2026-12-24", date)
        assertEquals(listOf("TRY", "USD"), rates.map { it.currency })
        assertEquals(1.175, rates[1].rate, 1e-9)
        assertEquals("" to emptyList<Any>(), repo.rates(emptyList()))

        val cryptos = repo.cryptos(listOf("ethereum", "bitcoin", "dogecoin"))
        assertEquals(listOf("ETH", "BTC"), cryptos.map { it.symbol })
        assertEquals(-2.4, cryptos.first().change24h!!, 1e-9)
        assertTrue(http.requests.last().url.contains("ids=ethereum,bitcoin,dogecoin&vs_currencies=eur"))
        assertTrue(repo.cryptos(emptyList()).isEmpty())
        val unknown = WidgetsRepository.parseCoinGecko(JSONObject("""{"abc":{"eur":2},"x":{}}"""), listOf("abc", "x"))
        assertEquals("ABC", unknown.single().symbol)
        assertNull(unknown.single().change24h)
    }

    @Test
    fun erreurs_du_reseau() = runBlocking {
        http.routes = { HttpResponse(503, "") }
        assertFails { repo.rates(listOf("USD")) }
        http.routes = { throw IOException("hors ligne") }
        assertFails { repo.cryptos(listOf("bitcoin")) }
        http.routes = { throw IllegalArgumentException("URL") }
        assertFails { repo.rates(listOf("USD")) }
        http.routes = { HttpResponse(200, "<a/>") }
        assertFails { repo.rates(listOf("USD")) }
    }

    private suspend fun assertFails(block: suspend () -> Unit) {
        try {
            block()
            fail("erreur attendue")
        } catch (_: WidgetSourceException) {
            // attendu
        }
    }
}
