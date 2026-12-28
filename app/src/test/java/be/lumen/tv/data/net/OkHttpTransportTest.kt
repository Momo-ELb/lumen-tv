package be.lumen.tv.data.net

import fi.iki.elonen.NanoHTTPD
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Transport OkHttp contre un petit serveur local : GET, POST, PROPFIND, en-têtes, téléchargement. */
class OkHttpTransportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val payload = ByteArray(200_000) { (it % 251).toByte() }

    private val server = object : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response {
            val body = HashMap<String, String>()
            if (session.method == Method.POST || session.method == Method.PROPFIND) session.parseBody(body)
            return when (session.uri) {
                "/echo" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "text/plain",
                    "${session.method} ${session.headers["x-api-key"]} ${body["postData"] ?: ""}",
                ).apply { addHeader("X-Ratelimit-Remaining", "42") }
                "/video.mp4" -> newFixedLengthResponse(Response.Status.OK, "video/mp4", payload.inputStream(), payload.size.toLong())
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "absent")
            }
        }
    }

    private val transport = OkHttpTransport()
    private val base get() = "http://127.0.0.1:${server.listeningPort}"

    @Before
    fun start() = server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)

    @After
    fun stop() = server.stop()

    @Test
    fun get_avec_en_tetes() {
        val r = transport.execute(HttpRequest("$base/echo", headers = mapOf("x-api-key" to "k")))
        assertTrue(r.ok)
        assertEquals("GET k ", r.body)
        assertEquals("42", r.header("X-RateLimit-Remaining"))
    }

    @Test
    fun post_et_propfind_avec_corps() {
        val post = transport.execute(HttpRequest("$base/echo", "POST", body = """{"a":1}"""))
        assertEquals("POST null {\"a\":1}", post.body)
        val dav = transport.execute(HttpRequest("$base/echo", "PROPFIND", mapOf("Depth" to "1"), "<x/>", "application/xml"))
        assertTrue(dav.body, dav.body.startsWith("PROPFIND"))
        val missing = transport.execute(HttpRequest("$base/autre"))
        assertFalse(missing.ok)
        assertEquals(404, missing.code)
    }

    @Test
    fun telechargement_avec_progression() {
        val target = File(tmp.root, "v.mp4")
        var last = 0L to 0L
        transport.download("$base/video.mp4", target) { done, total -> last = done to total }
        assertEquals(payload.size.toLong(), target.length())
        assertEquals(payload.size.toLong() to payload.size.toLong(), last)
        assertFalse(File(tmp.root, "v.mp4.part").exists())
        try {
            transport.download("$base/absent.mp4", File(tmp.root, "x.mp4"))
            fail("404 attendu")
        } catch (e: HttpException) {
            assertEquals(404, e.code)
        }
    }
}
