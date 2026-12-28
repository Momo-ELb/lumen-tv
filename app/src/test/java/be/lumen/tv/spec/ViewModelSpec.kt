package be.lumen.tv.spec

import android.app.Application
import android.net.Uri
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.MainViewModel
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import be.lumen.tv.remap.KeyRemapBridge
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.ownedViewModel
import androidx.lifecycle.ViewModelStore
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Spécification — ce que fait le ViewModel sans passer par l'écran : photos envoyées depuis le téléphone,
 * image de tuile importée, météo, apprentissage d'une touche, ouverture par intent, rotation du fond.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ViewModelSpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var wallpapers: WallpaperRepository
    private lateinit var vm: MainViewModel
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        settings = SettingsRepository(app)
        wallpapers = WallpaperRepository(app)
        runBlocking { settings.update { AppSettings(weatherCity = "") } }
        vm = newViewModel()
    }

    private fun newViewModel(): MainViewModel {
        store.clear()
        return ownedViewModel(store) {
            MainViewModel(app, settings, InputsRepository(app), AppsRepository(app), wallpapers, Fixtures.weather, DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app), WallpaperColorsRepository(app),
                FakeGallery.gallery(wallpapers), FakeGallery.pexels(), FakeGallery.servers(), FakeGallery.widgets(), FakeGallery.house(), FakeGallery.devices(app), FakeGallery.timerAlarm(app))
        }
    }

    @After
    fun tearDown() {
        vm.stopUploadServer()
        vm.stopLearning()
        KeyRemapBridge.connected.value = false
        store.clear()
        Dispatchers.resetMain()
    }

    private fun waitSettings(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    private fun waitFor(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

    private fun post(readyUrl: String, body: ByteArray): Int {
        val uri = URI(readyUrl)
        val token = readyUrl.substringAfter("t=")
        val c = URL("http://127.0.0.1:${uri.port}/upload?t=$token").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.outputStream.use { it.write(body) }
        return c.responseCode.also { c.disconnect() }
    }

    private fun pngBytes(): ByteArray = Fixtures.image(File(app.cacheDir, "envoi"), "photo.png").readBytes()

    @Test
    fun la_premiere_photo_envoyee_devient_le_fond_puis_peut_etre_supprimee() {
        vm.startUploadServer(UploadTarget.WALLPAPER)
        val ready = vm.upload.value as? UploadState.Ready
        assumeTrue("pas d'adresse réseau locale sur cette machine", ready != null)
        vm.startUploadServer(UploadTarget.WALLPAPER) // déjà démarré : rien ne change
        assertEquals(200, post(ready!!.url, pngBytes()))
        val s = waitSettings { it.wallpaper is WallpaperChoice.Uploaded }
        waitFor { (vm.upload.value as? UploadState.Ready)?.received == 1 }
        assertTrue(vm.uploadedVersion.value > 0)

        val file = File((s.wallpaper as WallpaperChoice.Uploaded).path)
        vm.deleteUploaded(file)
        waitSettings { it.wallpaper == AppSettings().wallpaper }
        assertTrue(!file.exists())
        vm.stopUploadServer()
        assertEquals(UploadState.Stopped, vm.upload.value)
    }

    @Test
    fun une_image_envoyee_pour_une_tuile_est_proposee_au_selecteur() {
        vm.startUploadServer(UploadTarget.TILE)
        val ready = vm.upload.value as? UploadState.Ready
        assumeTrue("pas d'adresse réseau locale sur cette machine", ready != null)
        assertEquals(200, post(ready!!.url, pngBytes()))
        waitFor { vm.receivedTileImage.value != null }
        assertTrue(vm.tileImages().isNotEmpty())
        vm.consumeReceivedTileImage()
        assertNull(vm.receivedTileImage.value)
    }

    @Test
    fun une_image_de_la_tv_est_copiee_pour_la_tuile() {
        val source = Fixtures.image(File(app.cacheDir, "usb"), "console.png")
        val uri = Uri.fromFile(source)
        var result: String? = "pas encore"
        vm.importTileImage(uri) { result = it }
        waitFor { result != "pas encore" }
        assertNotNull(result)
        assertEquals(source.length(), File(result!!).length())
        assertTrue(vm.tileImagesVersion.value > 0)
    }

    @Test
    fun la_meteo_geocode_la_ville_puis_garde_les_coordonnees() {
        vm.setWeatherCity("  Bruxelles ")
        waitSettings { it.weatherCity == "Bruxelles" }
        vm.refreshWeather(force = true)
        waitFor { vm.weather.value != null }
        assertEquals(be.lumen.tv.R.string.weather_rain, vm.weather.value?.labelRes)
        val s = waitSettings { it.weatherLat != null }
        assertEquals("Bruxelles", s.weatherLabel)
        vm.refreshWeather(force = false) // en cache : pas de nouvel appel
        vm.refreshWeather(force = true)
        vm.setWeatherCity("")
        waitSettings { it.weatherCity.isEmpty() }
        vm.refreshWeather(force = true)
        assertNull(vm.weather.value)
    }

    @Test
    fun apprendre_une_touche_ajoute_un_raccourci() {
        vm.startLearning()
        assertNull("service éteint : on ne peut pas apprendre", vm.learning.value)
        KeyRemapBridge.connected.value = true
        vm.startLearning()
        assertNotNull(vm.learning.value)
        KeyRemapBridge.learner!!(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP))
        assertNotNull("touche réservée : on reste en apprentissage avec un message", vm.learning.value?.message)
        KeyRemapBridge.learner!!(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_BLUE))
        assertNull(vm.learning.value)
        val s = waitSettings { m -> m.keyMappings.any { it.keyCode == KeyEvent.KEYCODE_PROG_BLUE } }
        assertEquals(s.keyMappings.first { it.keyCode == KeyEvent.KEYCODE_PROG_BLUE }.id, vm.remapSelected.value)

        vm.startLearning()
        KeyRemapBridge.learner!!(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        assertNull("Retour annule l'apprentissage", vm.learning.value)
        assertNull(KeyRemapBridge.learner)
    }

    @Test
    fun le_preregle_home_et_la_gestion_des_raccourcis() {
        vm.applyHomePreset()
        val s = waitSettings { m -> m.keyMappings.any { it.keyCode == KeyEvent.KEYCODE_HOME } }
        val home = s.keyMappings.first { it.keyCode == KeyEvent.KEYCODE_HOME }
        assertEquals(KeyAction.LumenHome, home.short)
        vm.upsertMapping(home.copy(long = KeyAction.AllApps))
        waitSettings { m -> m.keyMappings.first().long == KeyAction.AllApps }
        vm.setRemapEnabled(false)
        waitSettings { !it.remapEnabled }
        vm.deleteMapping(home.id)
        waitSettings { it.keyMappings.isEmpty() }
        assertNull(vm.remapSelected.value)
    }

    @Test
    fun un_intent_ou_un_chiffre_ouvre_l_endroit_demande() {
        vm.openFromIntent(MainActivity.OPEN_DECORATION)
        assertEquals(Screen.Decoration, vm.screen.value)
        vm.openFromIntent(null)
        assertEquals(Screen.Decoration, vm.screen.value)
        vm.openFromIntent(MainActivity.OPEN_HOME)
        assertEquals(Screen.Home, vm.screen.value)
        vm.switchToPort(3)
        assertNotNull("entrée de démonstration : un message l'explique", vm.message.value)
        vm.launchPackage("com.absente")
        vm.refreshAll()
    }

    @Test
    fun le_fond_change_a_chaque_demarrage_si_demande() {
        runBlocking { settings.update { AppSettings(weatherCity = "", wallpaper = WallpaperChoice.BuiltIn("montagne"), rotation = WallpaperRotation.EACH_START) } }
        vm = newViewModel()
        val s = waitSettings { it.wallpaper != WallpaperChoice.BuiltIn("montagne") }
        assertEquals("la photo qui suit « montagne » dans le catalogue", WallpaperChoice.BuiltIn("ocean"), s.wallpaper)
        assertEquals(2, s.rotationIndex)
    }
}
