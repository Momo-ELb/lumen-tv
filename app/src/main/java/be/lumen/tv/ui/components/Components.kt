package be.lumen.tv.ui.components

import be.lumen.tv.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import be.lumen.tv.model.FocusEffect
import be.lumen.tv.model.SurfaceStyle
import be.lumen.tv.ui.theme.LumenColors
import android.os.Build
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * Surface cliquable avec le style de focus du launcher : bord blanc, léger zoom, halo coloré.
 * Toute tuile, bouton ou ligne de réglage passe par ici pour garder un rendu cohérent.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    container: Color = LumenColors.Card,
    focusedContainer: Color = container,
    contentColor: Color = Color.White,
    glowColor: Color? = null,
    scale: Float = 1.05f,
    borderInset: Dp = 3.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    // Effet de focus choisi dans Apparence (v0.6) : même composant partout, réglage commun.
    val effect = LumenColors.focus
    val focusedScale = when (effect) {
        FocusEffect.SUBTLE -> 1f
        FocusEffect.ZOOM -> scale + ZOOM_EXTRA
        FocusEffect.GLOW, FocusEffect.BORDER -> scale
    }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = contentColor,
            focusedContainerColor = focusedContainer,
            focusedContentColor = contentColor,
            pressedContainerColor = focusedContainer,
            pressedContentColor = contentColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        border = if (effect == FocusEffect.ZOOM) {
            ClickableSurfaceDefaults.border()
        } else {
            ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White), inset = borderInset, shape = shape),
            )
        },
        glow = if (glowColor != null && effect == FocusEffect.GLOW) {
            // Halo à la couleur d'accent du thème (blanc dans le thème Nuit), avec la transparence demandée.
            ClickableSurfaceDefaults.glow(focusedGlow = Glow(elevationColor = LumenColors.Highlight.copy(alpha = glowColor.alpha), elevation = 16.dp))
        } else {
            ClickableSurfaceDefaults.glow()
        },
        content = content,
    )
}

private const val ZOOM_EXTRA = 0.04f

/** Bouton pilule (blanc = action principale). */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    selected: Boolean = false,
) {
    val container = when {
        primary || selected -> Color.White
        else -> LumenColors.Card
    }
    val content = if (primary || selected) Color.Black else Color.White
    FocusSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        container = container,
        contentColor = content,
        scale = 1.04f,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
        )
    }
}

/** Bouton rond avec icône (retour, réglages…). */
@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    icon: @Composable () -> Unit,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        container = LumenColors.surface(0.85f),
        scale = 1.1f,
        borderInset = 2.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { icon() }
    }
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val back = stringResource(R.string.common_back)
    RoundIconButton(onClick = onBack, contentDescription = back, modifier = modifier) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** En-tête d'écran : retour + titre + sous-titre, action à droite. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack = onBack)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(subtitle, fontSize = 11.sp, color = LumenColors.Muted)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Libellé de section en capitales espacées ("SOURCES", "APPS"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = LumenColors.Muted) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 2.sp,
        color = color,
    )
}

/** Interrupteur dessiné (le focus est porté par la ligne qui le contient). */
@Composable
fun TogglePill(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(32.dp)
            .height(18.dp)
            .background(if (checked) LumenColors.On else LumenColors.Border, RoundedCornerShape(999.dp))
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .background(if (checked) Color.Black else Color.White, CircleShape),
        )
    }
}

/** Ligne de réglage : titre + sous-titre à gauche, interrupteur ou texte à droite. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.Card,
        focusedContainer = LumenColors.CardAlt,
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                if (subtitle != null) {
                    Text(subtitle, fontSize = 9.sp, color = LumenColors.Muted)
                }
            }
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SettingRow(title = title, subtitle = subtitle, onClick = { onToggle(!checked) }, modifier = modifier) {
        TogglePill(checked = checked)
    }
}

/** Barre d'aide en bas d'écran : touche + action. */
@Composable
fun HintBar(vararg hints: Pair<String, String>, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            hints.forEach { (key, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        key,
                        modifier = Modifier
                            .border(1.dp, LumenColors.BorderLight, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(label, fontSize = 9.sp, color = LumenColors.Light)
                }
            }
        }
        if (trailing != null) {
            Text(trailing, fontSize = 9.sp, color = LumenColors.Light)
        }
    }
}

/** Fond d'écran plein écran + voile sombre (lisibilité, OLED). */
@Composable
fun Backdrop(model: Any?, dimPercent: Int, blur: Boolean, modifier: Modifier = Modifier) {
    // Surfaces en verre : fond légèrement flouté (RenderEffect, Android 12+ ; sans effet sur la AG9).
    val glass = LumenColors.surfaces == SurfaceStyle.GLASS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val radius = when {
        blur -> 10.dp
        glass -> 6.dp
        else -> 0.dp
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (radius > 0.dp) Modifier.blur(radius) else Modifier),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = (dimPercent / 100f).coerceIn(0f, 1f))),
        )
    }
}

/** Voile OLED quand la télécommande n'a pas été touchée depuis un moment. */
@Composable
fun IdleOverlay(visible: Boolean) {
    if (visible) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f)),
        )
    }
}

/** QR code (ZXing) que le téléphone scanne pour ouvrir la page d'envoi de Lumen TV. */
@Composable
fun QrImage(text: String, modifier: Modifier = Modifier, sizePx: Int = 512) {
    val bitmap = remember(text, sizePx) { qrBitmap(text, sizePx) }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = stringResource(R.string.common_qr_code),
        modifier = modifier.background(Color.White, RoundedCornerShape(8.dp)).padding(6.dp),
    )
}

private fun qrBitmap(text: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        val row = y * size
        for (x in 0 until size) {
            pixels[row + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, size, 0, 0, size, size) }
}
