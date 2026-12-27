package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.DockSize
import be.lumen.tv.model.DockSurface
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.StatusCapsule
import be.lumen.tv.model.UiScale
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Accueil modulable rendu avec la vraie app : rangées, Dock, widgets, mode enfants, variantes d'apparence. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class HomeScreenTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @Test
    fun l_accueil_montre_les_rangees_le_dock_les_entrees_et_les_widgets() {
        driver.reset(rich)
        compose.onNodeWithTag(TestTags.HOME).assertExists()
        compose.onNodeWithTag(TestTags.DOCK).assertExists()
        listOf("Vidéo", "Grille", "Projecteur", "Vedette").forEach { title ->
            assertTrue("rangée $title", driver.shows(title.uppercase()))
        }
        assertTrue("nom donné à HDMI 1", driver.shows("Salon"))
        assertTrue("dossier de rangée", driver.shows("Musique"))
        assertFalse("une app masquée n'apparaît pas sur l'accueil", driver.shows("Outils"))
    }

    @Test
    fun la_meteo_hors_ligne_s_affiche_dans_la_capsule_et_le_widget() {
        driver.reset(rich)
        vm.refreshWeather(force = true)
        driver.waitFor { vm.weather.value != null }
        assertEquals(7, vm.weather.value?.temperatureC)
        assertTrue(driver.shows("7 °C", substring = true))
    }

    @Test
    fun en_mode_enfants_les_rangees_et_entrees_reservees_aux_adultes_disparaissent() {
        driver.reset(rich)
        assertTrue(driver.shows("HDMI 2", substring = true))
        driver.reset(rich.copy(kidsMode = true, kidsPin = "1234"))
        assertFalse(driver.shows("Vedette".uppercase()))
        assertTrue(driver.shows("Vidéo".uppercase()))
        assertFalse("HDMI 2 est masquée en mode enfants", driver.shows("HDMI 2", substring = true))
    }

    @Test
    fun chaque_bouton_de_l_accueil_fonctionne() {
        val pressed = driver.pressEverything(TestTags.HOME, rich) {}
        assertTrue("seulement $pressed boutons", pressed >= 15)
    }

    @Test
    fun chaque_appui_long_de_l_accueil_fonctionne() {
        driver.pressEverything(TestTags.HOME, rich, long = true) {}
    }

    @Test
    fun en_mode_enfants_chaque_bouton_reste_sans_danger() {
        driver.pressEverything(TestTags.HOME, rich.copy(kidsMode = true, kidsPin = "1234")) {}
        driver.pressEverything(TestTags.HOME, rich.copy(kidsMode = true, kidsPin = "1234"), long = true) {}
    }

    @Test
    fun toutes_les_variantes_d_apparence_s_affichent() {
        val photo = File(context.filesDir, "phone_photos/photo-test.png").absolutePath
        val layout = rich.homeLayout
        val variants = buildList {
            UiScale.entries.forEach { add(rich.copy(homeLayout = layout.copy(uiScale = it))) }
            DockSurface.entries.forEach { surface ->
                DockSize.entries.forEach { size -> add(rich.copy(homeLayout = layout.copy(dock = layout.dock.copy(surface = surface, size = size)))) }
            }
            add(rich.copy(homeLayout = layout.copy(capsule = StatusCapsule(input = false, weather = false, network = false, date = false))))
            add(rich.copy(appBanners = false, blur = true, dimPercent = 0))
            add(rich.copy(wallpaper = WallpaperChoice.BuiltIn("montagne"), rotation = WallpaperRotation.DAILY))
            add(rich.copy(wallpaper = WallpaperChoice.Uploaded(photo)))
            add(rich.copy(wallpaper = WallpaperChoice.Local("content://media/external/images/media/1")))
            add(rich.copy(homeLayout = HomeLayout.default(), assignments = emptyMap(), lastApp = "", lastInput = ""))
            add(rich.copy(homeLayout = HomeLayout(), lockedInputs = emptySet()))
        }
        variants.forEach { state ->
            driver.reset(state)
            compose.onNodeWithTag(TestTags.HOME).assertExists()
        }
    }
}
