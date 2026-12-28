package be.lumen.tv.data.gallery

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.ImmichConfig
import be.lumen.tv.model.PhotoServers
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WebDavConfig
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Ce que montrent le fond d'écran et la veille selon le choix ; photos de l'album selon leur source. */
@RunWith(AndroidJUnit4::class)
class GalleryRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val wallpapers = WallpaperRepository(context)
    private val gallery = FakeGallery.gallery(wallpapers)
    private lateinit var photo: File
    private lateinit var video: File

    @Before
    fun setUp() {
        wallpapers.uploadsDir.listFiles()?.forEach { it.delete() }
        wallpapers.videosDir.listFiles()?.forEach { it.delete() }
        photo = Fixtures.image(wallpapers.uploadsDir, "photo.png")
        video = File(wallpapers.videosDir, "clip.mp4").apply { writeBytes(ByteArray(64)) }
    }

    private fun images(n: Int) = List(n) { GalleryImage("k$it", "https://img.test/$it.jpg") }

    @Test
    fun fond_selon_le_choix() {
        fun source(choice: WallpaperChoice, album: List<GalleryImage> = emptyList()) =
            gallery.wallpaperSource(AppSettings(wallpaper = choice), album)

        assertEquals(BackdropSource.Empty, source(WallpaperChoice.None))
        val builtIn = source(WallpaperChoice.BuiltIn("montagne")) as BackdropSource.Image
        val catalog = wallpapers.builtInById("montagne")!!
        assertEquals(catalog.url, builtIn.image.data)
        assertTrue(builtIn.image.caption.startsWith(catalog.title))
        assertEquals(BackdropSource.Empty, source(WallpaperChoice.BuiltIn("inconnu")))
        assertEquals(photo, (source(WallpaperChoice.Uploaded(photo.absolutePath)) as BackdropSource.Image).image.data)
        assertEquals(BackdropSource.Empty, source(WallpaperChoice.Uploaded("/nulle/part.png")))
        val web = source(WallpaperChoice.Web("https://img.test/a.jpg", "Anna · Pexels")) as BackdropSource.Image
        assertEquals("Anna · Pexels", web.image.caption)
        assertEquals(BackdropSource.Video(video.absolutePath, "Sam"), source(WallpaperChoice.Video(video.absolutePath, "Sam")))
        assertEquals(BackdropSource.Empty, source(WallpaperChoice.Video("/nulle/part.mp4")))
        assertTrue(source(WallpaperChoice.Video("https://videos.test/a.mp4")) is BackdropSource.Video)
        assertEquals(BackdropSource.Empty, source(WallpaperChoice.Album))
        assertTrue(source(WallpaperChoice.Album, images(1)) is BackdropSource.Image)
        val show = source(WallpaperChoice.Album, images(3)) as BackdropSource.Slideshow
        assertEquals(3, show.images.size)
        assertEquals(AlbumSettings().intervalMs, show.intervalMs)
    }

    @Test
    fun veille_selon_sa_source() {
        val base = AppSettings(wallpaper = WallpaperChoice.BuiltIn("montagne"))
        fun saver(source: ScreensaverSource, video: String = "", s: AppSettings = base, album: List<GalleryImage> = images(2)) =
            gallery.screensaverSource(s.copy(screensaver = ScreensaverSettings(source = source, video = video)), album)

        assertTrue(saver(ScreensaverSource.WALLPAPER) is BackdropSource.Image)
        assertTrue(saver(ScreensaverSource.ALBUM) is BackdropSource.Slideshow)
        assertEquals(photo, (saver(ScreensaverSource.PHONE_PHOTOS) as BackdropSource.Image).image.data)
        assertEquals(BackdropSource.Video(video.absolutePath), saver(ScreensaverSource.VIDEO))
        assertEquals(BackdropSource.Video(video.absolutePath), saver(ScreensaverSource.VIDEO, video = "/plus/la.mp4"))
        val wallVideo = base.copy(wallpaper = WallpaperChoice.Video("https://videos.test/b.mp4"))
        assertEquals(BackdropSource.Video("https://videos.test/b.mp4"), saver(ScreensaverSource.VIDEO, s = wallVideo))
        video.delete()
        assertTrue("sans vidéo : le fond", saver(ScreensaverSource.VIDEO) is BackdropSource.Image)
    }

    @Test
    fun photos_de_l_album_selon_la_source() = runBlocking {
        val none = PhotoServers()
        assertEquals(listOf(photo), gallery.albumImages(AlbumSettings(AlbumSource.PHONE_PHOTOS), none).map { it.data })
        assertTrue(gallery.albumImages(AlbumSettings(AlbumSource.TV_FOLDER), none).isEmpty())
        assertTrue(gallery.albumImages(AlbumSettings(AlbumSource.TV_FOLDER, "42"), none).isEmpty())
        assertTrue("Immich pas configuré", gallery.albumImages(AlbumSettings(AlbumSource.IMMICH, "a1"), none).isEmpty())
        val servers = PhotoServers(
            ImmichConfig(FakeGallery.IMMICH_URL, FakeGallery.IMMICH_KEY),
            WebDavConfig(FakeGallery.DAV_URL, "momo", "x"),
        )
        assertEquals(2, gallery.albumImages(AlbumSettings(AlbumSource.IMMICH, "a1"), servers).size)
        assertTrue("album Immich pas choisi", gallery.albumImages(AlbumSettings(AlbumSource.IMMICH), servers).isEmpty())
        assertEquals(2, gallery.albumImages(AlbumSettings(AlbumSource.WEBDAV, "Photos"), servers).size)
        assertTrue("WebDAV pas configuré", gallery.albumImages(AlbumSettings(AlbumSource.WEBDAV), none).isEmpty())
        assertTrue("dossier introuvable : vide", gallery.albumImages(AlbumSettings(AlbumSource.WEBDAV, "Absent"), servers).isEmpty())
    }

    @Test
    fun videos_pexels_gardees_et_dossiers_de_la_tv() {
        val dir = wallpapers.webVideosDir
        dir.listFiles()?.forEach { it.delete() }
        val files = (1..5).map { i -> File(dir, "pexels_$i.mp4").apply { writeBytes(ByteArray(8)); setLastModified(1_000L * i) } }
        val partial = File(dir, "pexels_9.mp4.part").apply { writeBytes(ByteArray(8)) }
        wallpapers.cleanupWebVideos(keep = files.first().absolutePath)
        val left = dir.listFiles()!!.map { it.name }.toSet()
        assertTrue(left.containsAll(listOf("pexels_1.mp4", "pexels_5.mp4", "pexels_4.mp4")))
        assertFalse(partial.exists())
        assertTrue(left.size <= 4)
        assertTrue(wallpapers.localFolders().isEmpty())
        assertEquals("", wallpapers.captionFor(WallpaperChoice.Uploaded("x")))
        assertEquals(null, wallpapers.modelFor(WallpaperChoice.Album))
    }
}
