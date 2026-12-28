package be.lumen.tv.spec

import android.app.Application
import android.provider.Settings
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainViewModel
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.LocalFolder
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.gallery.PexelsError
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.ownedViewModel
import be.lumen.tv.ui.PexelsKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.time.Duration

/**
 * Spécification v0.7 — Étant donné une clé Pexels, un serveur Immich ou WebDAV, quand on cherche, choisit ou
 * configure dans Décoration, alors le fond, l'album tournant, le mode Art et l'écran de veille suivent ;
 * la veille de Lumen démarre seule après le délai choisi et se ferme à la première touche.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class GalleryAndScreensaverSpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var wallpapers: WallpaperRepository
    private lateinit var vm: MainViewModel
    private val http: FakeHttp = FakeGallery.http()
    private val main = UnconfinedTestDispatcher()
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        FakeTvProvider.install(app)
        settings = SettingsRepository(app)
        wallpapers = WallpaperRepository(app)
        runBlocking { settings.update { AppSettings(weatherCity = "") } }
        vm = ownedViewModel(store) {
            MainViewModel(
                app, settings, InputsRepository(app), AppsRepository(app), wallpapers, Fixtures.weather,
                DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app),
                WallpaperColorsRepository(app), FakeGallery.gallery(wallpapers, http), FakeGallery.pexels(http), FakeGallery.servers(http),
                FakeGallery.widgets(http), FakeGallery.house(http), FakeGallery.devices(app, http), FakeGallery.timerAlarm(app),
            )
        }
        waitFor { vm.apps.value.size == Fixtures.apps.size }
    }

    @After
    fun tearDown() {
        vm.stopUploadServer()
        store.clear()
        Dispatchers.resetMain()
    }

    private fun waitSettings(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    private fun waitFor(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

    // ---- Pexels -----------------------------------------------------------------------------

    @Test
    fun sans_cle_pexels_rien_n_est_demande_puis_la_cle_lance_la_recherche() {
        vm.pexelsSearch(query = "mer")
        assertTrue(http.requests.isEmpty())
        assertEquals("mer", vm.pexels.value.query)

        vm.editPexelsKey()
        val field = vm.field.value
        assertNotNull(field)
        assertTrue(field!!.secret)
        assertTrue(vm.hasOverlay)
        vm.saveField("  ${FakeGallery.KEY}  ")
        assertNull(vm.field.value)
        waitSettings { it.pexelsKey == FakeGallery.KEY }
        waitFor { vm.pexels.value.photos.size == 2 }
        assertTrue(vm.pexels.value.hasMore)
        assertEquals(180, vm.pexels.value.remaining)

        vm.pexelsMore()
        waitFor { vm.pexels.value.photos.size == 4 }
        assertFalse(vm.pexels.value.hasMore)
        val requests = http.requests.size
        vm.pexelsMore()
        assertEquals("plus de page : rien", requests, http.requests.size)
    }

    @Test
    fun photo_et_video_pexels_deviennent_le_fond_avec_leur_credit() {
        runBlocking { settings.update { it.copy(pexelsKey = FakeGallery.KEY) } }
        waitSettings { it.pexelsKey.isNotBlank() }
        vm.pexelsSearch(color = "blue")
        waitFor { vm.pexels.value.photos.isNotEmpty() }
        val photo = vm.pexels.value.photos.first()
        vm.setPexelsPhoto(photo)
        val web = waitSettings { it.wallpaper is WallpaperChoice.Web }.wallpaper as WallpaperChoice.Web
        assertEquals("Anna K. · Pexels", web.credit)
        assertEquals(photo.full, web.url)

        vm.pexelsSearch(kind = PexelsKind.VIDEOS)
        waitFor { vm.pexels.value.videos.isNotEmpty() }
        vm.setPexelsVideo(vm.pexels.value.videos.first())
        val video = waitSettings { it.wallpaper is WallpaperChoice.Video }.wallpaper as WallpaperChoice.Video
        assertEquals("Sam Wave · Pexels", video.credit)
        assertTrue(File(video.uri).exists())
        waitFor { vm.pexels.value.downloading == null }
        assertTrue(vm.backdropSource(vm.settings.value, emptyList()) is BackdropSource.Video)

        // Téléchargement impossible : le fond ne change pas.
        http.downloadBytes = null
        vm.setPexelsVideo(vm.pexels.value.videos.first().copy(id = 99))
        waitFor { vm.pexels.value.downloading == null }
        assertEquals(video, vm.settings.value.wallpaper)
    }

    @Test
    fun une_cle_refusee_s_affiche_et_la_recherche_s_edite() {
        vm.setPexelsKey("mauvaise")
        waitFor { vm.pexels.value.error == PexelsError.BAD_KEY }
        vm.editPexelsQuery()
        vm.saveField("montagne")
        assertEquals("montagne", vm.pexels.value.query)
    }

    // ---- Saisie depuis le téléphone -----------------------------------------------------------

    @Test
    fun un_texte_tape_sur_le_telephone_remplit_le_champ_ouvert() {
        vm.editField("Champ", "", onSave = {})
        vm.startUploadServer(UploadTarget.FIELD)
        val ready = vm.upload.value as? UploadState.Ready
        assumeTrue("pas d'adresse réseau locale sur cette machine", ready != null)
        val (code, _) = post(ready!!.url, "/text", "https://photos.test")
        assertEquals(200, code)
        waitFor { vm.fieldPhoneText.value == "https://photos.test" }
        assertTrue(vm.back())
        assertNull(vm.field.value)
        assertEquals("le serveur s'arrête avec le champ", UploadState.Stopped, vm.upload.value)
    }

    private fun post(readyUrl: String, path: String, body: String): Pair<Int, String> {
        val uri = URI(readyUrl)
        val token = readyUrl.substringAfter("t=")
        val c = URL("http://127.0.0.1:${uri.port}$path?t=$token").openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray()) }
            c.responseCode to (c.inputStream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    // ---- Album tournant et serveurs ----------------------------------------------------------

    @Test
    fun album_immich_configure_depuis_les_champs() {
        vm.editImmichUrl()
        vm.saveField(FakeGallery.IMMICH_URL)
        waitSettings { it.servers.immich.url == FakeGallery.IMMICH_URL }
        vm.editImmichKey()
        assertTrue(vm.field.value!!.secret)
        vm.saveField(FakeGallery.IMMICH_KEY)
        waitSettings { it.servers.immich.configured }
        waitFor { vm.serverBrowse.value.immichAlbums.size == 2 }
        vm.chooseImmichAlbum(vm.serverBrowse.value.immichAlbums.first())
        val album = waitSettings { it.album.source == AlbumSource.IMMICH }.album
        assertEquals("Vacances", album.folderLabel)
        waitFor { vm.albumImages.value.size == 2 }
        vm.useAlbumAsWallpaper()
        waitSettings { it.wallpaper == WallpaperChoice.Album }
        assertTrue(vm.backdropSource(vm.settings.value, vm.albumImages.value) is BackdropSource.Slideshow)

        // Clé refusée : l'erreur s'affiche.
        vm.loadImmichAlbums(vm.settings.value.servers.immich.copy(apiKey = "faux"))
        waitFor { vm.serverBrowse.value.error == ServerError.AUTH }
    }

    @Test
    fun album_webdav_parcouru_puis_choisi() {
        vm.editDavUrl()
        vm.saveField(FakeGallery.DAV_URL)
        waitSettings { it.servers.webdav.url == FakeGallery.DAV_URL }
        waitFor { vm.serverBrowse.value.dav?.folders?.size == 2 }
        vm.editDavUser()
        vm.saveField("momo")
        waitSettings { it.servers.webdav.user == "momo" }
        vm.editDavPassword()
        vm.saveField("secret")
        waitSettings { it.servers.webdav.password == "secret" }
        vm.davOpen("Photos")
        waitFor { vm.serverBrowse.value.dav?.path == "Photos" }
        vm.chooseDavFolder("Photos")
        waitSettings { it.album.source == AlbumSource.WEBDAV && it.album.folder == "Photos" }
        waitFor { vm.albumImages.value.size == 2 }
        vm.davOpen("Absent")
        waitFor { vm.serverBrowse.value.error == ServerError.NOT_FOUND }
    }

    @Test
    fun album_vide_previent_et_dossier_de_la_tv() {
        vm.chooseTvFolder(LocalFolder("7", "Camera", 3))
        val s = waitSettings { it.album.source == AlbumSource.TV_FOLDER }
        assertEquals("Camera", s.album.folderLabel)
        assertTrue(vm.localFolders().isEmpty())
        vm.setAlbum(s.album.copy(intervalMinutes = 15, shuffle = false))
        waitSettings { it.album.intervalMinutes == 15 }
        waitFor { vm.albumImages.value.isEmpty() }
        vm.useAlbumAsWallpaper()
        waitFor { vm.message.value != null }
    }

    // ---- Vidéos du téléphone, mode Art, écran de veille ----------------------------------------

    @Test
    fun une_video_du_telephone_en_fond_puis_supprimee() {
        val file = File(wallpapers.videosDir, "clip.mp4").apply { writeBytes(ByteArray(32)) }
        vm.setVideoWallpaper(file)
        waitSettings { it.wallpaper == WallpaperChoice.Video(file.absolutePath) }
        vm.deleteVideo(file)
        waitSettings { it.wallpaper !is WallpaperChoice.Video }
        assertFalse(file.exists())
    }

    @Test
    fun mode_art_et_reglages_de_la_veille() {
        vm.setArt(ArtFrame(style = FrameStyle.OAK, matPercent = 8, plaque = true))
        waitSettings { it.art.style == FrameStyle.OAK }
        val saver = ScreensaverSettings(source = ScreensaverSource.PHONE_PHOTOS, idleClock = true, autoMinutes = 5)
        vm.setScreensaver(saver)
        waitSettings { it.screensaver == saver }
        assertTrue(vm.screensaverSource(vm.settings.value, emptyList()) is BackdropSource)
        vm.openDreamSettings()
        assertEquals(Settings.ACTION_DREAM_SETTINGS, shadowOf(app).nextStartedActivity?.action)
    }

    @Test
    fun la_veille_de_lumen_demarre_apres_le_delai_et_se_ferme_a_la_premiere_touche() {
        vm.startScreensaver()
        assertTrue(vm.screensaver.value)
        vm.dismissScreensaver()
        assertFalse(vm.screensaver.value)

        // Délai « jamais » : rien ne démarre.
        vm.onUserInteraction()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(31))
        main.scheduler.advanceTimeBy(30_000)
        assertFalse(vm.screensaver.value)

        vm.setScreensaver(ScreensaverSettings(autoMinutes = 5))
        waitSettings { it.screensaver.autoMinutes == 5 }
        vm.onUserInteraction()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(6))
        main.scheduler.advanceTimeBy(30_000)
        assertTrue(vm.screensaver.value)
        vm.onUserInteraction()
        assertTrue("la touche est avalée puis ferme la veille au relâchement", vm.screensaver.value)
        vm.dismissScreensaver()
        assertFalse(vm.screensaver.value)
    }
}
