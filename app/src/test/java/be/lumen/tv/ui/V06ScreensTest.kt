package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.Appearance
import be.lumen.tv.model.FocusEffect
import be.lumen.tv.model.FontChoice
import be.lumen.tv.model.HomeScenario
import be.lumen.tv.model.IconStyle
import be.lumen.tv.model.SavedLook
import be.lumen.tv.model.SurfaceStyle
import be.lumen.tv.model.ThemePreset
import be.lumen.tv.model.withScenario
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Apparence de la v0.6 rendue avec la vraie app : écran Apparence, variantes de l'accueil, Zen, looks, scénarios. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class V06ScreensTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    private val look = SavedLook("look_1", "Soirée cinéma", Appearance(theme = ThemePreset.SAND, font = FontChoice.LEXEND))

    private fun open(screen: Screen): () -> Unit = { vm.navigate(screen) }

    @Test
    fun l_ecran_apparence_et_chacun_de_ses_choix() {
        driver.reset(rich)
        vm.navigate(Screen.Appearance)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.APPEARANCE_SCREEN).assertExists()
        assertTrue(driver.shows(driver.string(R.string.appearance_icon_pack_empty)))
        driver.pressEverything(TestTags.APPEARANCE_SCREEN, rich, open = open(Screen.Appearance))

        // Avec un look enregistré : OK l'applique, appui long montre Renommer / Supprimer.
        val withLook = rich.copy(savedLooks = listOf(look))
        driver.pressEverything(TestTags.APPEARANCE_SCREEN, withLook, long = true, open = open(Screen.Appearance))
        driver.pressEverything(TestTags.APPEARANCE_SCREEN, withLook) {
            vm.navigate(Screen.Appearance)
            compose.waitForIdle()
            driver.longPress("Soirée cinéma")
        }
    }

    @Test
    fun l_accueil_dans_chaque_style() {
        val variants = listOf(
            Appearance(theme = ThemePreset.SLATE, iconStyle = IconStyle.PLATE, surfaces = SurfaceStyle.GLASS, focus = FocusEffect.ZOOM, font = FontChoice.LEXEND),
            Appearance(theme = ThemePreset.OCEAN, iconStyle = IconStyle.OUTLINE, surfaces = SurfaceStyle.SOLID, focus = FocusEffect.SUBTLE, font = FontChoice.NUNITO),
            Appearance(theme = ThemePreset.FOREST, iconStyle = IconStyle.NEON, focus = FocusEffect.BORDER, font = FontChoice.ATKINSON),
            Appearance(theme = ThemePreset.SAND, wallpaperColors = true, font = FontChoice.SPACE_GROTESK),
        )
        variants.forEach { appearance ->
            driver.reset(rich.copy(appearance = appearance, appBanners = false))
            compose.onNodeWithTag(TestTags.HOME).assertExists()
            assertTrue(driver.shows("Spotify"))
        }
        // Les couleurs du fond sont relues quand l'option est active.
        driver.waitFor { vm.settings.value.appearance.wallpaperColors }
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        driver.press(driver.string(R.string.lumen_appearance))
        assertEquals(Screen.Appearance, vm.screen.value)
    }

    @Test
    fun le_scenario_zen_montre_une_grande_horloge() {
        var n = 0
        val zen = rich.copy(homeLayout = rich.homeLayout.withScenario(HomeScenario.ZEN) { "zen_${++n}" })
        driver.reset(zen)
        compose.onNodeWithTag(TestTags.ZEN_CLOCK).assertExists()
        assertTrue("le Dock reste", driver.shows("Netflix"))
        driver.pressEverything(TestTags.HOME, zen) {}
    }

    @Test
    fun looks_enregistres_renommes_supprimes() {
        driver.reset(rich.copy(appearance = Appearance(theme = ThemePreset.OCEAN)))
        vm.saveLook()
        assertNotNull(vm.rename.value)
        vm.submitRename("Soirée")
        driver.waitFor { vm.settings.value.savedLooks.size == 1 }
        val id = vm.settings.value.savedLooks.single().id
        vm.setAppearance { it.copy(theme = ThemePreset.NIGHT) }
        driver.waitFor { vm.settings.value.appearance.theme == ThemePreset.NIGHT }
        vm.applyLook(id)
        driver.waitFor { vm.settings.value.appearance.theme == ThemePreset.OCEAN }
        vm.renameLook(id)
        vm.submitRename("Cinéma")
        driver.waitFor { vm.settings.value.savedLooks.single().name == "Cinéma" }
        vm.saveLook()
        vm.submitRename("  ") // nom vide : rien n'est enregistré
        vm.deleteLook(id)
        driver.waitFor { vm.settings.value.savedLooks.isEmpty() }
    }

    @Test
    fun un_scenario_en_mode_enfants_demande_le_code() {
        driver.reset(rich.copy(kidsMode = true, kidsPin = "1234"))
        vm.applyScenario(HomeScenario.DESK)
        assertNotNull(vm.pin.value)
        "1234".forEach { vm.pinDigit(it - '0') }
        driver.waitFor { vm.settings.value.homeLayout.scenario == HomeScenario.DESK }
        vm.applyScenario(HomeScenario.CINEMA)
        "1234".forEach { vm.pinDigit(it - '0') }
        driver.waitFor { vm.settings.value.dimPercent >= 70 }
    }
}
