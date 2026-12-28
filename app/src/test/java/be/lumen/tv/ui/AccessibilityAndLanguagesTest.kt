package be.lumen.tv.ui

import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * TalkBack : sur chaque écran et chaque fenêtre, tout élément qu'on peut activer a un nom lisible (texte ou
 * contentDescription). Langues v1.0 : l'app s'ouvre en arabe de droite à gauche et en russe sans erreur de format.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class AccessibilityAndLanguagesTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    /** Éléments activables sans nom dans [tag] (position à l'écran, pour retrouver l'élément). */
    private fun unlabeled(tag: String): List<String> {
        compose.waitForIdle()
        return compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes().filter { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
            val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
            val editable = node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            (text + description + editable).isBlank()
        }.map { node ->
            val inside = node.children.flatMap { child -> child.config.map { "${it.key.name}=${it.value}" } }
            "$tag @ ${node.boundsInRoot} ${node.config.map { "${it.key.name}=${it.value}" }} $inside"
        }
    }

    private fun screen(target: Screen, tag: String): List<String> {
        driver.reset(rich.copy(house = HouseSettings(FakeGallery.HA)))
        vm.navigate(target)
        return unlabeled(tag)
    }

    @Test
    fun chaque_element_activable_a_un_nom_pour_talkback() {
        val problems = buildList {
            driver.reset(rich)
            addAll(unlabeled(TestTags.HOME))
            addAll(screen(Screen.Settings, TestTags.SETTINGS))
            addAll(screen(Screen.AllApps, TestTags.ALL_APPS))
            addAll(screen(Screen.EditHome, TestTags.EDIT_HOME))
            addAll(screen(Screen.Decoration, TestTags.DECORATION))
            addAll(screen(Screen.Appearance, TestTags.APPEARANCE_SCREEN))
            addAll(screen(Screen.Remap, TestTags.REMAP))
            addAll(screen(Screen.Search, TestTags.SEARCH))
            addAll(screen(Screen.Phone, TestTags.PHONE))
            addAll(screen(Screen.Widgets, TestTags.WIDGETS_SCREEN))
            addAll(screen(Screen.House, TestTags.HOUSE_SCREEN))
            addAll(screen(Screen.Devices, TestTags.DEVICES_SCREEN))
            addAll(screen(Screen.Timer, TestTags.TIMER_SCREEN))
            addAll(screen(Screen.About, TestTags.ABOUT_SCREEN))
            addAll(screen(Screen.Assign("demo:hdmi1"), TestTags.ASSIGN))
            driver.reset(rich.copy(kidsPin = "1234", kidsTimer = KidsTimer(endsAt = 1L, minutes = 30, finished = true)))
            addAll(unlabeled(TestTags.TIMER_DONE))
            driver.reset(rich)
            vm.askAccessibility()
            addAll(unlabeled(TestTags.DISCLOSURE))
        }
        assertTrue("éléments sans nom pour TalkBack : $problems", problems.isEmpty())
    }

    @Test
    fun la_fenetre_d_explication_precede_le_reglage_et_respecte_le_refus() {
        driver.reset(rich)
        vm.navigate(Screen.Settings)
        compose.waitForIdle()
        vm.askAccessibility()
        compose.onNodeWithTag(TestTags.DISCLOSURE).assertExists()
        assertTrue(driver.shows(driver.string(R.string.disclosure_a11y_title)))
        driver.press(driver.string(R.string.disclosure_refuse))
        compose.onNodeWithTag(TestTags.DISCLOSURE).assertDoesNotExist()
        vm.askNotificationAccess()
        assertTrue(driver.shows(driver.string(R.string.disclosure_notif_title)))
        driver.press(driver.string(R.string.disclosure_accept))
        compose.onNodeWithTag(TestTags.DISCLOSURE).assertDoesNotExist()
        driver.pressEverything(TestTags.DISCLOSURE, rich) {
            vm.askAccessibility()
            compose.waitForIdle()
        }
        driver.pressEverything(TestTags.ABOUT_SCREEN, rich) { vm.navigate(Screen.About) }
        assertTrue(driver.shows(driver.string(R.string.about_privacy_title)))
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-$TV_QUALIFIERS")
    fun en_arabe_tout_est_de_droite_a_gauche() {
        assertEquals(View.LAYOUT_DIRECTION_RTL, compose.activity.resources.configuration.layoutDirection)
        assertEquals("المصادر", driver.string(R.string.sources))
        driver.reset(rich)
        compose.onNodeWithTag(TestTags.HOME).assertExists()
        listOf(Screen.Settings, Screen.House, Screen.Timer, Screen.Devices, Screen.About).forEach { target ->
            driver.reset(rich)
            vm.navigate(target)
            compose.waitForIdle()
        }
    }

    @Test
    @Config(qualifiers = "ru-$TV_QUALIFIERS")
    fun en_russe_les_ecrans_s_affichent() {
        assertEquals("Источники", driver.string(R.string.sources))
        assertEquals(View.LAYOUT_DIRECTION_LTR, compose.activity.resources.configuration.layoutDirection)
        listOf(Screen.Home, Screen.Settings, Screen.Widgets, Screen.Decoration, Screen.Appearance).forEach { target ->
            driver.reset(rich)
            vm.navigate(target)
            compose.waitForIdle()
        }
        assertEquals("3 приложения", compose.activity.resources.getQuantityString(R.plurals.apps_count, 3, 3))
        assertEquals("5 приложений", compose.activity.resources.getQuantityString(R.plurals.apps_count, 5, 5))
    }
}
