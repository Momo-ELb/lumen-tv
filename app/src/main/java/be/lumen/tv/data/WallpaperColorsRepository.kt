package be.lumen.tv.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Couleurs tirées d'une image : accent (vif) et teinte sombre pour les surfaces. */
data class ImageColors(val accent: Int, val dark: Int?)

/**
 * Couleurs du fond d'écran et des icônes (androidx.palette). Le fond est réduit à 96 px avant l'analyse ;
 * les couleurs des icônes sont gardées en mémoire (une analyse par icône).
 */
@Singleton
class WallpaperColorsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun colorsOf(model: Any?): ImageColors? {
        if (model == null) return null
        val request = ImageRequest.Builder(context).data(model).size(SAMPLE_PX).allowHardware(false).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        val bitmap = result.drawable.toBitmap(SAMPLE_PX, SAMPLE_PX, Bitmap.Config.ARGB_8888)
        return withContext(Dispatchers.Default) { colorsOf(Palette.from(bitmap).generate()) }
    }

    companion object {
        private const val SAMPLE_PX = 96
        private const val ICON_PX = 48
        const val DEFAULT_PLATE = 0xFF3F3F46.toInt()
        private val iconColors = ConcurrentHashMap<String, Int>()

        /** Couleur dominante d'une icône d'app (style « plaque »), mise en cache par clé. */
        suspend fun dominantOf(key: String, icon: Drawable): Int {
            iconColors[key]?.let { return it }
            val bitmap = withContext(Dispatchers.Main.immediate) { icon.toBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888) }
            val color = withContext(Dispatchers.Default) {
                val palette = Palette.from(bitmap).generate()
                palette.getDominantColor(palette.getVibrantColor(DEFAULT_PLATE))
            }
            iconColors[key] = color
            return color
        }

        fun colorsOf(palette: Palette): ImageColors? {
            val accent = (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch)?.rgb ?: return null
            val dark = (palette.darkMutedSwatch ?: palette.darkVibrantSwatch)?.rgb
            return ImageColors(accent, dark)
        }
    }
}
