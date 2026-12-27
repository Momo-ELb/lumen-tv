package be.lumen.tv.data

import java.util.Locale
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import be.lumen.tv.model.BuiltInWallpaper
import be.lumen.tv.model.WallpaperChoice
import org.json.JSONObject
import java.io.File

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

    /** Images présentes dans la TV ou sur une clé USB (nécessite la permission lecture). */
    fun localImages(limit: Int = 200): List<Uri> {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val uris = ArrayList<Uri>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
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

    /** Ce que Coil doit charger pour un choix donné (URL, Uri, File) ou null = fond noir. */
    fun modelFor(choice: WallpaperChoice): Any? = when (choice) {
        WallpaperChoice.None -> null
        is WallpaperChoice.BuiltIn -> builtInById(choice.id)?.url
        is WallpaperChoice.Local -> Uri.parse(choice.uri)
        is WallpaperChoice.Uploaded -> File(choice.path).takeIf { it.exists() }
    }
}
