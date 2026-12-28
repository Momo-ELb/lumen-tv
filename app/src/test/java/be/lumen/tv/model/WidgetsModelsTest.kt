package be.lumen.tv.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modèles v0.8 : réglages des widgets en JSON, QR du Wi-Fi invités, sources de chaque widget. */
class WidgetsModelsTest {

    @Test
    fun reglages_des_widgets_relus_a_l_identique() {
        val w = WidgetSettings(
            cities = listOf("Bruxelles", "Istanbul", "Tétouan"),
            calendars = listOf(NamedUrl("Famille", "webcal://cal.test/a.ics")),
            feeds = WidgetSettings.FEED_PRESETS.take(2) + NamedUrl("Perso", "https://news.test/rss.xml"),
            currencies = listOf("USD", "TRY"),
            cryptos = listOf("bitcoin", "solana"),
            wifi = GuestWifi("Maison-Invités", "s3cret", WifiSecurity.WPA, hidden = true),
        )
        assertEquals(w, WidgetSettings.fromJson(w.toJson()))
        assertEquals(WidgetSettings(), WidgetSettings.fromJson(null))
        assertEquals(WidgetSettings.DEFAULT_CURRENCIES, WidgetSettings.fromJson(JSONObject()).currencies)
        assertEquals(listOf("bitcoin"), WidgetSettings.fromJson(JSONObject()).cryptos)
        // On peut tout désélectionner : une liste vide reste vide.
        assertTrue(WidgetSettings.fromJson(WidgetSettings(currencies = emptyList(), cryptos = emptyList()).toJson()).currencies.isEmpty())
    }

    @Test
    fun limites_des_listes() {
        val many = WidgetSettings(
            cities = List(5) { "Ville $it" },
            calendars = List(5) { NamedUrl("", "https://c.test/$it.ics") },
            feeds = List(9) { NamedUrl("F$it", "https://f.test/$it.xml") },
        )
        val read = WidgetSettings.fromJson(many.toJson())
        assertEquals(WidgetSettings.MAX_CITIES, read.cities.size)
        assertEquals(WidgetSettings.MAX_CALENDARS, read.calendars.size)
        assertEquals(WidgetSettings.MAX_FEEDS, read.feeds.size)
        assertEquals(6, WidgetSettings.FEED_PRESETS.size)
        assertTrue(NamedUrl.listFromJson(null).isEmpty())
    }

    @Test
    fun qr_du_wifi_invites() {
        val wifi = GuestWifi("Chez \"Momo\"; 2,4", "a:b\\c", WifiSecurity.WPA, hidden = true)
        assertEquals("WIFI:T:WPA;S:Chez \\\"Momo\\\"\\; 2\\,4;P:a\\:b\\\\c;H:true;;", wifi.qrPayload())
        assertEquals("WIFI:T:nopass;S:Café;;", GuestWifi("Café", "ignoré", WifiSecurity.OPEN).qrPayload())
        assertEquals("WIFI:T:WEP;S:x;P:;;", GuestWifi("x", security = WifiSecurity.WEP).qrPayload())
        assertFalse(GuestWifi().configured)
        assertEquals(wifi, GuestWifi.fromJson(wifi.toJson()))
        assertEquals(GuestWifi(), GuestWifi.fromJson(null))
        assertEquals(WifiSecurity.WPA, GuestWifi.fromJson(JSONObject().put("security", "WPS")).security)
    }

    @Test
    fun sources_des_widgets_presents_sur_l_accueil() {
        assertEquals(setOf(WidgetSource.RATES, WidgetSource.CRYPTO), WidgetKind.MARKETS.sources())
        assertEquals(setOf(WidgetSource.NEWS), WidgetKind.NEWS.sources())
        assertEquals(setOf(WidgetSource.AGENDA), WidgetKind.AGENDA.sources())
        assertEquals(setOf(WidgetSource.CITIES), WidgetKind.CITIES.sources())
        assertTrue(WidgetKind.CLOCK.sources().isEmpty())
        val layout = HomeLayout(
            rows = listOf(
                HomeRow("w", RowKind.WIDGETS, items = listOf(HomeItem.Widget(WidgetKind.NEWS), HomeItem.Widget(WidgetKind.CLOCK))),
                HomeRow("a", RowKind.APPS, items = listOf(HomeItem.App("x"))),
            ),
        )
        assertEquals(setOf(WidgetKind.NEWS, WidgetKind.CLOCK), layout.widgetKinds())
        assertEquals(listOf(WidgetKind.CLOCK, WidgetKind.WEATHER, WidgetKind.SYSTEM, WidgetKind.LAST_APP), WidgetKind.DEFAULT_ROW)
        assertEquals(HomeItem.Widget(WidgetKind.WIFI_QR), HomeItem.parse(HomeItem.Widget(WidgetKind.WIFI_QR).serialize()))
        WifiSecurity.entries.forEach { assertTrue(it.labelRes != 0) }
    }
}
