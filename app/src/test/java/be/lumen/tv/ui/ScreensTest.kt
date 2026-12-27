package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.remap.KeyRemapBridge
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Chaque écran du launcher, ouvert depuis l'accueil : il s'affiche, et chacun de ses boutons fonctionne
 * (sans planter et sans bloquer la navigation) depuis le même état de départ.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class ScreensTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    private fun open(screen: Screen): () -> Unit = { vm.navigate(screen) }

    @Test
    fun toutes_les_apps_par_categorie() {
        driver.reset(rich)
        vm.navigate(Screen.AllApps)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.ALL_APPS).assertExists()
        assertTrue(driver.shows("Spotify"))

        driver.pressEverything(TestTags.ALL_APPS, rich, open = open(Screen.AllApps))
        listOf("Enfants", "Vide", driver.string(R.string.hidden_apps), driver.string(R.string.category_video), driver.string(R.string.category_games))
            .forEach { category ->
                driver.pressEverything(TestTags.ALL_APPS, rich) {
                    vm.navigate(Screen.AllApps)
                    compose.waitForIdle()
                    driver.press(category)
                }
            }
        driver.pressEverything(TestTags.ALL_APPS, rich, long = true, open = open(Screen.AllApps))
    }

    @Test
    fun reglages_rapides() {
        driver.pressEverything(TestTags.SETTINGS, rich, open = open(Screen.Settings))
        // Avec un code parental : « Changer le code » et « Supprimer le code parental » apparaissent.
        driver.pressEverything(TestTags.SETTINGS, rich.copy(kidsPin = "1234"), open = open(Screen.Settings))
        val typed = driver.typeEverywhere(TestTags.SETTINGS, rich, "Gand", open(Screen.Settings))
        assertTrue("champ de la ville météo", typed >= 1)
    }

    @Test
    fun modifier_l_accueil_pour_chaque_rangee_et_le_dock() {
        driver.pressEverything(TestTags.EDIT_HOME, rich, open = open(Screen.EditHome))
        listOf("Vidéo", "Vide", driver.string(R.string.home_widgets), driver.string(R.string.dock)).forEach { item ->
            driver.pressEverything(TestTags.EDIT_HOME, rich) {
                vm.navigate(Screen.EditHome)
                compose.waitForIdle()
                driver.press(item)
            }
        }
        driver.pressEverything(TestTags.EDIT_HOME, rich, long = true, open = open(Screen.EditHome))
    }

    @Test
    fun assigner_une_entree() {
        listOf("demo:hdmi1", "demo:hdmi2", "demo:hdmi4", null).forEach { inputId ->
            driver.pressEverything(TestTags.ASSIGN, rich, open = open(Screen.Assign(inputId)))
        }
        driver.typeEverywhere(TestTags.ASSIGN, rich, "Console du salon", open(Screen.Assign("demo:hdmi1")))
        driver.pressEverything(TestTags.ASSIGN, rich.copy(assignments = emptyMap()), open = open(Screen.Assign(null)))
    }

    @Test
    fun image_de_tuile_depuis_le_telephone_ou_la_tv() {
        listOf(driver.string(R.string.common_from_phone), driver.string(R.string.common_on_tv)).forEach { tab ->
            driver.pressEverything(TestTags.TILE_PICKER, rich) {
                // HDMI 2 a déjà une image : le bouton est « Changer… » et non « Mon image… ».
                vm.navigate(Screen.Assign("demo:hdmi2"))
                compose.waitForIdle()
                driver.press(driver.string(R.string.assign_change_image))
                driver.press(tab)
            }
        }
    }

    @Test
    fun decoration_chaque_onglet() {
        listOf(R.string.deco_tab_selection, R.string.common_from_phone, R.string.common_on_tv, R.string.deco_tab_none).map { driver.string(it) }.forEach { tab ->
            driver.pressEverything(TestTags.DECORATION, rich) {
                vm.navigate(Screen.Decoration)
                compose.waitForIdle()
                driver.press(tab)
            }
        }
        driver.pressEverything(TestTags.DECORATION, rich.copy(wallpaper = WallpaperChoice.BuiltIn("montagne")), long = true) {
            vm.navigate(Screen.Decoration)
            compose.waitForIdle()
            driver.press(driver.string(R.string.common_from_phone))
        }
    }

    @Test
    fun touches_de_la_telecommande() {
        driver.pressEverything(TestTags.REMAP, rich, open = open(Screen.Remap))
        driver.pressEverything(TestTags.REMAP, rich.copy(keyMappings = emptyList()), open = open(Screen.Remap))
        rich.keyMappings.map(KeyMapping::id).forEach { id ->
            driver.pressEverything(TestTags.REMAP, rich) {
                vm.navigate(Screen.Remap)
                vm.selectMapping(id)
            }
        }
        val red = rich.keyMappings[1].id
        driver.pressEverything(TestTags.REMAP, rich) {
            vm.navigate(Screen.Remap)
            vm.selectMapping(red)
            compose.waitForIdle()
            driver.press(driver.string(R.string.remap_long_press))
        }
        driver.pressEverything(TestTags.APP_SEARCH, rich) {
            vm.navigate(Screen.Remap)
            vm.selectMapping(red)
            compose.waitForIdle()
            driver.press(driver.string(R.string.remap_open_app))
        }
    }

    @Test
    fun touches_avec_le_service_actif() {
        KeyRemapBridge.connected.value = true
        driver.pressEverything(TestTags.REMAP, rich, open = open(Screen.Remap))
        driver.reset(rich)
        vm.navigate(Screen.Remap)
        vm.startLearning()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.LEARNING).assertExists()
    }
}
