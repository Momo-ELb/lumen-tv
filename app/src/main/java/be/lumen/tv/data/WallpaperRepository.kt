package be.lumen.tv.data

import java.util.Locale
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import be.lumen.tv.data.upload.MediaSniffer
import be.lumen.tv.model.BuiltInWallpaper
import be.lumen.tv.model.SharedMedia
import be.lumen.tv.model.WallpaperChoice
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Catalogue intégré, images locales (MediaStore) et photos envoyées depuis le téléphone. */
@Singleton
class WallpaperRepository @Inject constructor(@ApplicationContext private val context: Context) {

    /** Les 10 photos libres de droits du catalogue (assets/wallpapers.json). */
    val builtIn: List<BuiltInWallpaper> by lazy {
        runCatching {
            val raw = context.assets.open("wallpapers.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(raw).getJSONArray("wallpapers")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BuiltInWallpaper(
                    id = o.getString("id"),
                    // Titre traduit ({"en","fr","nl"}) dans la langue de la TV, l'anglais à défaut.
                    title = o.optJSONObject("title")?.let { t ->
                        t.optString(Locale.getDefault().language).ifBlank { t.optString("en") }
                    } ?: o.getString("title"),
                    url = o.getString("url"),
                    author = o.optString("author", ""),
                    page = o.optString("page", ""),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun builtInById(id: String): BuiltInWallpaper? = builtIn.firstOrNull { it.id == id }

    /** Dossier des photos envoyées depuis le téléphone. */
    val uploadsDir: File
        get() = File(context.filesDir, "phone_photos").apply { mkdirs() }

    fun uploadedPhotos(): List<File> =
        uploadsDir.listFiles { f -> f.isFile && f.length() > 0 && !f.name.endsWith(".part") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun deleteUploaded(file: File): Boolean =
        file.parentFile?.canonicalPath == uploadsDir.canonicalPath && file.delete()

    /** Vidéos envoyées depuis le téléphone ou partagées par une app de la TV (v0.5 : lues en plein écran). */
    val videosDir: File
        get() = File(context.filesDir, "phone_videos").apply { mkdirs() }

    fun videos(): List<File> =
        videosDir.listFiles { f -> f.isFile && f.length() > 0 && !f.name.endsWith(".part") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun deleteVideo(file: File): Boolean =
        file.parentFile?.canonicalPath == videosDir.canonicalPath && file.delete()

    /**
     * Copie une image ou une vidéo partagée par une autre app (« Utiliser dans Lumen TV ») dans
     * phone_photos/ ou phone_videos/. Le type est reconnu par les premiers octets ; null si ce n'est
     * ni l'un ni l'autre, ou si la copie échoue.
     */
    fun importShared(uri: Uri): SharedMedia? {
        val staging = File(uploadsDir, "partage-${System.nanoTime()}.part")
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source -> staging.outputStream().use { source.copyTo(it) } }
            val sniffed = MediaSniffer.sniff(staging) ?: return null
            val dir = if (sniffed.video) videosDir else uploadsDir
            val prefix = if (sniffed.video) "video" else "photo"
            val dest = File(dir, "$prefix-${System.currentTimeMillis()}.${sniffed.extension}")
            if (!staging.renameTo(dest)) staging.copyTo(dest, overwrite = true)
            SharedMedia(dest.absolutePath, sniffed.video)
        } catch (e: IOException) {
            Log.w("WallpaperRepository", "Partage illisible", e)
            null
        } catch (e: SecurityException) {
            Log.w("WallpaperRepository", "Partage refusé", e)
            null
        } finally {
            staging.delete()
        }
    }

    /** Copie une photo reçue (téléphone ou partage) dans tile_images pour une tuile. */
    fun copyToTileImages(path: String): String? = runCatching {
        val source = File(path)
        val dest = File(tileImagesDir, "tuile-${System.currentTimeMillis()}.${source.extension.ifBlank { "jpg" }}")
        source.copyTo(dest, overwrite = true)
        dest.absolutePath
    }.getOrNull()

    /** Images choisies pour les tuiles des consoles (envoyées depuis le téléphone ou copiées depuis la TV). */
    val tileImagesDir: File
        get() = File(context.filesDir, "tile_images").apply { mkdirs() }

    fun tileImages(): List<File> =
        tileImagesDir.listFiles { f -> f.isFile && f.length() > 0 && !f.name.endsWith(".part") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    /** Copie une image de la TV / clé USB dans tile_images (l'accès à l'Uri peut ne pas durer). */
    fun importTileImage(uri: Uri): String? = runCatching {
        val extension = when (context.contentResolver.getType(uri)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val dest = File(tileImagesDir, "tuile-${System.currentTimeMillis()}.$extension")
        val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
        input.use { source -> dest.outputStream().use { source.copyTo(it) } }
        dest.absolutePath
    }.getOrNull()

    /**
     * Supprime les images de tuile qui ne servent plus. Les fichiers récents (< 10 min) sont gardés :
     * ils peuvent appartenir à une assignation en cours d'édition.
     */
    fun cleanupTileImages(keep: Set<String>) {
        val limit = System.currentTimeMillis() - 10 * 60 * 1000L
        tileImagesDir.listFiles()?.forEach { f ->
            if (f.absolutePath !in keep && f.lastModified() < limit) f.delete()
        }
    }

    /** Images présentes dans la TV ou sur une clé USB (nécessite la permission lecture), d'un dossier si [bucketId]. */
    fun localImages(limit: Int = 200, bucketId: String? = null): List<Uri> {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val uris = ArrayList<Uri>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                bucketId?.let { "${MediaStore.Images.ImageColumns.BUCKET_ID} = ?" },
                bucketId?.let { arrayOf(it) },
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext() && uris.size < limit) {
                    val id = cursor.getLong(idCol)
                    uris += ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        }
        return uris
    }

    /** Dossiers d'images de la TV ou de la clé USB (album tournant), du plus fourni au moins fourni. */
    fun localFolders(): List<LocalFolder> {
        val counts = LinkedHashMap<String, LocalFolder>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.ImageColumns.BUCKET_ID, MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.ImageColumns.BUCKET_ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol).orEmpty()
                    val previous = counts[id]
                    counts[id] = LocalFolder(id, name.ifBlank { previous?.name.orEmpty() }, (previous?.count ?: 0) + 1)
                }
            }
        }
        return counts.values.sortedByDescending { it.count }
    }

    /** Vidéos Pexels téléchargées pour le fond d'écran (hors-ligne, 3 au plus). */
    val webVideosDir: File
        get() = File(context.filesDir, "wallpaper_videos").apply { mkdirs() }

    /** Garde la vidéo active et les plus récentes ; supprime le reste (et les téléchargements interrompus). */
    fun cleanupWebVideos(keep: String?, max: Int = 3) {
        val files = webVideosDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var kept = 0
        files.forEach { f ->
            val active = f.absolutePath == keep
            val recent = !f.name.endsWith(".part") && kept < max
            if (active || recent) kept++ else f.delete()
        }
    }

    /** Ce que Coil doit charger pour un choix donné (URL, Uri, File) ou null = fond noir, vidéo ou album. */
    fun modelFor(choice: WallpaperChoice): Any? = when (choice) {
        WallpaperChoice.None, WallpaperChoice.Album, is WallpaperChoice.Video -> null
        is WallpaperChoice.BuiltIn -> builtInById(choice.id)?.url
        is WallpaperChoice.Local -> Uri.parse(choice.uri)
        is WallpaperChoice.Uploaded -> File(choice.path).takeIf { it.exists() }
        is WallpaperChoice.Web -> choice.url
    }

    /** Texte de la plaque du mode Art : titre et auteur du catalogue, crédit Pexels, sinon rien. */
    fun captionFor(choice: WallpaperChoice): String = when (choice) {
        is WallpaperChoice.BuiltIn -> builtInById(choice.id)?.let { w -> listOf(w.title, w.author).filter { it.isNotBlank() }.joinToString(" · ") }.orEmpty()
        else -> choice.credit
    }
}

/** Un dossier d'images de la TV (bucket MediaStore). */
data class LocalFolder(val id: String, val name: String, val count: Int)
