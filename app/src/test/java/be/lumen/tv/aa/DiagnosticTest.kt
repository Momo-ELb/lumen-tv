package be.lumen.tv.aa

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import be.lumen.tv.ui.Screen
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.annotation.Config

/** Diagnostic temporaire : quel écran bloque le rendu sous Robolectric. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DiagnosticTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    private fun visit(screen: Screen) {
        driver.reset(rich)
        System.err.println("[diag] navigate $screen")
        vm.navigate(screen)
        System.err.println("[diag] waitForIdle $screen")
        compose.waitForIdle()
        System.err.println("[diag] ok $screen")
    }

    @Test fun a1_settings() = visit(Screen.Settings)
    @Test fun a2_all_apps() = visit(Screen.AllApps)
    @Test fun a3_remap() = visit(Screen.Remap)
    @Test fun a4_edit_home() = visit(Screen.EditHome)
    @Test fun a5_assign() = visit(Screen.Assign("demo:hdmi1"))
    @Test fun a6_decoration() = visit(Screen.Decoration)

    @Test
    fun a7_new_intent() {
        driver.reset(rich)
        val m = MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }
        System.err.println("[diag] invoke onNewIntent")
        m.invoke(compose.activity, Intent(compose.activity, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SETTINGS))
        System.err.println("[diag] waitForIdle after intent")
        compose.waitForIdle()
        System.err.println("[diag] ok intent")
    }
}
