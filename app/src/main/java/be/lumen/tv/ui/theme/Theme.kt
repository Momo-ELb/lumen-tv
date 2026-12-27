package be.lumen.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** Palette noire OLED du launcher. */
object LumenColors {
    val Background = Color.Black
    val Card = Color(0xFF18181B)
    val CardAlt = Color(0xFF27272A)
    val Border = Color(0xFF3F3F46)
    val BorderLight = Color(0xFF71717A)
    val Muted = Color(0xFFA1A1AA)
    val Light = Color(0xFFD4D4D8)
    val On = Color(0xFF4ADE80)
    val Standby = Color(0xFFFBBF24)
    val Off = Color(0xFF71717A)
    val Accent = Color(0xFF0070D1)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LumenTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = LumenColors.Background,
            onBackground = Color.White,
            surface = LumenColors.Card,
            onSurface = Color.White,
            surfaceVariant = LumenColors.CardAlt,
            onSurfaceVariant = LumenColors.Muted,
            primary = Color.White,
            onPrimary = Color.Black,
            border = LumenColors.Border,
        ),
        content = content,
    )
}
