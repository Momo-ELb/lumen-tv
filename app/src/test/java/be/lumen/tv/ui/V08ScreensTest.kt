package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.GuestWifi
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.NamedUrl
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.WidgetSource
import be.lumen.tv.model.WifiSecurity
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Widgets v0.8 avec la vraie app : cartes de l'accueil, fenêtres de détail, écran Widgets (réseau factice). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class V08ScreensTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    /** Les widgets v0.8 en tête de l'accueil, sur deux rangées qui tiennent dans l'écran (LazyRow). */
    private val widgetRows = HomeLayout(
        rows = listOf(
            HomeRow("w1", RowKind.WIDGETS, items = listOf(WidgetKind.CITIES, WidgetKind.AGENDA, WidgetKind.NEWS, WidgetKind.MARKETS).map { HomeItem.Widget(it) }),
            HomeRow("w2", RowKind.WIDGETS, items = listOf(WidgetKind.NETWORK, WidgetKind.NOTE, WidgetKind.WIFI_QR).map { HomeItem.Widget(it) }),
        ),
    )

    private val configured: AppSettings
        get() = rich.copy(
            homeLayout = widgetRows,
            widgets = WidgetSettings(
                cities = listOf("Bruxelles", "Istanbul"),
                calendars = listOf(NamedUrl("", FakeGallery.ICS_URL)),
                feeds = listOf(NamedUrl("RSS", FakeGallery.RSS_URL), NamedUrl("Atom", FakeGallery.ATOM_URL)),
                currencies = listOf("USD", "GBP", "TRY"),
                cryptos = listOf("bitcoin", "ethereum"),
                wifi = GuestWifi("Maison-Invités", "bienvenue"),
            ),
            homeNote = HomeNote("Pizza à 19 h", "Sara", System.currentTimeMillis() + 3_600_000L),
        )

    private fun loaded(state: AppSettings) {
        driver.reset(state)
        vm.refreshWidgets(force = true)
        driver.waitFor { !vm.widgets.value.loading && vm.widgets.value.news.isNotEmpty() && vm.widgets.value.cryptos.isNotEmpty() }
    }

    @Test
    fun les_widgets_de_l_accueil() {
        loaded(configured)
        compose.onNodeWithTag(TestTags.HOME).assertExists()
        assertTrue(driver.shows("Titre Atom"))
        assertTrue(driver.shows("Maison-Invités"))
        assertTrue(driver.shows("Pizza à 19 h"))
        assertTrue(driver.shows(driver.string(R.string.widget_internet_none), substring = true))

        // OK sur un widget : la fenêtre de détail ; sur la note : l'écran du téléphone.
        driver.press(driver.string(R.string.widget_cities))
        assertEquals(WidgetKind.CITIES, vm.widgetDetail.value)
        vm.closeWidget()
        driver.press(driver.string(R.string.widget_agenda))
        assertEquals(WidgetKind.AGENDA, vm.widgetDetail.value)
        vm.closeWidget()
        driver.press(driver.string(R.string.widget_markets_date, "24/12"))
        assertEquals(WidgetKind.MARKETS, vm.widgetDetail.value)
        vm.closeWidget()
        driver.press(driver.string(R.string.widget_wifi))
        assertEquals(WidgetKind.WIFI_QR, vm.widgetDetail.value)
        vm.closeWidget()
        driver.press(driver.string(R.string.widget_note_from, "Sara"))
        assertEquals(Screen.Phone, vm.screen.value)
    }

    @Test
    fun widgets_vides_ou_sans_reseau() {
        driver.reset(rich.copy(homeLayout = widgetRows, homeNote = null, widgets = WidgetSettings(currencies = emptyList(), cryptos = emptyList())))
        compose.onNodeWithTag(TestTags.HOME).assertExists()
        assertTrue(driver.shows(driver.string(R.string.widget_cities_none)))
        assertTrue(driver.shows(driver.string(R.string.widget_agenda_none)))
        assertTrue(driver.shows(driver.string(R.string.widget_news_none)))
        assertTrue(driver.shows(driver.string(R.string.widget_wifi_none)))
        assertTrue(driver.shows(driver.string(R.string.widget_note_none)))
        // Agenda injoignable : le widget le dit.
        driver.reset(configured.copy(widgets = configured.widgets.copy(calendars = listOf(NamedUrl("", "https://news.test/casse.ics")))))
        vm.refreshWidgets(force = true)
        driver.waitFor { !vm.widgets.value.loading && WidgetSource.AGENDA in vm.widgets.value.failed }
        assertTrue(driver.shows(driver.string(R.string.widget_source_failed)))
    }

    @Test
    fun chaque_fenetre_de_detail() {
        loaded(configured)
        listOf(WidgetKind.NEWS, WidgetKind.AGENDA, WidgetKind.MARKETS, WidgetKind.CITIES, WidgetKind.WIFI_QR).forEach { kind ->
            driver.pressEverything(TestTags.WIDGET_DETAIL, configured) {
                vm.openWidget(kind)
                compose.waitForIdle()
            }
        }
        // Rien à montrer : un message.
        driver.reset(rich.copy(homeLayout = widgetRows, widgets = WidgetSettings()))
        vm.openWidget(WidgetKind.WIFI_QR)
        compose.waitForIdle()
        assertTrue(driver.shows(driver.string(R.string.widget_wifi_none)))
    }

    @Test
    fun ecran_widgets_et_chacun_de_ses_boutons() {
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        driver.press(driver.string(R.string.widgets_title))
        assertEquals(Screen.Widgets, vm.screen.value)
        compose.onNodeWithTag(TestTags.WIDGETS_SCREEN).assertExists()

        driver.pressEverything(TestTags.WIDGETS_SCREEN, configured) { vm.navigate(Screen.Widgets) }
        val open = configured.copy(widgets = configured.widgets.copy(wifi = GuestWifi("Café", security = WifiSecurity.OPEN), feeds = WidgetSettings.FEED_PRESETS))
        driver.pressEverything(TestTags.WIDGETS_SCREEN, open) { vm.navigate(Screen.Widgets) }
        driver.pressEverything(TestTags.WIDGETS_SCREEN, rich.copy(widgets = WidgetSettings())) { vm.navigate(Screen.Widgets) }
    }
}
