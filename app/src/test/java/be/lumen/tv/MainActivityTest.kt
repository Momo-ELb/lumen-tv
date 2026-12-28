package be.lumen.tv

import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.TV_QUALIFIERS
import be.lumen.tv.ui.Screen
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * L'activité : ouverture par intent (bouton Home, touche remappée vers un écran de Lumen) au lancement et
 * pendant que Lumen TV tourne déjà, avec le vrai cycle de vie (pause → nouvel intent → reprise).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class MainActivityTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @Before
    fun setUp() {
        hilt.inject()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Fixtures.installApps(context)
        Fixtures.offlineImages(context)
        runBlocking { SettingsRepository(context).update { AppSettings(weatherCity = "") } }
    }

    private fun open(target: String?) = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        .apply { if (target != null) putExtra(MainActivity.EXTRA_OPEN, target) }

    private fun ActivityController<MainActivity>.vm(): MainViewModel = ViewModelProvider(get())[MainViewModel::class.java]

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun lancee_par_une_touche_remappee_elle_ouvre_l_ecran_demande() {
        val controller = Robolectric.buildActivity(MainActivity::class.java, open(MainActivity.OPEN_REMAP)).setup()
        idle()
        assertEquals(Screen.Remap, controller.vm().screen.value)
        controller.pause().stop().destroy()
    }

    @Test
    fun deja_ouverte_elle_suit_chaque_nouvel_intent() {
        val controller = Robolectric.buildActivity(MainActivity::class.java, open(null)).setup()
        val vm = controller.vm()
        RealTime.waitUntil { vm.apps.value.isNotEmpty() }
        mapOf(
            MainActivity.OPEN_SETTINGS to Screen.Settings,
            MainActivity.OPEN_DECORATION to Screen.Decoration,
            MainActivity.OPEN_APPS to Screen.AllApps,
            MainActivity.OPEN_REMAP to Screen.Remap,
            MainActivity.OPEN_SEARCH to Screen.Search,
            MainActivity.OPEN_PHONE to Screen.Phone,
            MainActivity.OPEN_HOME to Screen.Home,
        ).forEach { (target, screen) ->
            controller.pause().newIntent(open(target)).resume()
            idle()
            assertEquals(target, screen, vm.screen.value)
        }

        vm.navigate(Screen.Settings)
        controller.pause().newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)).resume()
        idle()
        assertEquals("le bouton Home ramène à l'accueil", Screen.Home, vm.screen.value)

        // Chiffre 3 sur l'accueil : bascule (ici une entrée de démonstration, d'où un message).
        controller.get().onKeyDown(KeyEvent.KEYCODE_3, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_3))
        idle()
        // Touche Recherche de la télécommande.
        controller.get().onKeyDown(KeyEvent.KEYCODE_SEARCH, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SEARCH))
        idle()
        assertEquals(Screen.Search, vm.screen.value)

        // Image partagée par une autre app (copiée par ShareReceiverActivity) : la fenêtre de choix s'ouvre une fois.
        val photo = java.io.File(controller.get().filesDir, "phone_photos").apply { mkdirs() }.resolve("photo-partagee.png")
            .apply { writeBytes(ByteArray(16)) }
        controller.pause().newIntent(open(null).putExtra(MainActivity.EXTRA_SHARED_PATH, photo.absolutePath)).resume()
        idle()
        assertEquals(photo.absolutePath, vm.shared.value?.path)
        assertEquals(Screen.Home, vm.screen.value)
        controller.pause().stop().destroy()
    }
}
