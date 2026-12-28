package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import be.lumen.tv.model.WidgetKind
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

/** v0.9 avec la vraie app : écrans Maison, TV et appareils, Minuteur, « C'est fini ! », widgets (réseau factice). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class V09ScreensTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    private val familyRow = HomeLayout(
        rows = listOf(HomeRow("w9", RowKind.WIDGETS, items = listOf(WidgetKind.HOUSE, WidgetKind.TIMER).map { HomeItem.Widget(it) })),
    )

    private val home: AppSettings
        get() = rich.copy(
            homeLayout = familyRow,
            house = HouseSettings(
                homeAssistant = FakeGallery.HA,
                favorites = listOf("light.salon", "lock.entree"),
                webhooks = listOf(
                    WebhookButton("h1", "Sonnette", FakeGallery.HOOK_OK),
                    WebhookButton("h2", "Arrosage", FakeGallery.HOOK_OK, WebhookMethod.GET, protected = true),
                ),
            ),
            braviaPsk = FakeGallery.BRAVIA_PSK,
            ambient = FakeGallery.WLED,
        )

    private fun loaded(state: AppSettings) {
        driver.reset(state)
        driver.waitFor { vm.house.value.entities.isNotEmpty() }
    }

    private fun openHouse() {
        vm.navigate(Screen.House)
        driver.waitFor { vm.house.value.entities.isNotEmpty() }
    }

    @Test
    fun widgets_maison_et_minuteur() {
        loaded(home)
        assertTrue(driver.shows("Lampe du salon"))
        assertTrue(driver.shows(driver.string(R.string.widget_timer_off)))
        driver.press(driver.string(R.string.widget_house))
        assertEquals(WidgetKind.HOUSE, vm.widgetDetail.value)
        compose.onNodeWithTag(TestTags.WIDGET_DETAIL).assertExists()
        driver.pressEverything(TestTags.WIDGET_DETAIL, home) {
            vm.openWidget(WidgetKind.HOUSE)
            compose.waitForIdle()
        }

        driver.reset(home.copy(kidsTimer = KidsTimer(System.currentTimeMillis() + 600_000L, 10)))
        assertTrue(driver.shows(driver.string(R.string.widget_timer_left)))
        driver.press(driver.string(R.string.widget_timer))
        assertEquals(Screen.Timer, vm.screen.value)

        // Sans Home Assistant, ou sans favori : le widget explique quoi faire.
        driver.reset(rich.copy(homeLayout = familyRow))
        assertTrue(driver.shows(driver.string(R.string.widget_house_none)))
        loaded(home.copy(house = home.house.copy(favorites = emptyList())))
        assertTrue(driver.shows(driver.string(R.string.widget_house_no_favorites)))
        vm.openWidget(WidgetKind.HOUSE)
        compose.waitForIdle()
        assertTrue(driver.shows(driver.string(R.string.widget_house_no_favorites)))
    }

    @Test
    fun ecran_maison_et_chacun_de_ses_boutons() {
        loaded(home)
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        driver.press(driver.string(R.string.house_title))
        assertEquals(Screen.House, vm.screen.value)
        compose.onNodeWithTag(TestTags.HOUSE_SCREEN).assertExists()
        assertTrue(driver.shows("Serrure entrée"))

        driver.pressEverything(TestTags.HOUSE_SCREEN, home) { openHouse() }
        driver.pressEverything(TestTags.HOUSE_SCREEN, home, long = true) { openHouse() }
        // Sans favori : la liste complète ; sans serveur : l'explication et les réglages.
        driver.pressEverything(TestTags.HOUSE_SCREEN, home.copy(house = home.house.copy(favorites = emptyList()))) { openHouse() }
        driver.pressEverything(TestTags.HOUSE_SCREEN, rich) { vm.navigate(Screen.House) }
        assertTrue(driver.shows(driver.string(R.string.house_subtitle_none)))
    }

    @Test
    fun ecran_appareils_et_chacun_de_ses_boutons() {
        driver.reset(home)
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        driver.press(driver.string(R.string.devices_title))
        assertEquals(Screen.Devices, vm.screen.value)
        driver.waitFor { driver.shows("KD-55AG9", substring = true) }

        driver.pressEverything(TestTags.DEVICES_SCREEN, home) { vm.navigate(Screen.Devices) }
        driver.pressEverything(TestTags.DEVICES_SCREEN, home.copy(ambient = FakeGallery.HYPERION, braviaPsk = "0000")) { vm.navigate(Screen.Devices) }
        driver.pressEverything(TestTags.DEVICES_SCREEN, rich) { vm.navigate(Screen.Devices) }
    }

    @Test
    fun minuteur_et_c_est_fini() {
        driver.pressEverything(TestTags.TIMER_SCREEN, home) { vm.navigate(Screen.Timer) }
        val running = home.copy(kidsPin = "1234", kidsTimer = KidsTimer(System.currentTimeMillis() + 600_000L, 10))
        driver.pressEverything(TestTags.TIMER_SCREEN, running) { vm.navigate(Screen.Timer) }

        val done = home.copy(kidsPin = "1234", kidsTimer = KidsTimer(1L, 45, finished = true))
        driver.reset(done)
        compose.onNodeWithTag(TestTags.TIMER_DONE).assertExists()
        assertTrue(driver.shows(driver.string(R.string.timer_done_text, 45)))
        assertTrue("Retour ne ferme pas", vm.back())
        driver.pressEverything(TestTags.TIMER_DONE, done) {}
        driver.pressEverything(TestTags.TIMER_DONE, done.copy(braviaPsk = "")) {}

        // Temps en plus : +15 min avec le code, l'écran disparaît.
        driver.reset(home)
        driver.reset(done)
        driver.press(driver.string(R.string.timer_done_more))
        driver.press(driver.string(R.string.timer_plus, 15))
        "1234".forEach { vm.pinDigit(it.digitToInt()) }
        driver.waitFor { vm.settings.value.kidsTimer.running }
        compose.onNodeWithTag(TestTags.TIMER_DONE).assertDoesNotExist()
    }
}
