package be.lumen.tv.spec

import android.app.Application
import android.content.Intent
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainViewModel
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.data.widgets.WidgetsRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.NamedUrl
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.WidgetSource
import be.lumen.tv.model.WifiSecurity
import be.lumen.tv.model.widgetKinds
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.ownedViewModel
import be.lumen.tv.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * Spécification v0.8 — Étant donné des widgets sur l'accueil et leurs sources (villes, agenda, flux, BCE, crypto),
 * quand l'accueil s'actualise, alors chaque widget reçoit ses données ; une source en panne n'efface pas les autres ;
 * les réglages (villes, agendas, flux, devises, Wi-Fi) se modifient à la télécommande ou depuis le téléphone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WidgetsSpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var vm: MainViewModel
    private val http: FakeHttp = FakeGallery.http()
    private val store = ViewModelStore()

    private val allWidgets = HomeLayout(rows = listOf(HomeRow("w", RowKind.WIDGETS, items = WidgetKind.entries.map { HomeItem.Widget(it) })))
    private val configured = WidgetSettings(
        cities = listOf("Bruxelles", "Istanbul"),
        calendars = listOf(NamedUrl("", FakeGallery.ICS_URL)),
        feeds = listOf(NamedUrl("RSS", FakeGallery.RSS_URL), NamedUrl("Atom", FakeGallery.ATOM_URL)),
        currencies = listOf("USD", "TRY"),
        cryptos = listOf("bitcoin", "ethereum"),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        FakeTvProvider.install(app)
        settings = SettingsRepository(app)
        runBlocking { settings.update { AppSettings(weatherCity = "", homeLayout = allWidgets, widgets = configured) } }
        val wallpapers = WallpaperRepository(app)
        vm = ownedViewModel(store) {
            MainViewModel(
                app, settings, InputsRepository(app), AppsRepository(app), wallpapers, Fixtures.weather,
                DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app),
                WallpaperColorsRepository(app), FakeGallery.gallery(wallpapers, http), FakeGallery.pexels(http), FakeGallery.servers(http),
                WidgetsRepository(http), FakeGallery.house(http), FakeGallery.devices(app, http), FakeGallery.timerAlarm(app),
            )
        }
        waitSettings { it.widgets == configured }
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun waitSettings(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    private fun waitFor(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

    private fun refreshed(): Long {
        val before = vm.widgets.value.updatedAt
        vm.refreshWidgets(force = true)
        waitFor { vm.widgets.value.updatedAt != before && !vm.widgets.value.loading }
        return vm.widgets.value.updatedAt
    }

    @Test
    fun chaque_widget_recoit_ses_donnees() {
        refreshed()
        val w = vm.widgets.value
        assertEquals(2, w.cities.size)
        assertTrue(w.events.any { it.title == "Anniversaire Yüsra" })
        assertEquals(listOf("Titre Atom", "Premier titre & suite", "Deuxième titre"), w.news.map { it.title })
        assertEquals(listOf("USD", "TRY"), w.rates.map { it.currency })
        assertEquals("2026-12-24", w.ratesDate)
        assertEquals(listOf("BTC", "ETH"), w.cryptos.map { it.symbol })
        assertTrue(w.failed.isEmpty())

        // Moins de 25 minutes après : pas de nouvelle lecture.
        val requests = http.requests.size
        vm.refreshWidgets(force = false)
        assertEquals(requests, http.requests.size)
    }

    @Test
    fun une_source_en_panne_garde_ses_dernieres_donnees() {
        refreshed()
        http.routes = { r -> if (r.url == WidgetsRepository.ECB_URL) HttpResponse(503, "") else FakeGallery.allRoutes(r) }
        refreshed()
        val w = vm.widgets.value
        assertEquals(setOf(WidgetSource.RATES), w.failed)
        assertEquals("les taux d'avant restent affichés", listOf("USD", "TRY"), w.rates.map { it.currency })
        assertEquals(3, w.news.size)
    }

    @Test
    fun sans_widget_reseau_rien_n_est_lu_sauf_dans_l_ecran_widgets() {
        val clockOnly = HomeLayout(rows = listOf(HomeRow("w", RowKind.WIDGETS, items = listOf(HomeItem.Widget(WidgetKind.CLOCK)))))
        runBlocking { settings.update { it.copy(homeLayout = clockOnly) } }
        waitSettings { it.homeLayout.widgetKinds() == setOf(WidgetKind.CLOCK) }
        http.requests.clear()
        vm.refreshWidgets(force = true)
        assertTrue(http.requests.isEmpty())
        vm.navigate(Screen.Widgets)
        refreshed()
        assertTrue(http.requests.any { it.url == WidgetsRepository.ECB_URL })
    }

    @Test
    fun villes_agendas_et_flux_se_reglent() {
        vm.editCity(0)
        vm.saveField("Gand")
        waitSettings { it.widgets.cities.first() == "Gand" }
        vm.editCity(2)
        vm.saveField("Rome")
        waitSettings { it.widgets.cities == listOf("Gand", "Istanbul", "Rome") }
        vm.editCity(1)
        vm.saveField("")
        waitSettings { it.widgets.cities == listOf("Gand", "Rome") }
        vm.editCity(2)
        vm.saveField("")
        assertEquals(listOf("Gand", "Rome"), vm.settings.value.widgets.cities)

        vm.addCalendar()
        vm.saveField("webcal://cal.test/b.ics")
        waitSettings { it.widgets.calendars.size == 2 }
        vm.addCalendar()
        vm.saveField(FakeGallery.ICS_URL)
        vm.addCalendar()
        vm.saveField("")
        vm.removeCalendar(FakeGallery.ICS_URL)
        waitSettings { it.widgets.calendars.map { c -> c.url } == listOf("webcal://cal.test/b.ics") }

        WidgetSettings.FEED_PRESETS.forEach { vm.toggleFeed(it) }
        waitSettings { it.widgets.feeds.size == WidgetSettings.MAX_FEEDS }
        vm.addFeed()
        vm.saveField("https://news.test/septieme.xml")
        waitFor { vm.message.value != null }
        vm.toggleFeed(NamedUrl("RSS", FakeGallery.RSS_URL))
        vm.toggleFeed(WidgetSettings.FEED_PRESETS.first())
        waitSettings { it.widgets.feeds.size == WidgetSettings.MAX_FEEDS - 2 }
        vm.addFeed()
        vm.saveField("https://www.example.be/rss")
        val feeds = waitSettings { s -> s.widgets.feeds.any { it.url == "https://www.example.be/rss" } }.widgets.feeds
        assertEquals("example.be", feeds.last().name)
        vm.addFeed()
        vm.saveField("  ")
    }

    @Test
    fun devises_cryptos_et_wifi_invites() {
        vm.toggleCurrency("USD")
        vm.toggleCurrency("JPY")
        waitSettings { it.widgets.currencies == listOf("TRY", "JPY") }
        vm.toggleCrypto("bitcoin")
        vm.toggleCrypto("solana")
        waitSettings { it.widgets.cryptos == listOf("ethereum", "solana") }

        vm.editWifiSsid()
        vm.saveField("Maison-Invités")
        waitSettings { it.widgets.wifi.ssid == "Maison-Invités" }
        vm.editWifiPassword()
        assertTrue(vm.field.value!!.secret)
        vm.saveField("bienvenue")
        waitSettings { it.widgets.wifi.password == "bienvenue" }
        vm.setWifi(vm.settings.value.widgets.wifi.copy(security = WifiSecurity.OPEN, hidden = true))
        val wifi = waitSettings { it.widgets.wifi.security == WifiSecurity.OPEN }.widgets.wifi
        assertEquals("WIFI:T:nopass;S:Maison-Invités;H:true;;", wifi.qrPayload())
    }

    @Test
    fun un_widget_s_ouvre_en_grand_et_se_ferme() {
        vm.openWidget(WidgetKind.NEWS)
        assertEquals(WidgetKind.NEWS, vm.widgetDetail.value)
        assertTrue(vm.hasOverlay)
        assertTrue(vm.back())
        assertNull(vm.widgetDetail.value)
        vm.openWidget(WidgetKind.WIFI_QR)
        vm.goHome()
        assertNull(vm.widgetDetail.value)
        vm.openWidget(WidgetKind.AGENDA)
        vm.closeWidget()
        assertFalse(vm.hasOverlay)

        vm.openLink("https://news.test/1")
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started?.action)
        assertEquals("https://news.test/1", started?.dataString)
    }
}
