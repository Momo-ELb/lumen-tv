package be.lumen.tv.ui

import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.data.gallery.PexelsRepository
import be.lumen.tv.data.gallery.PhotoServerRepository
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.ImmichConfig
import be.lumen.tv.model.PhotoServers
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WebDavConfig
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/** v0.7 avec la vraie app : onglets Pexels, Album, Encadrement, Veille, vidéos du téléphone, veille de Lumen. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class V07ScreensTest : LumenAppTest() {

    private val http = FakeGallery.http()

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @BindValue
    @JvmField
    val pexels: PexelsRepository = FakeGallery.pexels(http)

    @BindValue
    @JvmField
    val servers: PhotoServerRepository = FakeGallery.servers(http)

    private val withKey get() = rich.copy(pexelsKey = FakeGallery.KEY)
    private val configured = PhotoServers(
        ImmichConfig(FakeGallery.IMMICH_URL, FakeGallery.IMMICH_KEY),
        WebDavConfig(FakeGallery.DAV_URL, "momo", "secret"),
    )

    private fun openTab(tab: Int): () -> Unit = {
        vm.navigate(Screen.Decoration)
        compose.waitForIdle()
        driver.press(driver.string(tab))
    }

    private fun videoFile(): File =
        File(context.filesDir, "phone_videos").apply { mkdirs() }.let { File(it, "clip.mp4") }.apply { writeBytes(ByteArray(64)) }

    @Test
    fun pexels_sans_cle_puis_saisie_de_la_cle() {
        driver.reset(rich)
        openTab(R.string.deco_tab_pexels)()
        assertTrue(driver.shows(driver.string(R.string.pexels_key_explain)))
        driver.press(driver.string(R.string.pexels_key_enter))
        compose.onNodeWithTag(TestTags.FIELD_DIALOG).assertExists()
        assertTrue(vm.field.value!!.secret)
        val open: () -> Unit = {
            openTab(R.string.deco_tab_pexels)()
            driver.press(driver.string(R.string.pexels_key_enter))
        }
        driver.pressEverything(TestTags.FIELD_DIALOG, rich, open = open)
        driver.typeEverywhere(TestTags.FIELD_DIALOG, rich, FakeGallery.KEY, open = open)
        // La clé enregistrée lance la sélection du moment.
        vm.editPexelsKey()
        compose.waitForIdle()
        vm.saveField(FakeGallery.KEY)
        driver.waitFor { vm.settings.value.pexelsKey == FakeGallery.KEY && vm.pexels.value.photos.isNotEmpty() }
    }

    @Test
    fun pexels_photos_videos_themes_couleurs() {
        driver.reset(withKey)
        openTab(R.string.deco_tab_pexels)()
        driver.waitFor { vm.pexels.value.photos.isNotEmpty() }
        compose.onNodeWithTag(TestTags.PEXELS_GRID).assertExists()
        assertTrue(driver.shows(driver.string(R.string.pexels_attribution)))
        assertTrue(driver.shows(driver.string(R.string.pexels_remaining, 180)))
        driver.pressEverything(TestTags.DECORATION, withKey, open = openTab(R.string.deco_tab_pexels))

        // Vidéos : la vidéo choisie est téléchargée puis devient le fond.
        driver.reset(withKey)
        openTab(R.string.deco_tab_pexels)()
        driver.press(driver.string(R.string.pexels_videos))
        driver.waitFor { vm.pexels.value.videos.isNotEmpty() }
        driver.press("Sam Wave")
        driver.waitFor { vm.settings.value.wallpaper is WallpaperChoice.Video }
        // Erreur de clé : message et bouton Réessayer.
        driver.reset(rich.copy(pexelsKey = "mauvaise"))
        openTab(R.string.deco_tab_pexels)()
        vm.pexelsSearch()
        driver.waitFor { driver.shows(driver.string(R.string.pexels_error_key)) }
        driver.press(driver.string(R.string.common_retry))
    }

    @Test
    fun album_immich_et_webdav() {
        val immich = rich.copy(servers = configured, album = AlbumSettings(AlbumSource.IMMICH, "a1", "Vacances"))
        driver.pressEverything(TestTags.DECORATION, immich, open = openTab(R.string.deco_tab_album))
        driver.reset(immich)
        openTab(R.string.deco_tab_album)()
        driver.press(driver.string(R.string.immich_load_albums))
        driver.waitFor { vm.serverBrowse.value.immichAlbums.isNotEmpty() }
        driver.press(driver.string(R.string.album_folder_count, "Famille", 0))
        driver.waitFor { vm.settings.value.album.folder == "a2" }

        val dav = rich.copy(servers = configured, album = AlbumSettings(AlbumSource.WEBDAV))
        driver.pressEverything(TestTags.DECORATION, dav, open = openTab(R.string.deco_tab_album))
        driver.reset(dav)
        openTab(R.string.deco_tab_album)()
        driver.press(driver.string(R.string.dav_browse))
        driver.waitFor { vm.serverBrowse.value.dav?.folders?.isNotEmpty() == true }
        driver.press("Photos")
        driver.waitFor { vm.serverBrowse.value.dav?.path == "Photos" }
        driver.press(compose.activity.resources.getQuantityString(R.plurals.dav_use_folder, 2, 2))
        driver.waitFor { vm.settings.value.album.folder == "Photos" }
        driver.press(driver.string(R.string.dav_up))
        driver.waitFor { vm.serverBrowse.value.dav?.path == "" }

        // Sans serveur ni permission : textes d'aide.
        driver.pressEverything(TestTags.DECORATION, rich.copy(album = AlbumSettings(AlbumSource.TV_FOLDER)), open = openTab(R.string.deco_tab_album))
        driver.reset(rich.copy(album = AlbumSettings(AlbumSource.IMMICH)))
        openTab(R.string.deco_tab_album)()
        assertTrue(driver.shows(driver.string(R.string.server_not_set)))
    }

    @Test
    fun album_comme_fond_et_encadrement_sur_l_accueil() {
        Fixtures.image(File(context.filesDir, "phone_photos"), "photo-2.png")
        driver.reset(rich.copy(wallpaper = WallpaperChoice.Album, album = AlbumSettings(AlbumSource.PHONE_PHOTOS, intervalMinutes = 1)))
        vm.reloadAlbum()
        driver.waitFor { vm.albumImages.value.size >= 2 }
        compose.onNodeWithTag(TestTags.HOME).assertExists()

        val framed = rich.copy(wallpaper = WallpaperChoice.BuiltIn("montagne"), art = ArtFrame(FrameStyle.GOLD, 8, plaque = true))
        driver.reset(framed)
        compose.onNodeWithTag(TestTags.ART_FRAME).assertExists()
        driver.pressEverything(TestTags.DECORATION, framed, open = openTab(R.string.deco_tab_frame))
    }

    @Test
    fun video_du_telephone_en_fond_et_onglet_veille() {
        val clip = videoFile()
        driver.reset(rich)
        openTab(R.string.common_from_phone)()
        // Titre de section en majuscules : on attend la vignette de la vidéo.
        driver.waitFor { driver.shows(clip.name) }
        driver.press(clip.name)
        driver.waitFor { vm.settings.value.wallpaper == WallpaperChoice.Video(clip.absolutePath) }
        driver.reset(rich.copy(wallpaper = WallpaperChoice.Video(clip.absolutePath)))
        compose.onNodeWithTag(TestTags.VIDEO_BACKDROP).assertExists()

        val saver = rich.copy(screensaver = ScreensaverSettings(source = ScreensaverSource.VIDEO))
        driver.pressEverything(TestTags.DECORATION, saver, open = openTab(R.string.deco_tab_screensaver))
        driver.pressEverything(TestTags.DECORATION, rich, open = openTab(R.string.deco_tab_screensaver))
        driver.reset(rich)
        openTab(R.string.common_from_phone)()
        driver.waitFor { driver.shows(clip.name) }
        driver.longPress(clip.name)
        driver.waitFor { !clip.exists() }
    }

    @Test
    fun la_veille_de_lumen_et_la_premiere_touche() {
        Fixtures.image(File(context.filesDir, "phone_photos"), "photo-3.png")
        driver.reset(rich.copy(screensaver = ScreensaverSettings(source = ScreensaverSource.PHONE_PHOTOS), art = ArtFrame(matPercent = 4)))
        driver.waitFor { vm.weather.value != null }
        vm.startScreensaver()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SCREENSAVER).assertExists()
        compose.onNodeWithTag(TestTags.WEATHER_ANIMATION).assertExists()
        val down = compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(down)
        assertTrue("fermée au relâchement", vm.screensaver.value)
        val up = compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(up)
        compose.waitForIdle()
        assertFalse(vm.screensaver.value)
        assertEquals("la touche n'a ouvert aucune entrée ni app", Screen.Home, vm.screen.value)
        // Sans focus Compose : l'activity avale la touche elle-même.
        vm.startScreensaver()
        assertTrue(compose.activity.onKeyDown(KeyEvent.KEYCODE_BACK, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(compose.activity.onKeyUp(KeyEvent.KEYCODE_BACK, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertFalse(vm.screensaver.value)
    }

    @Test
    fun horloge_au_repos_puis_veille_automatique() {
        driver.reset(rich.copy(oledProtection = true, screensaver = ScreensaverSettings(idleClock = true, autoMinutes = 5)))
        vm.onUserInteraction()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        driver.waitFor { vm.idle.value }
        compose.onNodeWithTag(TestTags.IDLE_CLOCK).assertExists()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        driver.waitFor { vm.screensaver.value }
        vm.goHome()
        assertFalse(vm.screensaver.value)
    }
}
