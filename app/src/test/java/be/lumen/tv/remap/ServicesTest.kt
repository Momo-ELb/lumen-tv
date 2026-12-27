package be.lumen.tv.remap

import android.app.Application
import android.os.Looper
import android.view.KeyEvent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.dream.LumenDreamService
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import javax.inject.Inject

/** Service d'accessibilité du remappeur et écran de veille, créés par Robolectric avec l'injection Hilt. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class ServicesTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject
    lateinit var settingsRepo: SettingsRepository

    private lateinit var app: Application

    @Before
    fun setUp() {
        hilt.inject()
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        KeyRemapBridge.learner = null
        KeyRemapBridge.connected.value = false
    }

    private fun idleUntil(condition: () -> Boolean) {
        repeat(300) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("condition jamais remplie")
    }

    private fun KeyRemapService.call(name: String) {
        KeyRemapService::class.java.getDeclaredMethod(name).apply { isAccessible = true }.invoke(this)
    }

    private fun KeyRemapService.key(action: Int, code: Int, repeat: Int = 0): Boolean =
        KeyRemapService::class.java.getDeclaredMethod("onKeyEvent", KeyEvent::class.java)
            .apply { isAccessible = true }
            .invoke(this, KeyEvent(0L, 0L, action, code, repeat)) as Boolean

    private fun startedTarget(): String? = shadowOf(app).nextStartedActivity?.getStringExtra(MainActivity.EXTRA_OPEN)

    @Test
    fun le_remappeur_execute_l_appui_court_et_l_appui_long() {
        runBlocking {
            settingsRepo.update {
                AppSettings(
                    keyMappings = listOf(
                        KeyMapping(KeyEvent.KEYCODE_PROG_GREEN, short = KeyAction.Decoration),
                        KeyMapping(KeyEvent.KEYCODE_PROG_RED, short = KeyAction.QuickSettings, long = KeyAction.AllApps),
                        KeyMapping(KeyEvent.KEYCODE_DPAD_UP, short = KeyAction.LumenHome),
                    ),
                )
            }
        }
        val controller = Robolectric.buildService(KeyRemapService::class.java).create()
        val service = controller.get()
        service.call("onServiceConnected")
        assertTrue(KeyRemapBridge.connected.value)

        // Les réglages arrivent du DataStore : la touche verte finit par être reconnue.
        idleUntil { service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_GREEN) }
        assertTrue(service.key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_GREEN))
        assertEquals(MainActivity.OPEN_DECORATION, startedTarget())

        // Appui long : l'action longue part après 600 ms, l'action courte n'est pas exécutée au relâchement.
        assertTrue(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED))
        assertTrue(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED, repeat = 1))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
        assertEquals(MainActivity.OPEN_APPS, startedTarget())
        assertTrue(service.key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_RED))
        assertNull(startedTarget())

        // Appui court sur la même touche.
        service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED)
        service.key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_RED)
        assertEquals(MainActivity.OPEN_SETTINGS, startedTarget())

        // Flèches jamais remappées, touche inconnue laissée au système.
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP))
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_YELLOW))

        service.onAccessibilityEvent(null)
        service.onInterrupt()
        controller.destroy()
        assertFalse(KeyRemapBridge.connected.value)
    }

    @Test
    fun pendant_l_apprentissage_la_touche_relachee_part_vers_l_ecran() {
        val service = Robolectric.buildService(KeyRemapService::class.java).create().get()
        service.call("onServiceConnected")
        var learned: KeyEvent? = null
        KeyRemapBridge.learner = { learned = it }
        assertTrue(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_BLUE))
        assertNull(learned)
        assertTrue(service.key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_BLUE))
        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, learned?.keyCode)
    }

    @Test
    fun remappeur_desactive_ou_service_pas_encore_connecte() {
        val service = Robolectric.buildService(KeyRemapService::class.java).create().get()
        assertFalse("pas encore connecté", service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_GREEN))
        runBlocking { settingsRepo.update { AppSettings(remapEnabled = false) } }
        service.call("onServiceConnected")
        idleUntil { true }
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME))
        assertTrue(KeyRemapBridge.isServiceEnabled(app))
    }

    @Test
    fun l_ecran_de_veille_affiche_l_heure_et_la_date() {
        runBlocking { settingsRepo.update { AppSettings(wallpaper = WallpaperChoice.BuiltIn("montagne")) } }
        val dream = Robolectric.buildService(LumenDreamService::class.java).create().get()
        val root = dream.buildContent()
        dream.tickNow()
        val texts = (0 until root.childCount).map { root.getChildAt(it) }.filterIsInstance<TextView>().map { it.text.toString() }
        assertTrue("horloge HH:mm : $texts", texts.any { Regex("\\d{2}:\\d{2}").matches(it) })
        assertTrue("date : $texts", texts.any { it.isNotBlank() && it.first().isUpperCase() })
        idleUntil { true }
        dream.onDetachedFromWindow()
    }
}
