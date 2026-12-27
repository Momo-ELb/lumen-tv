package be.lumen.tv.data.upload

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

/** Le serveur d'envoi tourne en vrai (port libre choisi par le système) et reçoit de vraies requêtes HTTP. */
class PhotoUploadServerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: PhotoUploadServer
    private lateinit var dir: File
    private val received = CopyOnWriteArrayList<File>()

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(200) { 7 }
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()) + ByteArray(50)

    @Before
    fun setUp() {
        dir = tmp.newFolder("phone_photos")
        server = PhotoUploadServer(0, { "<html><body>Envoyer des photos à la TV</body></html>" }, dir) { received += it }
        server.start(5_000, true)
    }

    @After
    fun tearDown() {
        server.stop()
    }

    private fun url(path: String, token: String = server.token) =
        URL("http://127.0.0.1:${server.listeningPort}$path?t=$token")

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

    private fun post(url: URL, body: ByteArray): Int {
        val c = url.openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            c.responseCode
        } finally {
            c.disconnect()
        }
    }

    @Test
    fun page_withToken_isServed() {
        val (code, body) = get(url("/"))
        assertEquals(200, code)
        assertTrue(body.contains("Envoyer des photos"))
    }

    @Test
    fun page_withWrongToken_isForbidden() {
        assertEquals(403, get(url("/", "mauvais-jeton")).first)
    }

    @Test
    fun upload_jpeg_isSavedWithJpgExtension() {
        assertEquals(200, post(url("/upload"), jpeg))
        assertEquals(1, received.size)
        val file = received.first()
        assertTrue(file.name.endsWith(".jpg"))
        assertEquals(jpeg.size.toLong(), file.length())
        assertEquals(dir.canonicalPath, file.parentFile!!.canonicalPath)
    }

    @Test
    fun upload_png_isSavedWithPngExtension() {
        assertEquals(200, post(url("/upload"), png))
        assertTrue(received.single().name.endsWith(".png"))
    }

    @Test
    fun upload_nonImage_isRejected_andNothingIsKept() {
        assertEquals(400, post(url("/upload"), "bonjour, je ne suis pas une image".toByteArray()))
        assertTrue(received.isEmpty())
        assertTrue("aucun fichier .part ne doit rester", dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun upload_withWrongToken_isForbidden() {
        assertEquals(403, post(url("/upload", "mauvais-jeton"), jpeg))
        assertTrue(received.isEmpty())
    }

    @Test
    fun token_isRandomAndLongEnough() {
        val other = PhotoUploadServer(0, { "" }, dir) {}
        assertEquals(16, server.token.length)
        assertTrue(server.token != other.token)
    }
}
