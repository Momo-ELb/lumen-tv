package be.lumen.tv.remap

import be.lumen.tv.R
import android.app.Application
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.support.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/** Actions du remappeur : ouvrir Lumen, entrées HDMI, son, Paramètres, apps, et les blocages du mode enfants. */
@RunWith(AndroidJUnit4::class)
class KeyActionRunnerTest {

    private lateinit var app: Application
    private lateinit var runner: KeyActionRunner
    private val shadowApp get() = shadowOf(app)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        runner = KeyActionRunner(app, InputsRepository(app), AppsRepository(app), null)
    }

    private fun nextStarted(): Intent? = shadowApp.nextStartedActivity

    @Test
    fun les_actions_lumen_ouvrent_l_ecran_voulu() {
        mapOf(
            KeyAction.LumenHome to MainActivity.OPEN_HOME,
            KeyAction.QuickSettings to MainActivity.OPEN_SETTINGS,
            KeyAction.Decoration to MainActivity.OPEN_DECORATION,
            KeyAction.AllApps to MainActivity.OPEN_APPS,
            KeyAction.Search to MainActivity.OPEN_SEARCH,
        ).forEach { (action, target) ->
            runner.run(action, KeyEvent.KEYCODE_PROG_RED, AppSettings())
            assertEquals(target, nextStarted()?.getStringExtra(MainActivity.EXTRA_OPEN))
        }
    }

    @Test
    fun parametres_android_bloques_en_mode_enfants() {
        runner.run(KeyAction.AndroidSettings, KeyEvent.KEYCODE_SETTINGS, AppSettings())
        assertEquals(Settings.ACTION_SETTINGS, nextStarted()?.action)
        runner.run(KeyAction.AndroidSettings, KeyEvent.KEYCODE_SETTINGS, AppSettings(kidsMode = true))
        assertNull(nextStarted())
        assertTrue(ShadowToast.showedToast(app.getString(R.string.toast_kids_blocked)))
    }

    @Test
    fun entrees_hdmi_et_entree_suivante() {
        val settings = AppSettings(assignments = mapOf("demo:hdmi1" to InputAssignment(DeviceType.PS5), "demo:hdmi2" to InputAssignment(DeviceType.SW2, hideInKids = true)))
        runner.run(KeyAction.Hdmi(1), 0, settings)
        assertTrue(ShadowToast.showedToast(app.getString(R.string.toast_demo_input)))
        runner.run(KeyAction.Hdmi(9), 0, settings)
        assertTrue(ShadowToast.showedToast(app.getString(R.string.toast_input_missing, "HDMI 9")))
        runner.run(KeyAction.Hdmi(2), 0, settings.copy(kidsMode = true))
        runner.run(KeyAction.NextInput, 0, settings)
        runner.run(KeyAction.NextInput, 0, settings)
        runner.run(KeyAction.NextInput, 0, settings.copy(kidsMode = true))
        runner.run(KeyAction.NextInput, 0, AppSettings())
    }

    @Test
    fun ouvrir_une_app_ou_ne_rien_faire() {
        runner.run(KeyAction.OpenApp("com.absente", "Absente"), 0, AppSettings())
        assertTrue(ShadowToast.showedToast(app.getString(R.string.toast_not_installed, "Absente")))
        val kids = AppSettings(kidsMode = true, homeLayout = HomeLayout.default().add(HomeContainer.Dock, HomeItem.App(Fixtures.NETFLIX)))
        runner.run(KeyAction.OpenApp(Fixtures.YOUTUBE, "YouTube"), 0, kids)
        runner.run(KeyAction.OpenApp(Fixtures.NETFLIX, "Netflix"), 0, kids)
        runner.run(KeyAction.Block, 0, AppSettings())
    }

    @Test
    fun le_comportement_normal_reproduit_home_le_volume_et_les_touches_media() {
        listOf(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_PROG_BLUE,
        ).forEach { runner.run(KeyAction.Default, it, AppSettings()) }
        runner.run(KeyAction.Mute, KeyEvent.KEYCODE_PROG_RED, AppSettings())
        assertTrue("Home renvoyé par Lumen est daté pour ne pas boucler", runner.lastSelfHomeAt > 0)
    }
}
