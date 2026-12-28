package be.lumen.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import be.lumen.tv.R
import be.lumen.tv.data.ImageColors
import be.lumen.tv.model.Appearance
import be.lumen.tv.model.FocusEffect
import be.lumen.tv.model.FontChoice
import be.lumen.tv.model.IconStyle
import be.lumen.tv.model.SurfaceStyle
import be.lumen.tv.model.ThemePreset

/** Couleurs d'un thème : surfaces, textes secondaires et accent (le fond reste noir pour l'OLED). */
data class ThemePalette(
    val card: Color,
    val cardAlt: Color,
    val border: Color,
    val borderLight: Color,
    val muted: Color,
    val light: Color,
    /** Accent : halo du focus, barres d'avancement, choix sélectionnés. Blanc dans le thème Nuit. */
    val highlight: Color,
) {
    companion object {
        fun of(preset: ThemePreset): ThemePalette = when (preset) {
            ThemePreset.NIGHT -> ThemePalette(Color(0xFF18181B), Color(0xFF27272A), Color(0xFF3F3F46), Color(0xFF71717A), Color(0xFFA1A1AA), Color(0xFFD4D4D8), Color.White)
            ThemePreset.SLATE -> ThemePalette(Color(0xFF1E293B), Color(0xFF334155), Color(0xFF475569), Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFFCBD5E1), Color(0xFF38BDF8))
            ThemePreset.OCEAN -> ThemePalette(Color(0xFF0C2A3A), Color(0xFF0F3B52), Color(0xFF155E75), Color(0xFF2B7A93), Color(0xFF94C9DA), Color(0xFFCDEBF5), Color(0xFF22D3EE))
            ThemePreset.FOREST -> ThemePalette(Color(0xFF14261B), Color(0xFF1C3626), Color(0xFF2F5D3E), Color(0xFF4F7D5D), Color(0xFF9DBFA8), Color(0xFFD1E7D8), Color(0xFF4ADE80))
            ThemePreset.SAND -> ThemePalette(Color(0xFF2A2118), Color(0xFF3A2E22), Color(0xFF5E4630), Color(0xFF8C6E52), Color(0xFFC9B79F), Color(0xFFEBDCC8), Color(0xFFFBBF24))
        }

        /** Thème teinté par le fond : accent = couleur vive de l'image, surfaces légèrement teintées de sa couleur sombre. */
        fun tinted(base: ThemePalette, colors: ImageColors): ThemePalette {
            val dark = colors.dark?.let { Color(it) }
            fun tint(c: Color, amount: Float) = if (dark == null) c else lerp(c, dark, amount)
            return base.copy(
                card = tint(base.card, 0.35f),
                cardAlt = tint(base.cardAlt, 0.3f),
                border = tint(base.border, 0.25f),
                highlight = Color(colors.accent),
            )
        }
    }
}

/**
 * Palette de l'interface. Les valeurs sont des états Compose : changer d'apparence recompose tout ce qui les lit,
 * sans passer les couleurs à chaque écran. [apply] est appelé par LumenTvApp quand l'apparence ou le fond change.
 */
object LumenColors {
    var palette by mutableStateOf(ThemePalette.of(ThemePreset.NIGHT))
        private set
    var surfaces by mutableStateOf(SurfaceStyle.TRANSLUCENT)
        private set
    var focus by mutableStateOf(FocusEffect.GLOW)
        private set
    var iconStyle by mutableStateOf(IconStyle.ORIGINAL)
        private set

    val Background = Color.Black
    val Card: Color get() = palette.card
    val CardAlt: Color get() = palette.cardAlt
    val Border: Color get() = palette.border
    val BorderLight: Color get() = palette.borderLight
    val Muted: Color get() = palette.muted
    val Light: Color get() = palette.light
    val Highlight: Color get() = palette.highlight
    val On = Color(0xFF4ADE80)
    val Standby = Color(0xFFFBBF24)
    val Off = Color(0xFF71717A)

    /** Bleu de la tuile PS5 d'exemple (pas une couleur de thème). */
    val Accent = Color(0xFF0070D1)

    /** Fond d'une carte de l'accueil selon le style de surfaces ([alpha] = transparence en mode translucide). */
    fun surface(alpha: Float): Color = when (surfaces) {
        SurfaceStyle.SOLID -> palette.card
        SurfaceStyle.TRANSLUCENT -> palette.card.copy(alpha = alpha)
        SurfaceStyle.GLASS -> Color.White.copy(alpha = GLASS_ALPHA)
    }

    /** Contour d'une carte de l'accueil (plus visible en verre). */
    val surfaceBorder: Color
        get() = if (surfaces == SurfaceStyle.GLASS) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f)

    fun apply(appearance: Appearance, colors: ImageColors?) {
        val base = ThemePalette.of(appearance.theme)
        palette = if (appearance.wallpaperColors && colors != null) ThemePalette.tinted(base, colors) else base
        surfaces = appearance.surfaces
        focus = appearance.focus
        iconStyle = appearance.iconStyle
    }

    private const val GLASS_ALPHA = 0.12f
}

/**
 * Familles des polices embarquées : graisses 400 et 700 de chaque police (instances statiques tirées des fichiers
 * variables de Google Fonts, sans API de variation), les graisses intermédiaires prennent la plus proche.
 */
object LumenFonts {
    private fun family(regular: Int, bold: Int): FontFamily =
        FontFamily(Font(regular, FontWeight.Normal), Font(bold, FontWeight.Bold))

    val lexend: FontFamily by lazy { family(R.font.lexend_regular, R.font.lexend_bold) }
    val nunito: FontFamily by lazy { family(R.font.nunito_regular, R.font.nunito_bold) }
    val spaceGrotesk: FontFamily by lazy { family(R.font.space_grotesk_regular, R.font.space_grotesk_bold) }
    val atkinson: FontFamily by lazy { family(R.font.atkinson_regular, R.font.atkinson_bold) }

    fun of(choice: FontChoice): FontFamily? = when (choice) {
        FontChoice.SYSTEM -> null
        FontChoice.LEXEND -> lexend
        FontChoice.NUNITO -> nunito
        FontChoice.ATKINSON -> atkinson
        FontChoice.SPACE_GROTESK -> spaceGrotesk
    }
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
