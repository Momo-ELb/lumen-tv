package be.lumen.tv.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Modèles v0.7 : fonds web, vidéo et album, réglages en JSON, ordre du diaporama, météo animée. */
class GalleryModelsTest {

    @Test
    fun les_nouveaux_fonds_se_relisent_a_l_identique() {
        val choices = listOf(
            WallpaperChoice.Web("https://images.pexels.com/1.jpeg?w=1920", "Anna K. · Pexels", "https://www.pexels.com/photo/1/"),
            WallpaperChoice.Video("/data/videos/plage.mp4", "Sam · Pexels", "https://www.pexels.com/video/77/"),
            WallpaperChoice.Video("/data/videos/telephone.mp4"),
            WallpaperChoice.Album,
            WallpaperChoice.None,
            WallpaperChoice.BuiltIn("montagne"),
        )
        choices.forEach { assertEquals(it, WallpaperChoice.parse(it.serialize())) }
        assertEquals("Anna K. · Pexels", choices[0].credit)
        assertEquals("", WallpaperChoice.BuiltIn("x").credit)
        assertEquals("", WallpaperChoice.Album.credit)
    }

    @Test
    fun un_fond_illisible_redevient_noir() {
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse("web:{pas du json"))
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse("video:{}"))
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse("inconnu:1"))
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse(null))
    }

    @Test
    fun album_reglages_et_valeurs_hors_limites() {
        val album = AlbumSettings(AlbumSource.WEBDAV, "Photos/2026", "2026", shuffle = false, intervalMinutes = 15)
        assertEquals(album, AlbumSettings.fromJson(album.toJson()))
        assertEquals(15 * 60_000L, album.intervalMs)
        assertEquals(AlbumSettings(), AlbumSettings.fromJson(null))
        val odd = AlbumSettings.fromJson(JSONObject().put("source", "NAS").put("interval", 7))
        assertEquals(AlbumSource.PHONE_PHOTOS, odd.source)
        assertEquals(5, odd.intervalMinutes)
        assertTrue(odd.shuffle)
    }

    @Test
    fun serveurs_photo_en_json() {
        val servers = PhotoServers(ImmichConfig("https://photos.test/", "k"), WebDavConfig("https://cloud.test/dav/", "momo", "secret"))
        assertEquals(servers, PhotoServers.fromJson(servers.toJson()))
        assertEquals(PhotoServers(), PhotoServers.fromJson(null))
        assertTrue(servers.immich.configured)
        assertEquals("https://photos.test", servers.immich.baseUrl)
        assertEquals("https://cloud.test/dav", servers.webdav.baseUrl)
        assertFalse(ImmichConfig("https://photos.test", "").configured)
        assertFalse(WebDavConfig().configured)
        assertTrue(WebDavConfig("https://cloud.test").configured)
    }

    @Test
    fun cadre_du_mode_art() {
        assertFalse(ArtFrame().active)
        assertTrue(ArtFrame(style = FrameStyle.OAK).active)
        assertTrue(ArtFrame(matPercent = 8).active)
        assertTrue(ArtFrame(plaque = true).active)
        val art = ArtFrame(FrameStyle.GOLD, 12, MatColor.CHARCOAL, plaque = true, onWallpaper = false, onScreensaver = true)
        assertEquals(art, ArtFrame.fromJson(art.toJson()))
        assertEquals(ArtFrame(), ArtFrame.fromJson(null))
        assertEquals(20, ArtFrame.fromJson(JSONObject().put("mat", 55)).matPercent)
        assertEquals(FrameStyle.NONE, ArtFrame.fromJson(JSONObject().put("style", "PLASTIQUE")).style)
        FrameStyle.entries.forEach { assertNotEquals(0, it.labelRes) }
        MatColor.entries.forEach { assertNotEquals(0, it.labelRes) }
    }

    @Test
    fun ecran_de_veille_en_json() {
        val saver = ScreensaverSettings(ScreensaverSource.VIDEO, clock = false, weather = false, idleClock = true, autoMinutes = 10, video = "/v.mp4")
        assertEquals(saver, ScreensaverSettings.fromJson(saver.toJson()))
        assertEquals(ScreensaverSettings(), ScreensaverSettings.fromJson(null))
        assertEquals(0, ScreensaverSettings.fromJson(JSONObject().put("auto", 3)).autoMinutes)
        ScreensaverSource.entries.forEach { assertNotEquals(0, it.labelRes) }
        AlbumSource.entries.forEach { assertNotEquals(0, it.labelRes) }
    }

    @Test
    fun diaporama_dans_l_ordre_puis_en_boucle() {
        val list = AlbumPlaylist(3, shuffle = false)
        assertEquals(0, list.current)
        assertEquals(listOf(1, 2, 0, 1), List(4) { list.next() })
        val empty = AlbumPlaylist(0, shuffle = true)
        assertEquals(-1, empty.current)
        assertEquals(-1, empty.next())
        val single = AlbumPlaylist(1, shuffle = true)
        assertEquals(listOf(0, 0), List(2) { single.next() })
    }

    @Test
    fun diaporama_aleatoire_sans_repetition_dans_un_tour_ni_entre_deux() {
        val size = 6
        val list = AlbumPlaylist(size, shuffle = true, random = Random(42))
        val seen = mutableListOf(list.current)
        repeat(size * 20 - 1) { seen += list.next() }
        seen.chunked(size).forEach { round -> assertEquals(round.toSet().size, size) }
        seen.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
    }

    @Test
    fun codes_meteo_vers_l_animation() {
        assertEquals(WeatherKind.CLEAR, WeatherKind.of(0))
        assertEquals(WeatherKind.CLOUDY, WeatherKind.of(3))
        assertEquals(WeatherKind.FOG, WeatherKind.of(45))
        assertEquals(WeatherKind.RAIN, WeatherKind.of(61))
        assertEquals(WeatherKind.RAIN, WeatherKind.of(81))
        assertEquals(WeatherKind.SNOW, WeatherKind.of(73))
        assertEquals(WeatherKind.SNOW, WeatherKind.of(86))
        assertEquals(WeatherKind.STORM, WeatherKind.of(95))
        assertEquals(WeatherKind.UNKNOWN, WeatherKind.of(-1))
    }

    @Test
    fun les_nouveaux_reglages_ont_des_valeurs_neutres() {
        val s = AppSettings()
        assertEquals("", s.pexelsKey)
        assertFalse(s.art.active)
        assertEquals(0, s.screensaver.autoMinutes)
        assertEquals(AlbumSource.PHONE_PHOTOS, s.album.source)
    }
}
