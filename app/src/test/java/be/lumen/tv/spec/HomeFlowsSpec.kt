package be.lumen.tv.spec

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.TestTags
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Spécification — Parcours complets à la télécommande, sur la vraie app.
 *
 * Étant donné l'accueil complet (Fixtures.richSettings),
 * quand on renomme, déplace, verrouille ou navigue avec Retour, alors l'accueil et les réglages suivent.
 */
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class HomeFlowsSpec : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    private fun pinKey(digit: Char) {
        compose.onNode(hasContentDescription(digit.toString()) and hasAnyAncestor(hasTestTag(TestTags.PIN)))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun typePin(code: String) = code.forEach(::pinKey)

    private fun back() {
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
    }

    @Test
    fun quand_on_renomme_une_rangee_au_clavier_alors_l_accueil_affiche_le_nouveau_titre() {
        driver.reset(rich)
        vm.renameRow("row_line")
        compose.waitForIdle()
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(TestTags.RENAME)))
        field.performTextReplacement("  Séries  ")
        field.performImeAction()
        driver.waitFor { vm.settings.value.homeLayout.row("row_line")?.title == "Séries" }
        assertNull(vm.rename.value)
        assertTrue(driver.shows("SÉRIES"))
    }

    @Test
    fun quand_on_redonne_son_nom_d_origine_a_une_app_alors_le_nom_perso_disparait() {
        driver.reset(rich)
        vm.renameApp(driver.app(Fixtures.NETFLIX))
        compose.waitForIdle()
        driver.press(driver.string(R.string.rename_reset))
        driver.waitFor { vm.settings.value.custom(Fixtures.NETFLIX).name.isEmpty() }
    }

    @Test
    fun quand_on_deplace_une_rangee_avec_les_fleches_alors_l_ordre_change() {
        driver.reset(rich)
        vm.navigate(Screen.EditHome)
        compose.waitForIdle()
        val before = vm.settings.value.homeLayout.rows.map { it.id }
        driver.longPress("Vidéo")
        val row = compose.onAllNodes(hasText("Vidéo") and hasAnyAncestor(hasTestTag(TestTags.EDIT_HOME)))[0]
        row.performSemanticsAction(SemanticsActions.RequestFocus)
        row.performKeyInput { pressKey(Key.DirectionDown) }
        driver.waitFor { vm.settings.value.homeLayout.rows.map { it.id } != before }
        val after = vm.settings.value.homeLayout.rows.map { it.id }
        assertEquals(before.indexOf("row_line") + 1, after.indexOf("row_line"))
        row.performKeyInput { pressKey(Key.DirectionUp) }
        driver.waitFor { vm.settings.value.homeLayout.rows.map { it.id } == before }
        row.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
    }

    @Test
    fun quand_on_active_le_mode_enfants_au_pave_alors_les_ecrans_demandent_le_code() {
        driver.reset(rich)
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        vm.requestKidsMode(true)
        compose.waitForIdle()
        typePin("1234")
        assertTrue(driver.shows(driver.string(R.string.pin_title_confirm)))
        typePin("1234")
        driver.waitFor { vm.settings.value.kidsMode && vm.settings.value.kidsPin == "1234" }

        back()
        assertEquals(Screen.Home, vm.screen.value)
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        typePin("0000")
        assertTrue(driver.shows(driver.string(R.string.pin_wrong)))
        pinKey('1')
        compose.onNode(hasContentDescription(driver.string(R.string.pin_backspace)) and hasAnyAncestor(hasTestTag(TestTags.PIN)))
            .performSemanticsAction(SemanticsActions.OnClick)
        typePin("1234")
        driver.waitFor { vm.screen.value == Screen.Settings }
    }

    @Test
    fun quand_le_code_de_confirmation_differe_alors_il_faut_recommencer() {
        driver.reset(rich)
        vm.requestKidsMode(true)
        compose.waitForIdle()
        typePin("1234")
        typePin("9999")
        assertTrue(driver.shows(driver.string(R.string.pin_mismatch)))
        assertFalse(vm.settings.value.kidsMode)
    }

    @Test
    fun retour_ferme_d_abord_les_fenetres_puis_revient_a_l_accueil() {
        driver.reset(rich)
        vm.navigate(Screen.AllApps)
        vm.openAppMenu(driver.app(Fixtures.NETFLIX), HomeContainer.Dock)
        vm.showAppMenuPage(be.lumen.tv.ui.AppMenuPage.PICK_ROW)
        compose.waitForIdle()
        back()
        assertNotNull("la page principale du menu revient d'abord", vm.appMenu.value)
        back()
        assertNull(vm.appMenu.value)
        back()
        assertEquals(Screen.Home, vm.screen.value)

        vm.openFolder("folder_dock")
        vm.openPicker(be.lumen.tv.ui.AppPickerTarget.Container(HomeContainer.Dock))
        vm.renameFolder("folder_dock")
        vm.openAppearance(driver.app(Fixtures.PHOTOS))
        compose.waitForIdle()
        repeat(4) { back() }
        assertFalse(vm.hasOverlay)
        assertFalse("Retour sur l'accueil ne fait rien", vm.back())
    }

    @Test
    fun les_chiffres_de_la_telecommande_basculent_sur_l_entree_ou_tapent_le_code() {
        driver.reset(rich.copy(kidsPin = "1234"))
        val activity = compose.activity
        activity.onKeyDown(KeyEvent.KEYCODE_2, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_2))
        compose.waitForIdle()

        vm.changePin()
        compose.waitForIdle()
        activity.onKeyDown(KeyEvent.KEYCODE_NUMPAD_1, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_NUMPAD_1))
        activity.onKeyDown(KeyEvent.KEYCODE_5, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5))
        assertEquals("15", vm.pin.value?.input)
        activity.onKeyDown(KeyEvent.KEYCODE_DEL, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        assertEquals("1", vm.pin.value?.input)
        activity.onKeyDown(KeyEvent.KEYCODE_DPAD_UP, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP))
        activity.onUserInteraction()
        assertFalse(vm.idle.value)
    }

    @Test
    fun un_intent_ouvre_l_ecran_demande() {
        driver.reset(rich)
        val onNewIntent = MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }
        val targets = mapOf(
            MainActivity.OPEN_SETTINGS to Screen.Settings,
            MainActivity.OPEN_DECORATION to Screen.Decoration,
            MainActivity.OPEN_APPS to Screen.AllApps,
            MainActivity.OPEN_REMAP to Screen.Remap,
            MainActivity.OPEN_HOME to Screen.Home,
        )
        targets.forEach { (target, screen) ->
            onNewIntent.invoke(compose.activity, Intent(compose.activity, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, target))
            compose.waitForIdle()
            assertEquals(screen, vm.screen.value)
        }
        vm.navigate(Screen.Settings)
        onNewIntent.invoke(compose.activity, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        compose.waitForIdle()
        assertEquals(Screen.Home, vm.screen.value)
        compose.onNodeWithTag(TestTags.HOME).assertExists()
    }
}
