package be.lumen.tv.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.Fixtures.GAME
import be.lumen.tv.support.Fixtures.NETFLIX
import be.lumen.tv.support.Fixtures.PHOTOS
import be.lumen.tv.support.Fixtures.PLEX
import be.lumen.tv.support.Fixtures.TOOLS
import be.lumen.tv.support.Fixtures.YOUTUBE
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Fenêtres superposées : menu d'app (et ses pages), dossier, sélecteur d'apps, saisie de nom, apparence, code PIN. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class OverlaysTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @Test
    fun menu_d_app_depuis_chaque_endroit() {
        val origins = listOf<Pair<String, HomeContainer?>>(
            NETFLIX to HomeContainer.Dock,
            YOUTUBE to HomeContainer.Row("row_line"),
            PLEX to HomeContainer.Folder("folder_dock"),
            GAME to HomeContainer.Row("row_spot"),
            TOOLS to null,
        )
        origins.forEach { (pkg, container) ->
            driver.pressEverything(TestTags.APP_MENU, rich) { vm.openAppMenu(driver.app(pkg), container) }
        }
        driver.pressEverything(TestTags.APP_MENU, rich) {
            vm.navigate(Screen.AllApps)
            vm.openAppMenu(driver.app(YOUTUBE), null, "cat_kids")
        }
        // App verrouillée avec un code parental : la déverrouiller demande le code.
        driver.pressEverything(TestTags.APP_MENU, rich.copy(kidsPin = "1234")) { vm.openAppMenu(driver.app(GAME), HomeContainer.Dock) }
    }

    @Test
    fun menu_d_app_pages_rangee_et_dossier() {
        listOf(AppMenuPage.PICK_ROW, AppMenuPage.PICK_FOLDER).forEach { page ->
            driver.pressEverything(TestTags.APP_MENU, rich) {
                vm.openAppMenu(driver.app(NETFLIX), HomeContainer.Dock)
                vm.showAppMenuPage(page)
            }
            driver.pressEverything(TestTags.APP_MENU, rich) {
                vm.openAppMenu(driver.app(PLEX), HomeContainer.Folder("folder_dock"))
                vm.showAppMenuPage(page)
            }
        }
    }

    @Test
    fun dossier_ouvert() {
        driver.pressEverything(TestTags.FOLDER, rich) { vm.openFolder("folder_dock") }
        driver.pressEverything(TestTags.FOLDER, rich, long = true) { vm.openFolder("folder_dock") }
        driver.pressEverything(TestTags.FOLDER, rich.copy(hiddenApps = setOf(PLEX, Fixtures.VLC))) { vm.openFolder("folder_dock") }
    }

    @Test
    fun selecteur_d_apps_pour_chaque_cible() {
        listOf(
            AppPickerTarget.Container(HomeContainer.Dock),
            AppPickerTarget.Container(HomeContainer.Row("row_line")),
            AppPickerTarget.Container(HomeContainer.Folder("folder_dock")),
            AppPickerTarget.Category("cat_kids"),
        ).forEach { target ->
            driver.pressEverything(TestTags.PICKER, rich) { vm.openPicker(target) }
        }
    }

    @Test
    fun saisie_d_un_nom() {
        driver.pressEverything(TestTags.RENAME, rich) { vm.renameApp(driver.app(NETFLIX)) }
        driver.typeEverywhere(TestTags.RENAME, rich, "Séries") { vm.renameRow("row_line") }
        driver.typeEverywhere(TestTags.RENAME, rich, "Dessins animés") { vm.renameFolder("folder_dock") }
        driver.typeEverywhere(TestTags.RENAME, rich, "Sport") { vm.createCategory() }
        driver.typeEverywhere(TestTags.RENAME, rich, "Famille") { vm.renameCategory("cat_kids") }
        driver.typeEverywhere(TestTags.RENAME, rich, "Films") { vm.renameApp(driver.app(YOUTUBE)) }
    }

    @Test
    fun apparence_d_une_app() {
        driver.pressEverything(TestTags.APPEARANCE, rich) { vm.openAppearance(driver.app(PHOTOS)) }
        driver.pressEverything(TestTags.APPEARANCE, rich) { vm.openAppearance(driver.app(NETFLIX)) }
        listOf(driver.string(R.string.common_from_phone), driver.string(R.string.common_on_tv)).forEach { tab ->
            driver.pressEverything(TestTags.TILE_PICKER, rich) {
                vm.openAppearance(driver.app(PHOTOS))
                compose.waitForIdle()
                driver.press(driver.string(R.string.appearance_choose_image))
                driver.press(tab)
            }
        }
    }

    @Test
    fun clavier_du_code_pin() {
        driver.pressEverything(TestTags.PIN, rich.copy(kidsPin = "1234")) { vm.changePin() }
        driver.pressEverything(TestTags.PIN, rich) { vm.requestKidsMode(true) }
        driver.reset(rich.copy(kidsPin = "1234"))
        vm.removePin()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.PIN).assertExists()
    }
}
