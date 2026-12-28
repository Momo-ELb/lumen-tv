package be.lumen.tv.ui.screensaver

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.MatColor
import be.lumen.tv.model.Weather
import be.lumen.tv.model.WeatherKind
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.TV_QUALIFIERS
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.WallpaperBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Écran de veille et fonds v0.7 rendus seuls : météo animée, diaporama encadré, vidéo. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = TV_QUALIFIERS)
class ScreensaverContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun chaque_temps_a_son_animation() {
        var code by mutableIntStateOf(0)
        compose.setContent {
            ScreensaverContent(
                source = BackdropSource.Empty,
                art = null,
                showClock = true,
                weather = Weather(5, 0, "Bruxelles", 0L, code),
                animatedWeather = true,
            )
        }
        listOf(0, 3, 45, 61, 73, 95).forEach { c ->
            code = c
            compose.waitForIdle()
            compose.onNodeWithTag(TestTags.WEATHER_ANIMATION).assertExists()
            compose.mainClock.advanceTimeBy(700)
        }
        code = -1
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.WEATHER_ANIMATION).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SCREENSAVER).assertExists()
        compose.mainClock.advanceTimeBy(61_000)
    }

    @Test
    fun diaporama_encadre_avec_plaque() {
        Fixtures.offlineImages(context)
        val images = List(3) { i ->
            GalleryImage("k$i", "https://img.test/$i.jpg", headers = if (i == 0) mapOf("x-api-key" to "k") else emptyMap(), caption = "Vacances")
        }
        compose.setContent {
            WallpaperBackdrop(
                source = BackdropSource.Slideshow(images, intervalMs = 5_000, shuffle = false),
                dimPercent = 20,
                blur = true,
                art = ArtFrame(FrameStyle.OAK, 8, MatColor.CREAM, plaque = true),
            )
        }
        compose.onNodeWithTag(TestTags.ART_FRAME).assertExists()
        assertTrue(compose.onAllNodesWithText("Vacances").fetchSemanticsNodes().isNotEmpty())
        compose.mainClock.advanceTimeBy(6_500)
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Vacances").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun image_encadree_sans_passe_partout_et_video() {
        Fixtures.offlineImages(context)
        var mode by mutableIntStateOf(0)
        compose.setContent {
            when (mode) {
                0 -> WallpaperBackdrop(
                    source = BackdropSource.Image(GalleryImage("a", "https://img.test/a.jpg", caption = "Montagne · Anna")),
                    dimPercent = 0,
                    blur = false,
                    art = ArtFrame(FrameStyle.BLACK, plaque = true),
                )
                else -> WallpaperBackdrop(source = BackdropSource.Video("/nulle/part.mp4", "Sam"), dimPercent = 30, blur = false)
            }
        }
        compose.onNodeWithTag(TestTags.ART_FRAME).assertExists()
        assertTrue(compose.onAllNodesWithText("Montagne · Anna").fetchSemanticsNodes().isNotEmpty())
        mode = 1
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.VIDEO_BACKDROP).assertExists()
    }

    @Test
    fun particules_toujours_dans_l_ecran() {
        val rain = particles(WeatherKind.RAIN)
        assertEquals(90, rain.size)
        assertEquals(70, particles(WeatherKind.SNOW).size)
        assertTrue(particles(WeatherKind.CLEAR).isEmpty())
        listOf(0f, 0.3f, 0.99f).forEach { phase -> assertTrue(rain.all { fall(it, phase) in 0f..1f }) }
        assertEquals(rain, particles(WeatherKind.STORM))
    }
}
