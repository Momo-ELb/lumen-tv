package be.lumen.tv.data.upload

import java.io.File

/** Type d'un fichier reçu, reconnu par ses premiers octets (jamais par son nom ni le type annoncé). */
data class SniffedMedia(val extension: String, val video: Boolean)

object MediaSniffer {
    const val HEAD_SIZE = 12

    /** Marques ISO-BMFF (« ftyp ») qui désignent une image (HEIC, AVIF) plutôt qu'une vidéo. */
    private val imageBrands = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1", "avif", "avis")

    fun sniff(head: ByteArray): SniffedMedia? {
        if (head.size < HEAD_SIZE) return null
        fun ascii(from: Int, to: Int) = String(head, from, to - from, Charsets.US_ASCII)
        return when {
            head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> SniffedMedia("jpg", false)
            head[0] == 0x89.toByte() && ascii(1, 4) == "PNG" -> SniffedMedia("png", false)
            ascii(0, 4) == "RIFF" && ascii(8, 12) == "WEBP" -> SniffedMedia("webp", false)
            ascii(0, 4) == "GIF8" -> SniffedMedia("gif", false)
            ascii(4, 8) == "ftyp" -> {
                val brand = ascii(8, 12).lowercase()
                when {
                    brand in imageBrands -> SniffedMedia("heic", false)
                    brand == "qt  " -> SniffedMedia("mov", true)
                    brand.startsWith("3g") -> SniffedMedia("3gp", true)
                    else -> SniffedMedia("mp4", true)
                }
            }
            // Matroska / WebM (EBML).
            head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() ->
                SniffedMedia("webm", true)
            else -> null
        }
    }

    fun sniff(file: File): SniffedMedia? {
        val head = ByteArray(HEAD_SIZE)
        val read = file.inputStream().use { it.read(head) }
        return if (read < HEAD_SIZE) null else sniff(head)
    }
}
