package be.lumen.tv.data.upload

import android.util.Log
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

/**
 * Petit serveur HTTP local (réseau de la maison uniquement) qui reçoit des photos envoyées
 * depuis un téléphone. Il ne tourne que pendant que l'onglet « Depuis mon téléphone » est ouvert.
 *
 * - GET  /?t=JETON        → page web d'envoi (assets/upload.html)
 * - POST /upload?t=JETON  → une photo dans le corps de la requête (déjà réduite par la page)
 *
 * Sans le bon jeton (aléatoire, renouvelé à chaque ouverture), tout est refusé.
 */
class PhotoUploadServer(
    port: Int,
    /** Contenu HTML de la page d'envoi (assets/upload.html dans l'app, texte fixe dans les tests). */
    private val pageHtml: () -> String,
    private val dir: File,
    private val onReceived: (File) -> Unit,
) : NanoHTTPD(port) {

    val token: String = randomToken()
    private val counter = AtomicInteger(0)

    @Volatile
    var lastActivity: Long = System.currentTimeMillis()
        private set

    override fun serve(session: IHTTPSession): Response {
        lastActivity = System.currentTimeMillis()
        val language = PhoneTexts.language(session.headers["accept-language"])
        val t = session.parameters["t"]?.firstOrNull()
        if (t != token) {
            return text(Response.Status.FORBIDDEN, PhoneTexts.get("expired", language))
        }
        return try {
            when {
                session.method == Method.GET && session.uri == "/" -> page()
                session.method == Method.POST && session.uri == "/upload" -> receive(session, language)
                else -> text(Response.Status.NOT_FOUND, PhoneTexts.get("not_found", language))
            }
        } catch (e: IOException) {
            Log.w(TAG, "Erreur pendant l'envoi", e)
            text(Response.Status.INTERNAL_ERROR, PhoneTexts.get("error", language))
        }
    }

    private fun page(): Response {
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", pageHtml()).apply {
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun receive(session: IHTTPSession, language: String): Response {
        val length = session.headers["content-length"]?.toLongOrNull()
            ?: return text(Response.Status.BAD_REQUEST, PhoneTexts.get("unknown_size", language))
        if (length <= 0 || length > MAX_BYTES) return text(Response.Status.BAD_REQUEST, PhoneTexts.get("too_large", language))

        dir.mkdirs()
        val tmp = File(dir, "envoi-${System.nanoTime()}.part")
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        val input = session.inputStream
        tmp.outputStream().use { out ->
            while (remaining > 0) {
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (n < 0) break
                out.write(buffer, 0, n)
                remaining -= n
            }
        }
        if (remaining > 0) {
            tmp.delete()
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get("interrupted", language))
        }

        val extension = imageExtension(tmp)
        if (extension == null) {
            tmp.delete()
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get("not_image", language))
        }

        val dest = File(dir, "photo-${System.currentTimeMillis()}-${counter.incrementAndGet()}.$extension")
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        onReceived(dest)
        return newFixedLengthResponse(Response.Status.OK, "application/json", "{\"ok\":true}")
    }

    /** Reconnaît l'image par ses premiers octets (pas par le nom ou le type annoncé). */
    private fun imageExtension(file: File): String? {
        val head = ByteArray(12)
        val read = file.inputStream().use { it.read(head) }
        if (read < 12) return null
        fun ascii(from: Int, to: Int) = String(head, from, to - from, Charsets.US_ASCII)
        return when {
            head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> "jpg"
            head[0] == 0x89.toByte() && ascii(1, 4) == "PNG" -> "png"
            ascii(0, 4) == "RIFF" && ascii(8, 12) == "WEBP" -> "webp"
            ascii(4, 8) == "ftyp" -> "heic"
            ascii(0, 4) == "GIF8" -> "gif"
            else -> null
        }
    }

    private fun text(status: Response.Status, message: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", message)

    companion object {
        private const val TAG = "PhotoUploadServer"
        private const val MAX_BYTES = 30L * 1024 * 1024
        const val DEFAULT_PORT = 8765

        private fun randomToken(): String {
            val alphabet = "abcdefghijkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            return (1..16).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        }

        /** Adresse IPv4 de la TV sur le réseau local (Wi-Fi ou Ethernet). */
        fun localIpv4(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
