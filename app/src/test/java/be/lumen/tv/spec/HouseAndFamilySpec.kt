package be.lumen.tv.spec

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.MainViewModel
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.device.BraviaCommand
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.ownedViewModel
import be.lumen.tv.ui.BraviaStatus
import be.lumen.tv.ui.HouseFilter
import be.lumen.tv.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * Spécification v0.9 — Étant donné Home Assistant, des webhooks, un éclairage d'ambiance, le contrôle IP de la TV
 * et le minuteur enfant, quand on les utilise depuis Lumen, alors les commandes partent sur le réseau local, les
 * commandes à risque demandent le code parental, et « C'est fini ! » ferme apps et entrées jusqu'au code.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class HouseAndFamilySpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var vm: MainViewModel
    private val http: FakeHttp = FakeGallery.http()
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        FakeTvProvider.install(app)
        settings = SettingsRepository(app)
        runBlocking {
            settings.update {
                AppSettings(weatherCity = "", wallpaper = WallpaperChoice.None, house = HouseSettings(homeAssistant = FakeGallery.HA))
            }
        }
        val wallpapers = WallpaperRepository(app)
        vm = ownedViewModel(store) {
            MainViewModel(
                app, settings, InputsRepository(app), AppsRepository(app), wallpapers, Fixtures.weather,
                DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app),
                WallpaperColorsRepository(app), FakeGallery.gallery(wallpapers, http), FakeGallery.pexels(http), FakeGallery.servers(http),
                FakeGallery.widgets(http), FakeGallery.house(http), FakeGallery.devices(app, http), FakeGallery.timerAlarm(app),
            )
        }
        waitFor { vm.apps.value.size == Fixtures.apps.size }
        waitFor { vm.house.value.entities.isNotEmpty() }
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun waitSettings(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    private fun waitFor(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

    private fun tape(code: String) = code.forEach { vm.pinDigit(it.digitToInt()) }

    private fun setPin(code: String = "1234") {
        runBlocking { settings.update { it.copy(kidsPin = code) } }
        waitSettings { it.kidsPin == code }
    }

    private fun services() = http.requests.filter { it.url.contains("/api/services/") }.map { it.url.substringAfter("/api/services/") }

    private fun entity(id: String) = vm.house.value.entities.first { it.id == id }

    @Test
    fun les_entites_arrivent_par_piece_et_ok_les_commande() {
        val state = vm.house.value
        assertEquals(listOf("Chambre des enfants", "Cuisine", "Salon"), state.areas)
        assertEquals(3, HouseFilter.Area("Salon").select(state.entities, emptyList()).size)
        assertTrue(HouseFilter.NoArea.select(state.entities, emptyList()).all { it.area.isBlank() })
        assertEquals(state.entities, HouseFilter.All.select(state.entities, emptyList()))

        vm.runEntity(entity("light.salon"))
        waitFor { services().contains("light/toggle") }
        // Un capteur ne se commande pas.
        vm.runEntity(entity("sensor.humidite_chambre"))
        assertEquals(listOf("light/toggle"), services())
        assertEquals("light.salon", vm.house.value.busy)
    }

    @Test
    fun serrure_et_garage_demandent_le_code_parental() {
        // Sans code défini, il faut d'abord en créer un.
        vm.runEntity(entity("lock.entree"))
        assertNotNull(vm.pin.value)
        tape("1234")
        tape("1234")
        waitFor { services().contains("lock/unlock") }
        waitSettings { it.kidsPin == "1234" }

        vm.runEntity(entity("cover.porte_garage"))
        tape("0000")
        assertNotNull(vm.pin.value?.error)
        assertFalse(services().contains("cover/open_cover"))
        tape("1234")
        waitFor { services().contains("cover/open_cover") }
    }

    @Test
    fun en_mode_enfants_toute_commande_demande_le_code() {
        runBlocking { settings.update { it.copy(kidsMode = true, kidsPin = "1234") } }
        waitSettings { it.kidsMode }
        vm.runEntity(entity("light.cuisine"))
        assertNotNull(vm.pin.value)
        vm.cancelPin()
        assertTrue(services().isEmpty())
    }

    @Test
    fun favoris_du_widget_maison() {
        vm.toggleHouseFavorite(entity("light.salon"))
        vm.toggleHouseFavorite(entity("scene.cinema"))
        waitSettings { it.house.favorites == listOf("light.salon", "scene.cinema") }
        assertEquals(listOf("Lampe du salon", "Scène Cinéma"), vm.house.value.favorites(vm.settings.value.house.favorites).map { it.name })
        vm.toggleHouseFavorite(entity("light.salon"))
        waitSettings { it.house.favorites == listOf("scene.cinema") }

        // Le widget Maison ouvre ses favoris en grand ; le minuteur ouvre son écran.
        vm.openWidget(WidgetKind.HOUSE)
        assertEquals(WidgetKind.HOUSE, vm.widgetDetail.value)
        vm.closeWidget()
        vm.openWidget(WidgetKind.TIMER)
        assertEquals(Screen.Timer, vm.screen.value)
    }

    @Test
    fun jeton_refuse_et_serveur_modifie() {
        vm.editHaToken()
        vm.saveField("mauvais")
        waitFor { vm.house.value.error == ServerError.AUTH }
        vm.editHaToken()
        vm.saveField(FakeGallery.HA_TOKEN)
        waitFor { vm.house.value.error == null && vm.house.value.entities.isNotEmpty() }
        vm.editHaUrl()
        vm.saveField("")
        waitFor { vm.house.value.entities.isEmpty() }
    }

    @Test
    fun webhooks_ajout_reglages_envoi() {
        vm.addWebhook()
        vm.saveField(FakeGallery.HOOK_OK)
        val hook = waitSettings { it.house.webhooks.size == 1 }.house.webhooks.single()
        assertEquals("hooks.test", hook.name)
        vm.renameWebhook(hook.id)
        vm.saveField("Sonnette")
        vm.toggleWebhookMethod(hook.id)
        waitSettings { s -> s.house.webhooks.single().let { it.name == "Sonnette" && it.method == WebhookMethod.GET } }
        vm.toggleWebhookMethod(hook.id)
        vm.editWebhookBody(hook.id)
        vm.saveField("""{"ding":true}""")
        waitSettings { s -> s.house.webhooks.single().let { it.method == WebhookMethod.POST && it.body.isNotBlank() } }

        vm.fireWebhook(hook.id)
        waitFor { http.requests.any { it.url == FakeGallery.HOOK_OK } }
        assertTrue(JSONObject(http.requests.last { it.url == FakeGallery.HOOK_OK }.body!!).getBoolean("ding"))

        // Protégé : code demandé (création), et retirer la protection le redemande.
        vm.toggleWebhookProtected(hook.id)
        waitSettings { it.house.webhooks.single().protected }
        val before = http.requests.size
        vm.fireWebhook(hook.id)
        assertNotNull(vm.pin.value)
        tape("4321")
        tape("4321")
        waitFor { http.requests.size > before }
        waitSettings { it.kidsPin == "4321" }
        vm.toggleWebhookProtected(hook.id)
        assertNotNull(vm.pin.value)
        tape("4321")
        waitSettings { !it.house.webhooks.single().protected }

        vm.editWebhookUrl(hook.id)
        vm.saveField(FakeGallery.HOOK_DOWN)
        waitSettings { it.house.webhooks.single().url == FakeGallery.HOOK_DOWN }
        vm.fireWebhook(hook.id)
        waitFor { http.requests.any { it.url == FakeGallery.HOOK_DOWN } }
        vm.removeWebhook(hook.id)
        waitSettings { it.house.webhooks.isEmpty() }
    }

    @Test
    fun au_plus_huit_webhooks_et_douze_favoris() {
        runBlocking {
            settings.update { s ->
                s.copy(
                    house = s.house.copy(
                        webhooks = (1..HouseSettings.MAX_WEBHOOKS).map { WebhookButton("h$it", "H$it", "http://h.test/$it") },
                        favorites = (1..HouseSettings.MAX_FAVORITES).map { "light.l$it" },
                    ),
                )
            }
        }
        waitSettings { it.house.webhooks.size == HouseSettings.MAX_WEBHOOKS }
        vm.addWebhook()
        vm.saveField("http://h.test/plus")
        vm.toggleHouseFavorite(entity("light.salon"))
        RealTime.sleep(200)
        assertEquals(HouseSettings.MAX_WEBHOOKS, vm.settings.value.house.webhooks.size)
        assertFalse("light.salon" in vm.settings.value.house.favorites)
    }

    @Test
    fun ambiance_suit_lumen_au_premier_plan() {
        vm.setAmbientProvider(AmbientProvider.WLED)
        vm.editAmbientUrl()
        vm.saveField(FakeGallery.WLED_URL)
        vm.setAmbientBrightness(40)
        waitSettings { it.ambient.active && it.ambient.brightness == 40 }
        // Pas encore affiché : rien n'est envoyé.
        assertTrue(http.requests.none { it.url.contains("wled") })
        vm.setForeground(true)
        waitFor { http.requests.any { it.url.contains("wled") } }
        assertTrue(JSONObject(http.requests.last { it.url.contains("wled") }.body!!).getBoolean("on"))
        vm.setForeground(false)
        waitFor { !JSONObject(http.requests.last { it.url.contains("wled") }.body!!).getBoolean("on") }
        vm.testAmbient()
        waitFor { vm.message.value != null }

        // Hyperion sans jeton : accès refusé ; avec le jeton : couleur envoyée.
        vm.setAmbientProvider(AmbientProvider.HYPERION)
        vm.editAmbientUrl()
        vm.saveField(FakeGallery.HYPERION_URL)
        waitSettings { it.ambient.url == FakeGallery.HYPERION_URL }
        vm.consumeMessage()
        vm.testAmbient()
        waitFor { vm.message.value != null }
        vm.editAmbientToken()
        vm.saveField("hyp-token")
        vm.setAmbientOffWhenLeaving(false)
        waitSettings { it.ambient.token == "hyp-token" && !it.ambient.offWhenLeaving }
        vm.consumeMessage()
        vm.testAmbient()
        waitFor { vm.message.value != null }

        vm.setAmbientProvider(AmbientProvider.NONE)
        waitSettings { !it.ambient.active }
        vm.consumeMessage()
        vm.testAmbient()
        assertNotNull(vm.message.value)
    }

    @Test
    fun controle_ip_de_la_tv() {
        vm.tvCommand(BraviaCommand.STANDBY)
        assertNotNull("sans clé : message", vm.message.value)
        vm.testBravia()
        vm.editBraviaPsk()
        vm.saveField("0000")
        waitFor { vm.devices.value.bravia == BraviaStatus.AUTH }
        vm.editBraviaPsk()
        vm.saveField(FakeGallery.BRAVIA_PSK)
        waitFor { vm.devices.value.bravia == BraviaStatus.OK }
        assertEquals("KD-55AG9", vm.devices.value.braviaModel)
        waitSettings { it.braviaPsk == FakeGallery.BRAVIA_PSK }
        vm.tvCommand(BraviaCommand.STANDBY)
        waitFor { http.requests.any { it.body?.contains("setPowerStatus") == true } }
        http.routes = { throw java.io.IOException("TV hors réseau") }
        vm.testBravia()
        waitFor { vm.devices.value.bravia == BraviaStatus.UNREACHABLE }
        vm.consumeMessage()
        vm.tvCommand(BraviaCommand.PICTURE_OFF)
        waitFor { vm.message.value != null }

        vm.refreshDevices()
        waitFor { true }
        vm.openBluetoothSettings()
        vm.openSoundSettings()
    }

    @Test
    fun minuteur_c_est_fini_puis_temps_en_plus_avec_le_code() {
        vm.startTimer(30)
        // Pas encore de code : on le crée.
        tape("1234")
        tape("1234")
        val started = waitSettings { it.kidsTimer.running && it.kidsPin == "1234" }.kidsTimer
        assertEquals(30, started.minutes)
        val alarms = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        assertNotNull(alarms.nextScheduledAlarm)

        // Le temps passe : « C'est fini ! ».
        runBlocking { settings.update { it.copy(kidsTimer = started.copy(endsAt = System.currentTimeMillis() - 1_000)) } }
        waitSettings { it.kidsTimer.finished }
        assertTrue(vm.timerFinished)
        assertTrue(vm.hasOverlay)
        assertTrue("Retour ne ferme pas l'écran", vm.back())
        assertEquals(Screen.Home, vm.screen.value)
        vm.navigate(Screen.Settings)
        assertEquals(Screen.Home, vm.screen.value)
        vm.consumeMessage()
        vm.launchPackage(Fixtures.NETFLIX)
        assertNotNull(vm.message.value)
        assertNull(shadowOf(app).nextStartedActivity)
        vm.inputs.value.firstOrNull()?.let { vm.switchTo(it) }

        // Temps en plus : code parental, puis 15 minutes.
        vm.extendTimer(15)
        tape("1234")
        val extended = waitSettings { it.kidsTimer.running }.kidsTimer
        assertTrue(extended.remainingMs(System.currentTimeMillis()) > 14 * 60_000L)

        // Arrêter : code parental.
        vm.stopTimer()
        tape("1234")
        waitSettings { !it.kidsTimer.running && !it.kidsTimer.finished }
    }

    @Test
    fun l_alarme_ouvre_lumen_sur_c_est_fini() {
        runBlocking { settings.update { it.copy(kidsTimer = KidsTimer(endsAt = System.currentTimeMillis() + 500, minutes = 5)) } }
        waitSettings { it.kidsTimer.running }
        vm.openFromIntent(MainActivity.OPEN_TIMER_DONE)
        waitSettings { it.kidsTimer.finished }
        assertEquals(Screen.Home, vm.screen.value)
    }
}
