package be.lumen.tv.data.gallery

import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.model.ImmichConfig
import be.lumen.tv.model.WebDavConfig
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Serveurs photo hors-ligne : albums et photos Immich, dossiers WebDAV (PROPFIND), erreurs. */
@RunWith(AndroidJUnit4::class)
class PhotoServerRepositoryTest {

    private val http = FakeHttp(FakeGallery::allRoutes)
    private val repo = PhotoServerRepository(http)
    private val immich = ImmichConfig(FakeGallery.IMMICH_URL + "/", FakeGallery.IMMICH_KEY)
    private val dav = WebDavConfig(FakeGallery.DAV_URL, "momo", "secret")

    @Test
    fun albums_et_photos_immich() = runBlocking {
        val albums = repo.immichAlbums(immich)
        assertEquals(listOf("Vacances", "Famille"), albums.map { it.name })
        assertEquals(2, albums.first().count)
        assertEquals("https://photos.test/api/albums", http.requests.last().url)

        val images = repo.immichImages(immich, "a1")
        assertEquals("les vidéos de l'album sont ignorées", listOf("immich:x1", "immich:x2"), images.map { it.key })
        assertEquals("https://photos.test/api/assets/x1/thumbnail?size=preview", images.first().data)
        assertEquals(FakeGallery.IMMICH_KEY, images.first().headers["x-api-key"])
        assertEquals("Vacances", images.first().caption)
    }

    @Test
    fun album_immich_sans_liste_de_photos_passe_par_la_recherche() = runBlocking {
        val images = repo.immichImages(immich, "a2")
        assertEquals(listOf("immich:s1"), images.map { it.key })
        val search = http.requests.last()
        assertEquals("POST", search.method)
        assertTrue(search.body!!.contains("\"albumIds\":[\"a2\"]"))
    }

    @Test
    fun erreurs_des_serveurs() = runBlocking {
        assertError(ServerError.AUTH) { repo.immichAlbums(immich.copy(apiKey = "faux")) }
        assertError(ServerError.NOT_FOUND) { repo.immichImages(immich, "inconnu") }
        http.routes = { HttpResponse(503, "") }
        assertError(ServerError.NETWORK) { repo.immichAlbums(immich) }
        http.routes = { throw IOException("hors ligne") }
        assertError(ServerError.NETWORK) { repo.davList(dav) }
        http.routes = { throw IllegalArgumentException("URL invalide") }
        assertError(ServerError.NOT_FOUND) { repo.davList(dav) }
    }

    @Test
    fun dossier_webdav_racine_et_sous_dossier() = runBlocking {
        val root = repo.davList(dav)
        val request = http.requests.last()
        assertEquals("PROPFIND", request.method)
        assertEquals("1", request.headers["Depth"])
        assertTrue(request.headers["Authorization"]!!.startsWith("Basic "))
        assertEquals("https://cloud.test/dav/files/momo/", request.url)
        assertEquals("", root.path)
        assertEquals(listOf("Documents", "Photos"), root.folders.map { it.name })
        assertEquals(listOf("chat.webp"), root.images.map { it.name })

        val photos = repo.davList(dav, "/Photos/")
        assertEquals("https://cloud.test/dav/files/momo/Photos/", http.requests.last().url)
        assertEquals("Photos", photos.path)
        assertEquals(listOf("Mer du Nord.png", "plage.jpg"), photos.images.map { it.name })
        assertEquals("Photos/plage.jpg", photos.images.last().path)
        assertEquals("https://cloud.test/dav/files/momo/Photos/plage.jpg", photos.images.last().url)

        val images = repo.davImages(dav, "Photos")
        assertEquals(2, images.size)
        assertTrue(images.all { it.headers["Authorization"] == PhotoServerRepository.basic("momo", "secret") })
    }

    @Test
    fun webdav_sans_identifiant_n_envoie_pas_d_authentification() = runBlocking {
        repo.davImages(dav.copy(user = ""), "")
        assertEquals(null, http.requests.last().headers["Authorization"])
    }

    private suspend fun assertError(expected: ServerError, block: suspend () -> Unit) {
        try {
            block()
            fail("$expected attendu")
        } catch (e: ServerException) {
            assertEquals(expected, e.error)
        }
    }
}
