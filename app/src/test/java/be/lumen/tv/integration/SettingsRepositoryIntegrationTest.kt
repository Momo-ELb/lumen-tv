package be.lumen.tv.integration

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.TileShape
import be.lumen.tv.model.UserCategory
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
    fun la_mise_en_page_et_les_reglages_d_apps_sont_relus() = runTest {
        val layout = HomeLayout.default(listOf("com.netflix"))
            .addRow(HomeRow("films", RowKind.APPS, title = "Films", items = listOf(HomeItem.App("com.plex", big = true))))
        repo.update {
            it.copy(
                homeLayout = layout,
                appCustom = mapOf("com.plex" to AppCustom(name = "Plex salon", shape = TileShape.CAPSULE)),
                hiddenApps = setOf("com.cachee"),
                lockedApps = setOf("com.plex"),
                lockedInputs = setOf("hdmi3"),
                userCategories = listOf(UserCategory("c1", "Enfants", listOf("com.youtube.kids"))),
                lastApp = "com.plex",
                lastInput = "hdmi1",
            )
        }
        val s = repo.settings.first()
        assertEquals(layout, s.homeLayout)
        assertEquals("Plex salon", s.custom("com.plex").name)
        assertEquals(setOf("com.cachee"), s.hiddenApps)
        assertEquals(setOf("com.plex"), s.lockedApps)
        assertEquals(setOf("hdmi3"), s.lockedInputs)
        assertEquals("Enfants", s.userCategories.single().name)
        assertEquals("com.plex", s.lastApp)
        assertEquals("hdmi1", s.lastInput)
    }

    @Test
    fun sans_donnees_les_valeurs_par_defaut_s_appliquent() = runTest {
        val s = repo.settings.first()
        assertEquals(AppSettings().dimPercent, s.dimPercent)
        assertEquals(AppSettings().wallpaper, s.wallpaper)
    }
}
