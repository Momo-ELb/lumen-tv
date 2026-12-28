package be.lumen.tv.data.net

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Requête HTTP minimale (GET, PROPFIND…) avec ses en-têtes et un corps texte éventuel. */
data class HttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val contentType: String = "application/json",
)

/** Réponse : code, corps texte et en-têtes (noms en minuscules). */
data class HttpResponse(val code: Int, val body: String, val headers: Map<String, String> = emptyMap()) {
    val ok: Boolean get() = code in 200..299
    fun header(name: String): String? = headers[name.lowercase()]
}

/**
 * Accès réseau des dépôts v0.7 (Pexels, Immich, WebDAV, téléchargement des vidéos).
 * Les tests en donnent une version hors-ligne ; en production c'est [OkHttpTransport].
 */
interface HttpClient {
    @Throws(IOException::class)
    fun execute(request: HttpRequest): HttpResponse

    /** Télécharge [url] dans [target] ; [onProgress] reçoit (octets reçus, taille totale ou -1). */
    @Throws(IOException::class)
    fun download(url: String, target: File, headers: Map<String, String> = emptyMap(), onProgress: (Long, Long) -> Unit = { _, _ -> })
}

/** Erreur HTTP lisible (code conservé pour distinguer 401, 404, 429…). */
class HttpException(val code: Int, message: String) : IOException(message)

@Singleton
class OkHttpTransport @Inject constructor() : HttpClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override fun execute(request: HttpRequest): HttpResponse {
        val body = request.body?.toRequestBody(request.contentType.toMediaTypeOrNull())
        val builder = Request.Builder().url(request.url).method(request.method, body)
        request.headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            val headers = response.headers.toMultimap().mapKeys { it.key.lowercase() }.mapValues { it.value.firstOrNull().orEmpty() }
            return HttpResponse(response.code, response.body?.string().orEmpty(), headers)
        }
    }

    override fun download(url: String, target: File, headers: Map<String, String>, onProgress: (Long, Long) -> Unit) {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw HttpException(response.code, "HTTP ${response.code}")
            val body = response.body ?: throw IOException("empty body")
            val total = body.contentLength()
            val partial = File(target.parentFile, target.name + ".part")
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            if (!partial.renameTo(target)) {
                partial.delete()
                throw IOException("rename failed")
            }
        }
    }

    private companion object {
        const val BUFFER = 64 * 1024
    }
}
