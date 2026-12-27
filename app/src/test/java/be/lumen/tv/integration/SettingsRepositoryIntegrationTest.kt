package be.lumen.tv.integration

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.WallpaperChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Intégration avec le vrai DataStore (Robolectric) : ce qui est écrit est relu à l'identique. */
@RunWith(AndroidJUnit4::class)
class SettingsRepositoryIntegrationTest {

    private val repo = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Before
    fun reset() = runTest { repo.update { AppSettings() } }

    @Test
    fun les_reglages_sont_relus_apres_ecriture() = runTest {
        repo.update {
            it.copy(
                assignments = mapOf("hdmi1" to InputAssignment(DeviceType.PS5, customName = "Salon", imagePath = "/x.jpg")),
                wallpaper = WallpaperChoice.Uploaded("/photos/a.jpg"),
                dimPercent = 40,
                kidsPin = "1234",
                keyMappings = listOf(KeyMapping(3, short = KeyAction.LumenHome, long = KeyAction.Hdmi(2))),
            )
        }
        val s = repo.settings.first()
        assertEquals("Salon", s.assignments.getValue("hdmi1").customName)
        assertEquals("/x.jpg", s.assignments.getValue("hdmi1").imagePath)
        assertEquals(WallpaperChoice.Uploaded("/photos/a.jpg"), s.wallpaper)
        assertEquals(40, s.dimPercent)
        assertEquals("1234", s.kidsPin)
        assertEquals(KeyAction.Hdmi(2), s.keyMappings.single().long)
    }

    @Test
    fun sans_donnees_les_valeurs_par_defaut_s_appliquent() = runTest {
        val s = repo.settings.first()
        assertEquals(AppSettings().dimPercent, s.dimPercent)
        assertEquals(AppSettings().wallpaper, s.wallpaper)
    }
}
