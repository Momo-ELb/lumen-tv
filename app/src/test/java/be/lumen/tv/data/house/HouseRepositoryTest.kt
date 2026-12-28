package be.lumen.tv.data.house

import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.gallery.ServerException
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.HaAction
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.HomeAssistantConfig
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Home Assistant, webhooks, WLED et Hyperion vus par le dépôt de la maison (réseau factice). */
@RunWith(AndroidJUnit4::class)
class HouseRepositoryTest {

    private val http = FakeHttp(FakeGallery::allRoutes)
    private val repo = HouseRepository(http)

    private fun errorOf(block: suspend () -> Unit): ServerError? = runBlocking {
        try {
            block()
            null
        } catch (e: ServerException) {
            e.error
        }
    }

    @Test
    fun entites_utiles_triees_par_piece_avec_le_jeton() = runBlocking {
        val list = repo.entities(FakeGallery.HA)
        // Zones et mises à jour ignorées.
        assertFalse(list.any { it.id == "zone.home" || it.id == "update.core" })
        assertEquals(12, list.size)
        // Pièces dans l'ordre alphabétique, entités sans pièce à la fin.
        assertEquals(listOf("Chambre des enfants", "Cuisine", "Salon"), list.map { it.area }.filter { it.isNotBlank() }.distinct())
        assertEquals(listOf("Lampe du salon", "Scène Cinéma", "Volets du salon"), list.filter { it.area == "Salon" }.map { it.name })
        assertTrue(list.last().area.isBlank())
        val sensor = list.first { it.id == "sensor.humidite_chambre" }
        assertEquals("%", sensor.unit)
        // Sans nom, le nom vient de l'identifiant.
        assertEquals("sonnette", list.first { it.id == "button.sonnette" }.name)
        assertEquals("Bearer ${FakeGallery.HA_TOKEN}", http.requests.first().headers["Authorization"])
    }

    @Test
    fun sans_pieces_si_le_modele_echoue_et_erreurs_lisibles() {
        http.routes = { r -> if (r.url.endsWith("/api/template")) HttpResponse(500, "") else FakeGallery.allRoutes(r) }
        val list = runBlocking { repo.entities(FakeGallery.HA) }
        assertTrue(list.all { it.area.isBlank() })

        assertEquals(ServerError.AUTH, errorOf { repo.entities(HomeAssistantConfig(FakeGallery.HA_URL, "faux")) })
        http.routes = { HttpResponse(200, "<html>Portainer</html>") }
        assertEquals(ServerError.NOT_FOUND, errorOf { repo.entities(FakeGallery.HA) })
        http.routes = { HttpResponse(404, "") }
        assertEquals(ServerError.NOT_FOUND, errorOf { repo.entities(FakeGallery.HA) })
        http.routes = { throw IOException("hors ligne") }
        assertEquals(ServerError.NETWORK, errorOf { repo.entities(FakeGallery.HA) })
        http.routes = { HttpResponse(502, "") }
        assertEquals(ServerError.NETWORK, errorOf { repo.entities(FakeGallery.HA) })
        http.routes = { throw IllegalArgumentException("adresse invalide") }
        assertEquals(ServerError.NOT_FOUND, errorOf { repo.entities(FakeGallery.HA) })
    }

    @Test
    fun commande_d_une_entite() = runBlocking {
        repo.run(FakeGallery.HA, HaEntity("light.salon", "Lampe", "on"))
        repo.run(FakeGallery.HA, HaEntity("cover.volets_salon", "Volets", "open"))
        repo.run(FakeGallery.HA, HaEntity("lock.entree", "Serrure", "locked"), HaAction.UNLOCK)
        repo.run(FakeGallery.HA, HaEntity("sensor.t", "T", "21"))
        val urls = http.requests.map { it.url.removePrefix(FakeGallery.HA_URL) }
        assertEquals(listOf("/api/services/light/toggle", "/api/services/cover/close_cover", "/api/services/lock/unlock"), urls)
        assertEquals("light.salon", JSONObject(http.requests.first().body!!).getString("entity_id"))
        assertTrue(http.requests.all { it.method == "POST" })
    }

    @Test
    fun webhooks_get_et_post() = runBlocking {
        repo.fire(WebhookButton("a", "Sonnette", FakeGallery.HOOK_OK))
        repo.fire(WebhookButton("b", "Texte", FakeGallery.HOOK_OK, body = "bonjour"))
        repo.fire(WebhookButton("c", "Get", FakeGallery.HOOK_OK, WebhookMethod.GET, body = "ignoré"))
        val (post, text, get) = http.requests
        assertEquals("POST", post.method)
        assertEquals("Lumen TV", JSONObject(post.body!!).getString("source"))
        assertEquals("application/json", post.contentType)
        assertEquals("bonjour", text.body)
        assertTrue(text.contentType.startsWith("text/plain"))
        assertEquals("GET", get.method)
        assertNull(get.body)
        assertEquals(ServerError.NETWORK, errorOf { repo.fire(WebhookButton("d", "Panne", FakeGallery.HOOK_DOWN)) })
    }

    @Test
    fun ambiance_wled() = runBlocking {
        repo.ambientColor(FakeGallery.WLED, 0x336699)
        val body = JSONObject(http.requests.single().body!!)
        assertTrue(body.getBoolean("on"))
        assertEquals(153, body.getInt("bri"))
        val col = body.getJSONArray("seg").getJSONObject(0).getJSONArray("col").getJSONArray(0)
        assertEquals(listOf(0x33, 0x66, 0x99), (0 until 3).map { col.getInt(it) })

        repo.ambientOff(FakeGallery.WLED)
        assertFalse(JSONObject(http.requests.last().body!!).getBoolean("on"))
    }

    @Test
    fun ambiance_hyperion_avec_jeton() = runBlocking {
        repo.ambientColor(FakeGallery.HYPERION, 0xFF8000)
        val request = http.requests.single()
        assertEquals("http://hyperion.test:8090/json-rpc", request.url)
        val body = JSONObject(request.body!!)
        assertEquals("color", body.getString("command"))
        assertEquals(HouseRepository.HYPERION_PRIORITY, body.getInt("priority"))
        val color = body.getJSONArray("color")
        assertEquals(listOf(127, 64, 0), (0 until 3).map { color.getInt(it) })

        repo.ambientOff(FakeGallery.HYPERION)
        assertEquals("clear", JSONObject(http.requests.last().body!!).getString("command"))

        // Jeton refusé : Hyperion répond 200 avec success=false.
        assertEquals(ServerError.AUTH, errorOf { repo.ambientColor(FakeGallery.HYPERION.copy(token = ""), 0x112233) })
    }

    @Test
    fun ambiance_inactive_ne_contacte_rien() = runBlocking {
        repo.ambientColor(AmbientSettings(), 0x123456)
        repo.ambientOff(AmbientSettings(AmbientProvider.WLED, ""))
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun adresses_et_pieces() {
        assertEquals("http://192.168.1.5", HouseRepository.httpUrl("192.168.1.5/"))
        assertEquals("https://ha.example", HouseRepository.httpUrl(" https://ha.example "))
        assertEquals("http://h.test:8090", HouseRepository.hyperionBase("h.test"))
        assertEquals("http://h.test:19444", HouseRepository.hyperionBase("http://h.test:19444"))
        assertEquals("http://w.test", HouseRepository.wledBase("w.test"))
        assertEquals(mapOf("a.b" to "Salon", "c.d" to ""), HouseRepository.parseAreas("a.b|Salon\nc.d|\n\nsans-barre"))
        val parsed = HouseRepository.parseStates(JSONArray("""[{"entity_id":"light.x","state":"on"},{"entity_id":"person.moi","state":"home"},5]"""))
        assertEquals(listOf("light.x"), parsed.map { it.id })
        assertEquals("x", parsed.single().name)
    }

    @Test
    fun reseau_coupe() {
        // Un réseau qui échoue ne renvoie jamais une liste vide : l'écran doit pouvoir afficher l'erreur.
        http.routes = { throw IOException("hors ligne") }
        try {
            runBlocking { repo.entities(FakeGallery.HA) }
            fail("ServerException attendue")
        } catch (e: ServerException) {
            assertEquals(ServerError.NETWORK, e.error)
        }
    }
}
