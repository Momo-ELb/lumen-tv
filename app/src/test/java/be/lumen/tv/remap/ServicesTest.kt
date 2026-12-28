package be.lumen.tv.remap

import android.app.Application
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.support.Fixtures
import dagger.hilt.android.testing.BindValue
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.dream.LumenDreamService
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.support.RealTime
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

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

    private fun idleUntil(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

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
    fun minuteur_fini_les_touches_ramenent_sur_lumen() {
        runBlocking { settingsRepo.update { AppSettings(remapEnabled = false, kidsTimer = KidsTimer(endsAt = 1L, minutes = 30, finished = true)) } }
        val service = Robolectric.buildService(KeyRemapService::class.java).create().get()
        service.call("onServiceConnected")
        // Même avec le remappeur coupé : Home et Entrée ramènent sur « C'est fini ! ».
        idleUntil { service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TV_INPUT) }
        assertTrue(service.key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_TV_INPUT))
        assertEquals(MainActivity.OPEN_HOME, startedTarget())
        assertTrue(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME))
        // Chiffres du code parental, flèches et volume restent libres.
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5))
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        assertFalse(service.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP))
    }

    @Test
    fun l_ecran_de_veille_affiche_le_fond_l_horloge_et_la_meteo() {
        Fixtures.offlineImages(app)
        runBlocking {
            settingsRepo.update {
                AppSettings(
                    wallpaper = WallpaperChoice.BuiltIn("montagne"),
                    weatherCity = "Bruxelles",
                    art = ArtFrame(style = FrameStyle.GOLD, matPercent = 8, plaque = true),
                )
            }
        }
        val controller = Robolectric.buildService(LumenDreamService::class.java).create()
        val dream = controller.get()
        val view = dream.buildContent()
        assertTrue(view is ComposeView)
        idleUntil { dream.state.value.source is BackdropSource.Image && dream.state.value.weather != null }
        assertEquals(61, dream.state.value.weather!!.code)
        assertTrue((dream.state.value.source as BackdropSource.Image).image.caption.isNotBlank())
        // Composée dans une vraie fenêtre : la veille (cadre, horloge, pluie animée) se dessine sans planter.
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContentView(view)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(view.isAttachedToWindow)
        dream.onDreamingStopped()
        activity.setContentView(android.view.View(activity))
        dream.onDetachedFromWindow()
        controller.destroy()
    }

    @Test
    fun l_ecran_de_veille_montre_l_album_sans_meteo() {
        runBlocking {
            settingsRepo.update {
                AppSettings(
                    wallpaper = WallpaperChoice.None,
                    weatherCity = "",
                    screensaver = ScreensaverSettings(source = ScreensaverSource.ALBUM, clock = false),
                )
            }
        }
        val controller = Robolectric.buildService(LumenDreamService::class.java).create()
        val dream = controller.get()
        dream.load()
        idleUntil { dream.state.value.settings.screensaver.source == ScreensaverSource.ALBUM }
        assertNull(dream.state.value.weather)
        controller.destroy()
    }
}
