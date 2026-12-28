package be.lumen.tv.data.gallery

import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** API Pexels hors-ligne : adresses demandées, lecture des réponses, erreurs, téléchargement des vidéos. */
class PexelsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val http = FakeHttp(FakeGallery::pexelsRoutes)
    private val repo = PexelsRepository(http)

    @Test
    fun sans_recherche_la_selection_du_moment() = runBlocking {
        val page = repo.photos(FakeGallery.KEY, "  ")
        val url = http.requests.single().url
        assertTrue(url, url.startsWith("https://api.pexels.com/v1/curated?per_page=24&page=1"))
        assertEquals(FakeGallery.KEY, http.requests.single().headers["Authorization"])
        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(180, page.remaining)
        val photo = page.items.first()
        assertEquals("Anna K.", photo.photographer)
        assertEquals("https://images.pexels.com/photos/11/p.jpeg?auto=compress&cs=tinysrgb&w=1920&h=1080&fit=crop", photo.full)
        assertTrue(photo.thumb.endsWith("h=350"))
        assertEquals("https://www.pexels.com/photo/11/", photo.page)
    }

    @Test
    fun recherche_par_mot_et_couleur() = runBlocking {
        val page = repo.photos(FakeGallery.KEY, "ville la nuit", color = "blue", page = 2)
        val url = http.requests.single().url
        assertTrue(url, url.startsWith("https://api.pexels.com/v1/search?query=ville+la+nuit"))
        assertTrue(url, "orientation=landscape" in url && "page=2" in url && url.endsWith("&color=blue"))
        assertFalse(page.hasMore)
        // Une couleur sans mot : recherche « landscape » de cette couleur.
        repo.photos(FakeGallery.KEY, "", color = "green")
        assertTrue(http.requests.last().url.contains("query=landscape"))
    }

    @Test
    fun videos_populaires_ou_recherchees_et_meilleur_fichier() = runBlocking {
        val popular = repo.videos(FakeGallery.KEY, "")
        assertTrue(http.requests.last().url.startsWith("https://api.pexels.com/videos/popular"))
        val video = popular.items.single()
        assertEquals("https://videos.pexels.com/77-hd.mp4", video.file)
        assertEquals(1920, video.width)
        assertEquals("Sam Wave", video.author)
        assertEquals(12, video.duration)
        repo.videos(FakeGallery.KEY, "mer")
        assertTrue(http.requests.last().url.startsWith("https://api.pexels.com/videos/search?query=mer"))
    }

    @Test
    fun erreurs_cle_quota_reseau() = runBlocking {
        assertError(PexelsError.BAD_KEY) { repo.photos("mauvaise", "") }
        http.routes = { HttpResponse(429, "") }
        assertError(PexelsError.RATE_LIMIT) { repo.photos(FakeGallery.KEY, "") }
        http.routes = { HttpResponse(500, "") }
        assertError(PexelsError.NETWORK) { repo.videos(FakeGallery.KEY, "") }
        http.routes = { HttpResponse(200, "pas du json") }
        assertError(PexelsError.NETWORK) { repo.photos(FakeGallery.KEY, "") }
        http.routes = { throw IOException("hors ligne") }
        assertError(PexelsError.NETWORK) { repo.photos(FakeGallery.KEY, "") }
    }

    @Test
    fun telechargement_d_une_video_puis_reutilisation() = runBlocking {
        val video = repo.videos(FakeGallery.KEY, "").items.single()
        val progress = mutableListOf<Float>()
        val file = repo.downloadVideo(video, tmp.root) { progress += it }
        assertEquals("pexels_77.mp4", file.name)
        assertEquals(2048L, file.length())
        assertEquals(listOf(0.5f, 1f), progress)
        val before = http.requests.size
        assertEquals(file, repo.downloadVideo(video, tmp.root))
        assertEquals("déjà téléchargée : aucune requête", before, http.requests.size)
        http.downloadBytes = null
        assertError(PexelsError.NETWORK) { repo.downloadVideo(video.copy(id = 78), tmp.root) }
    }

    @Test
    fun lecture_tolerante_des_reponses() {
        val photos = PexelsRepository.parsePhotos(JSONObject("""{"photos":[{"id":1},{"id":2,"src":{"original":""}},"x"]}"""))
        assertTrue(photos.items.isEmpty())
        assertEquals(1, photos.page)
        val videos = PexelsRepository.parseVideos(
            JSONObject("""{"videos":[{"id":1},{"id":2,"video_files":[{"file_type":"video/mp4","width":3840,"link":"x"}]}]}"""),
        )
        assertTrue(videos.items.isEmpty())
        assertTrue(PexelsRepository.parsePhotos(JSONObject("{}")).items.isEmpty())
        assertEquals(9, PexelsRepository.COLORS.size)
    }

    private suspend fun assertError(expected: PexelsError, block: suspend () -> Unit) {
        try {
            block()
            fail("$expected attendu")
        } catch (e: PexelsException) {
            assertEquals(expected, e.error)
        }
    }
}
