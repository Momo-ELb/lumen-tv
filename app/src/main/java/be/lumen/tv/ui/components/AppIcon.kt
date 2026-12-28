package be.lumen.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.model.IconStyle
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Icône d'une app dans le style choisi (Apparence → Icônes) : d'origine, sur plaque de sa couleur dominante,
 * en contour gris ou en néon à la couleur d'accent. L'icône vient toujours de l'app ou du pack d'icônes installé.
 */
@Composable
fun AppIcon(app: TvApp, size: Dp, modifier: Modifier = Modifier) {
    when (LumenColors.iconStyle) {
        IconStyle.ORIGINAL -> AsyncImage(model = app.icon, contentDescription = null, modifier = modifier.size(size))
        IconStyle.PLATE -> {
            val plate by produceState(WallpaperColorsRepository.DEFAULT_PLATE, app.packageName, app.icon) {
                value = runCatching {
                    WallpaperColorsRepository.dominantOf(app.packageName + "@" + System.identityHashCode(app.icon), app.icon)
                }.getOrDefault(WallpaperColorsRepository.DEFAULT_PLATE)
            }
            Box(
                modifier
                    .size(size)
                    .background(Color(plate), RoundedCornerShape(size * PLATE_CORNER)),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(model = app.icon, contentDescription = null, modifier = Modifier.size(size * PLATE_ICON))
            }
        }
        IconStyle.OUTLINE -> Box(
            modifier
                .size(size)
                .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                .padding(size * OUTLINE_PADDING),
        ) {
            AsyncImage(model = app.icon, contentDescription = null, colorFilter = grayscale, modifier = Modifier.fillMaxSize())
        }
        IconStyle.NEON -> {
            val accent = LumenColors.Highlight
            Box(
                modifier
                    .size(size)
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = app.icon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(accent, BlendMode.SrcAtop),
                    modifier = Modifier.size(size * NEON_ICON),
                )
            }
        }
    }
}

private const val PLATE_CORNER = 0.22f
private const val PLATE_ICON = 0.68f
private const val OUTLINE_PADDING = 0.16f
private const val NEON_ICON = 0.72f
