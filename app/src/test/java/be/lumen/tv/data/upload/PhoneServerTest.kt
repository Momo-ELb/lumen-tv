package be.lumen.tv.data.upload

import be.lumen.tv.model.PhoneProposal
import be.lumen.tv.model.ProposalStatus
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

/** Le serveur du téléphone tourne en vrai (port libre choisi par le système) et reçoit de vraies requêtes HTTP. */
class PhoneServerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: PhoneServer
    private val received = CopyOnWriteArrayList<Pair<File, Boolean>>()
    private val texts = CopyOnWriteArrayList<String>()
    private val notes = CopyOnWriteArrayList<Triple<String, String, Int>>()
    private val proposals = CopyOnWriteArrayList<PhoneProposal>()

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(200) { 7 }
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()) + ByteArray(50)
    private val mp4 = byteArrayOf(0, 0, 0, 0x18) + "ftypisom".toByteArray() + ByteArray(100)

    private fun start(vararg allowed: PhoneFeature): PhoneServer {
        val photos = tmp.newFolder()
        val videos = tmp.newFolder()
        val handler = object : PhoneHandler {
            override val features = allowed.toSet()
            override fun photoDir() = photos
            override fun videoDir() = videos
            override fun onFile(file: File, video: Boolean) {
                received += file to video
            }
            override fun onText(text: String) {
                texts += text
            }
            override fun onNote(text: String, author: String, hours: Int) {
                notes += Triple(text, author, hours)
            }
            override fun onProposal(proposal: PhoneProposal) {
                proposals += proposal
            }
            override fun proposalStatus(id: String) =
                if (proposals.any { it.id == id }) ProposalStatus.PENDING else ProposalStatus.UNKNOWN
            override fun homeState(): JSONObject = JSONObject().put("dock", org.json.JSONArray().put(JSONObject().put("key", "app:x").put("label", "X")))
        }
        server = PhoneServer(0, { "<html><body>Envoyer des photos à la TV</body></html>" }, handler)
        server.start(5_000, true)
        return server
    }

    @After
    fun tearDown() {
        if (::server.isInitialized) server.stop()
    }

    private fun url(path: String, token: String = server.token): URL {
        val sep = if ('?' in path) '&' else '?'
        return URL("http://127.0.0.1:${server.listeningPort}$path${sep}t=$token")
    }

    private fun get(url: URL): Pair<Int, String> {
        val c = url.openConnection() as HttpURLConnection
        return try {
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    private fun post(url: URL, body: ByteArray): Pair<Int, String> {
        val c = url.openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    @Test
    fun page_withToken_isServed() {
        start(PhoneFeature.PHOTOS)
        val (code, body) = get(url("/"))
        assertEquals(200, code)
        assertTrue(body.contains("Envoyer des photos"))
    }

    @Test
    fun everything_withWrongToken_isForbidden() {
        start(PhoneFeature.PHOTOS, PhoneFeature.TEXT)
        assertEquals(403, get(url("/", "mauvais-jeton")).first)
        assertEquals(403, post(url("/upload", "mauvais-jeton"), jpeg).first)
        assertEquals(403, post(url("/text", "mauvais-jeton"), "x".toByteArray()).first)
        assertTrue(received.isEmpty() && texts.isEmpty())
    }

    @Test
    fun state_lists_features_and_home() {
        start(PhoneFeature.PHOTOS, PhoneFeature.NOTE)
        val (code, body) = get(url("/state"))
        assertEquals(200, code)
        val o = JSONObject(body)
        val features = (0 until o.getJSONArray("features").length()).map { o.getJSONArray("features").getString(it) }.toSet()
        assertEquals(setOf("photos", "note"), features)
        assertEquals("X", o.getJSONArray("dock").getJSONObject(0).getString("label"))
    }

    @Test
    fun upload_jpeg_isSavedWithJpgExtension() {
        start(PhoneFeature.PHOTOS)
        assertEquals(200, post(url("/upload"), jpeg).first)
        val (file, video) = received.single()
        assertTrue(file.name.endsWith(".jpg"))
        assertTrue(!video)
        assertEquals(jpeg.size.toLong(), file.length())
    }

    @Test
    fun upload_png_isSavedWithPngExtension() {
        start(PhoneFeature.PHOTOS)
        assertEquals(200, post(url("/upload"), png).first)
        assertTrue(received.single().first.name.endsWith(".png"))
    }

    @Test
    fun upload_video_goesToTheVideoFolder_whenVideosAreAllowed() {
        start(PhoneFeature.PHOTOS, PhoneFeature.VIDEOS)
        val (code, body) = post(url("/upload"), mp4)
        assertEquals(200, code)
        assertTrue(JSONObject(body).getBoolean("video"))
        val (file, video) = received.single()
        assertTrue(video)
        assertTrue(file.name.startsWith("video-") && file.name.endsWith(".mp4"))
    }

    @Test
    fun upload_video_isRefused_whenOnlyPhotosAreAllowed() {
        start(PhoneFeature.PHOTOS)
        assertEquals(400, post(url("/upload"), mp4).first)
        assertTrue(received.isEmpty())
    }

    @Test
    fun upload_nonImage_isRejected_andNothingIsKept() {
        start(PhoneFeature.PHOTOS)
        val (code, message) = post(url("/upload"), "bonjour, je ne suis pas une image".toByteArray())
        assertEquals(400, code)
        assertTrue(message.isNotBlank())
        assertTrue(received.isEmpty())
    }

    @Test
    fun upload_isForbidden_onAScreenWithoutPhotos() {
        start(PhoneFeature.TEXT)
        assertEquals(403, post(url("/upload"), jpeg).first)
    }

    @Test
    fun text_isPassedToTheTv_onOneLine() {
        start(PhoneFeature.TEXT)
        assertEquals(200, post(url("/text"), "net\nflix".toByteArray()).first)
        assertEquals(listOf("net flix"), texts)
    }

    @Test
    fun note_isRead_andAnEmptyNoteIsRefused() {
        start(PhoneFeature.NOTE)
        assertEquals(200, post(url("/note"), """{"text":"Pizza à 19 h","author":"Sara","hours":12}""".toByteArray()).first)
        assertEquals(Triple("Pizza à 19 h", "Sara", 12), notes.single())
        assertEquals(400, post(url("/note"), """{"text":"   "}""".toByteArray()).first)
        assertEquals(400, post(url("/note"), "pas du json".toByteArray()).first)
    }

    @Test
    fun proposal_returnsAnId_thenItsStatus() {
        start(PhoneFeature.HOME)
        val (code, body) = post(url("/proposal"), """{"dock":["app:b","app:a"],"rowTitle":"","rowApps":[]}""".toByteArray())
        assertEquals(200, code)
        val id = JSONObject(body).getString("id")
        assertEquals(listOf("app:b", "app:a"), proposals.single().dockOrder)
        assertEquals("pending", JSONObject(get(url("/proposal?id=$id")).second).getString("status"))
        assertEquals("unknown", JSONObject(get(url("/proposal?id=autre")).second).getString("status"))
        // Une proposition vide n'est pas transmise.
        assertEquals(400, post(url("/proposal"), """{"dock":[],"rowTitle":"Films","rowApps":[]}""".toByteArray()).first)
    }

    @Test
    fun features_notOpened_areForbidden() {
        start(PhoneFeature.PHOTOS)
        assertEquals(403, post(url("/note"), """{"text":"x"}""".toByteArray()).first)
        assertEquals(403, post(url("/proposal"), """{"dock":["a"]}""".toByteArray()).first)
        assertEquals(403, post(url("/text"), "x".toByteArray()).first)
        assertEquals(404, get(url("/inconnu")).first)
    }

    @Test
    fun token_isRandomAndLongEnough() {
        start(PhoneFeature.PHOTOS)
        val handler = object : PhoneHandler {
            override val features = emptySet<PhoneFeature>()
            override fun photoDir() = tmp.root
            override fun videoDir() = tmp.root
            override fun onFile(file: File, video: Boolean) = Unit
        }
        val other = PhoneServer(0, { "" }, handler)
        assertEquals(16, server.token.length)
        assertTrue(server.token != other.token)
    }
}
