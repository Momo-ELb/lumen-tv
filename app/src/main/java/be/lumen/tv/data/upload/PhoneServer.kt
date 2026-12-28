package be.lumen.tv.data.upload

import android.util.Log
import be.lumen.tv.model.PhoneProposal
import be.lumen.tv.model.ProposalStatus
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

/** Ce que la page du téléphone peut faire, selon l'écran ouvert sur la TV. */
enum class PhoneFeature { PHOTOS, VIDEOS, NOTE, HOME, TEXT }

/** Ce que fait la TV de ce que le téléphone envoie (appelé sur un thread du serveur). */
interface PhoneHandler {
    val features: Set<PhoneFeature>

    /** Dossier des photos et des vidéos reçues. */
    fun photoDir(): File
    fun videoDir(): File

    fun onFile(file: File, video: Boolean)
    fun onText(text: String) {}
    fun onNote(text: String, author: String, hours: Int) {}

    /** Proposition de modification de l'accueil, à valider sur la TV. */
    fun onProposal(proposal: PhoneProposal) {}
    fun proposalStatus(id: String): ProposalStatus = ProposalStatus.UNKNOWN

    /** État de l'accueil pour l'onglet « Accueil » du téléphone : Dock (clé, nom) et apps (paquet, nom). */
    fun homeState(): JSONObject = JSONObject()
}

/**
 * Petit serveur HTTP local (réseau de la maison uniquement) qui relie le téléphone à la TV.
 * Il ne tourne que pendant qu'un écran qui l'utilise est ouvert (Depuis mon téléphone, Décoration,
 * image de tuile, Recherche).
 *
 * - GET  /?t=JETON          → page du téléphone (assets/upload.html)
 * - GET  /state?t=…         → fonctions disponibles + état de l'accueil (JSON)
 * - POST /upload?t=…        → une photo ou une vidéo dans le corps de la requête
 * - POST /text?t=…          → texte tapé pour la recherche (UTF-8)
 * - POST /note?t=…          → note pour l'accueil {text, author, hours}
 * - POST /proposal?t=…      → modification de l'accueil {dock, rowTitle, rowApps} → {id}
 * - GET  /proposal?t=…&id=… → {status}
 *
 * Sans le bon jeton (aléatoire, renouvelé à chaque ouverture), tout est refusé.
 */
class PhoneServer(
    port: Int,
    /** Contenu HTML de la page (assets/upload.html dans l'app, texte fixe dans les tests). */
    private val pageHtml: () -> String,
    private val handler: PhoneHandler,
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
            val get = session.method == Method.GET
            val post = session.method == Method.POST
            when {
                get && session.uri == "/" -> page()
                get && session.uri == "/state" -> json(state())
                post && session.uri == "/upload" -> receiveFile(session, language)
                post && session.uri == "/text" -> receiveText(session, language)
                post && session.uri == "/note" -> receiveNote(session, language)
                post && session.uri == "/proposal" -> receiveProposal(session, language)
                get && session.uri == "/proposal" -> json(
                    JSONObject().put("status", handler.proposalStatus(session.parameters["id"]?.firstOrNull().orEmpty()).name.lowercase()),
                )
                else -> text(Response.Status.NOT_FOUND, PhoneTexts.get("not_found", language))
            }
        } catch (e: IOException) {
            Log.w(TAG, "Erreur pendant l'envoi", e)
            text(Response.Status.INTERNAL_ERROR, PhoneTexts.get("error", language))
        } catch (e: JSONException) {
            Log.w(TAG, "Requête illisible", e)
            text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        }
    }

    private fun page(): Response =
        newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", pageHtml()).apply {
            addHeader("Cache-Control", "no-store")
        }

    private fun state(): JSONObject {
        val o = JSONObject(handler.homeState().toString())
        o.put("features", JSONArray().apply { handler.features.forEach { put(it.name.lowercase()) } })
        return o
    }

    private fun has(feature: PhoneFeature) = feature in handler.features

    private fun receiveFile(session: IHTTPSession, language: String): Response {
        val photos = has(PhoneFeature.PHOTOS)
        val videos = has(PhoneFeature.VIDEOS)
        if (!photos && !videos) return text(Response.Status.FORBIDDEN, PhoneTexts.get("not_allowed", language))
        val length = session.headers["content-length"]?.toLongOrNull()
            ?: return text(Response.Status.BAD_REQUEST, PhoneTexts.get("unknown_size", language))
        val max = if (videos) MAX_VIDEO_BYTES else MAX_PHOTO_BYTES
        if (length <= 0 || length > max) {
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get(if (videos) "video_too_large" else "too_large", language))
        }

        val staging = handler.photoDir().apply { mkdirs() }
        val tmp = File(staging, "envoi-${System.nanoTime()}.part")
        if (!copyBody(session, length, tmp)) {
            tmp.delete()
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get("interrupted", language))
        }

        val sniffed = MediaSniffer.sniff(tmp)
        val accepted = sniffed != null && (if (sniffed.video) videos else photos)
        if (sniffed == null || !accepted) {
            tmp.delete()
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get(if (videos) "not_media" else "not_image", language))
        }
        if (!sniffed.video && length > MAX_PHOTO_BYTES) {
            tmp.delete()
            return text(Response.Status.BAD_REQUEST, PhoneTexts.get("too_large", language))
        }

        val dir = if (sniffed.video) handler.videoDir().apply { mkdirs() } else staging
        val prefix = if (sniffed.video) "video" else "photo"
        val dest = File(dir, "$prefix-${System.currentTimeMillis()}-${counter.incrementAndGet()}.${sniffed.extension}")
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        handler.onFile(dest, sniffed.video)
        return json(JSONObject().put("ok", true).put("video", sniffed.video))
    }

    private fun copyBody(session: IHTTPSession, length: Long, dest: File): Boolean {
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        val input = session.inputStream
        dest.outputStream().use { out ->
            while (remaining > 0) {
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (n < 0) break
                out.write(buffer, 0, n)
                remaining -= n
            }
        }
        return remaining == 0L
    }

    /** Corps court (texte ou JSON), lu entièrement ; null si absent ou trop long. */
    private fun smallBody(session: IHTTPSession): String? {
        val length = session.headers["content-length"]?.toIntOrNull() ?: return null
        if (length !in 0..MAX_SMALL_BODY) return null
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = session.inputStream.read(bytes, read, length - read)
            if (n < 0) return null
            read += n
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun receiveText(session: IHTTPSession, language: String): Response {
        if (!has(PhoneFeature.TEXT)) return text(Response.Status.FORBIDDEN, PhoneTexts.get("not_allowed", language))
        val body = smallBody(session) ?: return text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        handler.onText(body.replace('\n', ' ').take(MAX_TEXT))
        return json(JSONObject().put("ok", true))
    }

    private fun receiveNote(session: IHTTPSession, language: String): Response {
        if (!has(PhoneFeature.NOTE)) return text(Response.Status.FORBIDDEN, PhoneTexts.get("not_allowed", language))
        val body = smallBody(session) ?: return text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        val o = JSONObject(body)
        val note = o.optString("text").trim()
        if (note.isEmpty()) return text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        handler.onNote(note, o.optString("author", ""), o.optInt("hours", 3))
        return json(JSONObject().put("ok", true))
    }

    private fun receiveProposal(session: IHTTPSession, language: String): Response {
        if (!has(PhoneFeature.HOME)) return text(Response.Status.FORBIDDEN, PhoneTexts.get("not_allowed", language))
        val body = smallBody(session) ?: return text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        val proposal = PhoneProposal.fromJson(randomToken().take(8), JSONObject(body))
        if (proposal.isEmpty) return text(Response.Status.BAD_REQUEST, PhoneTexts.get("bad_request", language))
        handler.onProposal(proposal)
        return json(JSONObject().put("id", proposal.id))
    }

    private fun json(o: JSONObject): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", o.toString()).apply {
            addHeader("Cache-Control", "no-store")
        }

    /**
     * Réponse d'erreur. La connexion est fermée ensuite : le corps de la requête n'a pas forcément été lu, et le
     * navigateur réutilise la connexion (keep-alive) — la requête suivante serait mal lue.
     */
    private fun text(status: Response.Status, message: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", message).apply { closeConnection(true) }

    companion object {
        private const val TAG = "PhoneServer"
        const val MAX_PHOTO_BYTES = 30L * 1024 * 1024
        const val MAX_VIDEO_BYTES = 300L * 1024 * 1024
        private const val MAX_SMALL_BODY = 64 * 1024
        private const val MAX_TEXT = 200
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
