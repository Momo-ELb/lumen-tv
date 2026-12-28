package be.lumen.tv.spec

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainViewModel
import be.lumen.tv.PinMode
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.ownedViewModel
import androidx.lifecycle.ViewModelStore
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Spécification — Mode enfants avec code parental.
 *
 * Étant donné un launcher sans code parental,
 * quand on active le mode enfants, alors un code à 4 chiffres est créé puis confirmé ;
 * quand on veut quitter le mode enfants, alors le bon code est exigé.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class KidsModePinSpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var vm: MainViewModel
    private val store = ViewModelStore()

    @Before
    fun etant_donne_un_launcher_sans_code_parental() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        settings = SettingsRepository(app)
        runBlocking { settings.update { AppSettings() } }
        vm = ownedViewModel(store) {
            MainViewModel(app, settings, InputsRepository(app), AppsRepository(app), WallpaperRepository(app), Fixtures.weather, DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app), WallpaperColorsRepository(app),
                FakeGallery.gallery(WallpaperRepository(app)), FakeGallery.pexels(), FakeGallery.servers(), FakeGallery.widgets(), FakeGallery.house(), FakeGallery.devices(app), FakeGallery.timerAlarm(app))
        }
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun tape(code: String) = code.forEach { vm.pinDigit(it.digitToInt()) }

    private fun attendre(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    @Test
    fun quand_on_active_le_mode_enfants_alors_un_code_est_demande() {
        vm.requestKidsMode(true)
        assertEquals(PinMode.CREATE, vm.pin.value?.mode)
    }

    @Test
    fun quand_le_code_est_confirme_alors_le_mode_enfants_est_actif() {
        vm.requestKidsMode(true)
        tape("1234")
        assertEquals(PinMode.CONFIRM, vm.pin.value?.mode)
        tape("1234")
        assertNull(vm.pin.value)
        val s = attendre { it.kidsMode }
        assertEquals("1234", s.kidsPin)
    }

    @Test
    fun quand_les_deux_codes_different_alors_le_code_est_redemande() {
        vm.requestKidsMode(true)
        tape("1234")
        tape("9999")
        assertEquals(PinMode.CREATE, vm.pin.value?.mode)
        assertNotNull(vm.pin.value?.error)
    }

    @Test
    fun quand_on_quitte_le_mode_enfants_alors_le_bon_code_est_exige() {
        runBlocking { settings.update { it.copy(kidsMode = true, kidsPin = "1234") } }
        attendre { it.kidsMode && it.kidsPin == "1234" }

        vm.requestKidsMode(false)
        assertEquals(PinMode.VERIFY, vm.pin.value?.mode)
        tape("0000")
        assertNotNull(vm.pin.value?.error)
        tape("1234")
        assertNull(vm.pin.value)
        attendre { !it.kidsMode }
    }
}
