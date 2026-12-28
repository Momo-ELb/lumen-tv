package be.lumen.tv.e2e

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import android.view.KeyEvent
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import be.lumen.tv.MainActivity
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.TestTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import org.junit.Test

/**
 * Tests end-to-end sur un émulateur Android TV : l'app réelle (Hilt, DataStore, PackageManager)
 * est lancée et pilotée comme avec la télécommande.
 */
@HiltAndroidTest
class HomeEndToEndTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    /** Les tuiles Compose for TV ne réagissent pas au toucher : on déclenche leur action « clic » (OK). */
    private fun ok(tag: String) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    @Test
    fun accueil_affiche_les_sources_et_le_dock() {
        compose.onNodeWithTag(TestTags.HOME).assertExists()
        compose.onNodeWithTag(TestTags.DOCK).assertExists()
    }

    @Test
    fun reglages_rapides_s_ouvrent_depuis_l_accueil_et_retour_revient() {
        ok(TestTags.OPEN_SETTINGS)
        compose.onNodeWithTag(TestTags.SETTINGS).assertExists()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.HOME).assertExists()
    }

    @Test
    fun la_veille_de_lumen_se_ferme_a_la_premiere_touche() {
        compose.activityRule.scenario.onActivity { ViewModelProvider(it)[MainViewModel::class.java].startScreensaver() }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SCREENSAVER).assertExists()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SCREENSAVER).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.HOME).assertExists()
    }

    @Test
    fun modifier_l_accueil_s_ouvre_depuis_l_accueil() {
        ok(TestTags.OPEN_EDIT_HOME)
        compose.onNodeWithTag(TestTags.EDIT_HOME).assertExists()
    }

    @Test
    fun appareils_et_minuteur_s_ouvrent_et_retour_revient() {
        listOf(Screen.Devices to TestTags.DEVICES_SCREEN, Screen.Timer to TestTags.TIMER_SCREEN, Screen.House to TestTags.HOUSE_SCREEN).forEach { (screen, tag) ->
            compose.activityRule.scenario.onActivity { ViewModelProvider(it)[MainViewModel::class.java].navigate(screen) }
            compose.waitForIdle()
            compose.onNodeWithTag(tag).assertExists()
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.onNodeWithTag(TestTags.HOME).assertExists()
        }
    }
}
