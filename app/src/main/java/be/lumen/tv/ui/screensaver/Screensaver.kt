package be.lumen.tv.ui.screensaver

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.Weather
import be.lumen.tv.model.WeatherKind
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.WallpaperBackdrop
import be.lumen.tv.util.rememberClock
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Écran de veille (DreamService d'Android TV et veille de Lumen sur l'accueil) : fond, vidéo ou diaporama
 * assombri, horloge et météo en bas à gauche, météo animée par-dessus, pixel shift chaque minute (OLED).
 */
@Composable
fun ScreensaverContent(
    source: BackdropSource,
    art: ArtFrame?,
    showClock: Boolean,
    weather: Weather?,
    animatedWeather: Boolean,
    modifier: Modifier = Modifier,
) {
    var shift by remember { mutableStateOf(IntOffset.Zero) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(PIXEL_SHIFT_MS)
            shift = IntOffset(Random.nextInt(-SHIFT_PX, SHIFT_PX + 1), Random.nextInt(-SHIFT_PX, SHIFT_PX + 1))
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .testTag(TestTags.SCREENSAVER),
    ) {
        WallpaperBackdrop(source = source, dimPercent = SAVER_DIM, blur = false, art = art)
        if (animatedWeather && weather != null) WeatherAnimation(WeatherKind.of(weather.code))
        if (showClock) {
            val clock = rememberClock()
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset { shift }
                    .padding(start = 24.dp, bottom = 22.dp),
            ) {
                Text(clock.time, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f))
                val parts = listOfNotNull(
                    clock.date,
                    weather?.labelRes?.takeIf { it != 0 }?.let { stringResource(it) },
                    weather?.let { stringResource(R.string.saver_temperature, it.temperatureC) },
                )
                Text(parts.joinToString(" · "), fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
            }
        }
    }
}

/**
 * Météo animée, dessinée (aucune image) : pluie, neige, orage, brouillard, nuages ou soleil.
 * Les particules sont calculées à partir d'une phase qui tourne en boucle.
 */
@Composable
fun WeatherAnimation(kind: WeatherKind, modifier: Modifier = Modifier) {
    if (kind == WeatherKind.UNKNOWN) return
    val transition = rememberInfiniteTransition(label = "weather")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationFor(kind), easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val drops = remember(kind) { particles(kind) }
    Canvas(
        modifier
            .fillMaxSize()
            .testTag(TestTags.WEATHER_ANIMATION),
    ) {
        when (kind) {
            WeatherKind.RAIN -> rain(drops, phase, flash = false)
            WeatherKind.STORM -> rain(drops, phase, flash = true)
            WeatherKind.SNOW -> snow(drops, phase)
            WeatherKind.FOG -> fog(phase)
            WeatherKind.CLOUDY -> clouds(phase)
            WeatherKind.CLEAR -> sun(phase)
            WeatherKind.UNKNOWN -> Unit
        }
    }
}

/** Une particule : position de départ (0..1), vitesse relative et taille. */
internal data class Particle(val x: Float, val y: Float, val speed: Float, val size: Float)

internal fun particles(kind: WeatherKind, random: Random = Random(SEED)): List<Particle> {
    val count = when (kind) {
        WeatherKind.RAIN, WeatherKind.STORM -> 90
        WeatherKind.SNOW -> 70
        else -> 0
    }
    return List(count) { Particle(random.nextFloat(), random.nextFloat(), 0.6f + random.nextFloat() * 0.8f, 0.5f + random.nextFloat()) }
}

private fun durationFor(kind: WeatherKind): Int = when (kind) {
    WeatherKind.RAIN, WeatherKind.STORM -> 1_400
    WeatherKind.SNOW -> 9_000
    WeatherKind.FOG, WeatherKind.CLOUDY -> 40_000
    else -> 8_000
}

/** Position verticale (0..1, en boucle) d'une particule à la phase donnée. */
internal fun fall(p: Particle, phase: Float): Float = (p.y + phase * p.speed) % 1f

private fun DrawScope.rain(drops: List<Particle>, phase: Float, flash: Boolean) {
    val length = size.height * 0.035f
    drops.forEach { p ->
        val y = fall(p, phase) * (size.height + length) - length
        val x = p.x * size.width
        drawLine(
            color = Color.White.copy(alpha = 0.28f),
            start = Offset(x, y),
            end = Offset(x - length * 0.25f, y + length * p.size),
            strokeWidth = 1.2f * p.size,
            cap = StrokeCap.Round,
        )
    }
    // Orage : un éclair discret une fois par tour.
    if (flash && phase in 0.02f..0.06f) drawRect(Color.White.copy(alpha = 0.10f))
}

private fun DrawScope.snow(flakes: List<Particle>, phase: Float) {
    flakes.forEach { p ->
        val y = fall(p, phase) * size.height
        val drift = sin((phase * 2 * PI + p.x * 10).toFloat()) * size.width * 0.01f
        drawCircle(Color.White.copy(alpha = 0.55f), radius = 2.2f * p.size + 1f, center = Offset(p.x * size.width + drift, y))
    }
}

private fun DrawScope.fog(phase: Float) {
    repeat(3) { i ->
        val y = size.height * (0.35f + i * 0.2f)
        val x = (phase + i / 3f) % 1f * size.width
        drawOval(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = Offset(x, y), radius = size.width * 0.35f),
            topLeft = Offset(x - size.width * 0.35f, y - size.height * 0.12f),
            size = Size(size.width * 0.7f, size.height * 0.24f),
        )
    }
}

private fun DrawScope.clouds(phase: Float) {
    repeat(3) { i ->
        val x = ((phase + i * 0.37f) % 1f) * (size.width * 1.4f) - size.width * 0.2f
        val y = size.height * (0.08f + i * 0.09f)
        drawOval(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), center = Offset(x, y), radius = size.width * 0.18f),
            topLeft = Offset(x - size.width * 0.18f, y - size.height * 0.07f),
            size = Size(size.width * 0.36f, size.height * 0.14f),
        )
    }
}

private fun DrawScope.sun(phase: Float) {
    val pulse = 0.5f + 0.5f * sin((phase * 2 * PI).toFloat())
    val center = Offset(size.width * 0.86f, size.height * 0.12f)
    val radius = size.height * (0.22f + 0.03f * pulse)
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x33FFD27A), Color.Transparent), center = center, radius = radius),
        radius = radius,
        center = center,
    )
}

private const val PIXEL_SHIFT_MS = 60_000L
private const val SHIFT_PX = 8
private const val SAVER_DIM = 35
private const val SEED = 7

/** Veille de Lumen sur l'accueil (délai de « Veille auto » ou aperçu) : se ferme à la première touche. */
@Composable
fun InAppScreensaver(vm: MainViewModel, settings: AppSettings) {
    val album by vm.albumImages.collectAsState()
    val weather by vm.weather.collectAsState()
    val source = remember(settings.screensaver, settings.wallpaper, settings.album, album) { vm.screensaverSource(settings, album) }
    ScreensaverContent(
        source = source,
        art = settings.art.takeIf { it.onScreensaver },
        showClock = settings.screensaver.clock,
        weather = weather,
        animatedWeather = settings.screensaver.weather,
    )
}
