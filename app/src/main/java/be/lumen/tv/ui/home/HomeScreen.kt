package be.lumen.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputState
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.components.Backdrop
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.IdleOverlay
import be.lumen.tv.ui.components.RoundIconButton
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.util.rememberClock

/** Accueil A : horloge, tuiles sources HDMI, rangée d'apps, aide. */
@Composable
fun HomeScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val apps by vm.apps.collectAsState()
    val idle by vm.idle.collectAsState()
    val weather by vm.weather.collectAsState()
    val clock = rememberClock()

    // Pixel shift OLED : quand l'écran est atténué, tout le contenu glisse de quelques pixels par minute.
    val shift by produceState(IntOffset.Zero, idle) {
        if (!idle) {
            value = IntOffset.Zero
        } else {
            while (true) {
                delay(60_000)
                value = IntOffset(Random.nextInt(-4, 5), Random.nextInt(-4, 5))
            }
        }
    }

    val dateLine = buildString {
        append(clock.date)
        weather?.let { w ->
            append(" · ${w.temperatureC} °C à ${w.place}")
            if (w.description.isNotBlank()) append(" · ${w.description.lowercase()}")
        }
    }

    val visibleInputs = remember(inputs, settings.assignments, settings.kidsMode) {
        if (settings.kidsMode) inputs.filter { settings.assignments[it.inputId]?.hideInKids != true } else inputs
    }
    val rowApps = remember(apps, settings.favorites) {
        val favorites = settings.favorites.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
        if (favorites.isNotEmpty()) favorites else apps.take(8)
    }

    val firstTile = remember { FocusRequester() }
    LaunchedEffect(visibleInputs.isNotEmpty()) {
        if (visibleInputs.isNotEmpty()) runCatching { firstTile.requestFocus() }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(model = vm.wallpaperModel(settings), dimPercent = settings.dimPercent, blur = settings.blur)

        Column(
            Modifier
                .fillMaxSize()
                .offset { shift }
                .padding(horizontal = 32.dp, vertical = 28.dp),
        ) {
            // ---- Barre du haut : horloge + raccourcis ----
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(clock.time, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = (-1).sp)
                    Text(dateLine, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LumenColors.Light)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(onClick = { vm.navigate(Screen.Decoration) }, contentDescription = "Décoration") {
                        Icon(Icons.Filled.Star, contentDescription = "Décoration", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    RoundIconButton(onClick = { vm.navigate(Screen.Settings) }, contentDescription = "Réglages rapides") {
                        Icon(Icons.Filled.Settings, contentDescription = "Réglages rapides", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(Modifier.height(36.dp))

            // ---- Sources ----
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                SectionLabel("Sources", color = LumenColors.Light)
                Spacer(Modifier.weight(1f))
                Text("Appui long sur une tuile pour la modifier", fontSize = 10.sp, color = LumenColors.Light)
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(visibleInputs, key = { it.inputId }) { input ->
                    val modifier = if (input == visibleInputs.first()) Modifier.focusRequester(firstTile) else Modifier
                    SourceTile(
                        input = input,
                        assignment = settings.assignments[input.inputId],
                        onClick = { vm.switchTo(input) },
                        onLongClick = { vm.navigate(Screen.Assign(input.inputId)) },
                        modifier = modifier,
                    )
                }
                if (!settings.kidsMode) {
                    item {
                        AddSourceTile(onClick = { vm.navigate(Screen.Assign(null)) })
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // ---- Apps ----
            SectionLabel("Apps", color = LumenColors.Light)
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            ) {
                items(rowApps, key = { it.packageName }) { app ->
                    AppTile(
                        app = app,
                        showBanner = settings.appBanners,
                        onClick = { vm.launchApp(app) },
                        onLongClick = { vm.openAppMenu(app) },
                    )
                }
                if (!settings.kidsMode) {
                    item { AllAppsTile(onClick = { vm.navigate(Screen.AllApps) }) }
                }
            }

            Spacer(Modifier.weight(1f))

            HintBar(
                "OK" to "Ouvrir",
                "1–4" to "Changer de source",
                "Maintenir OK" to "Options",
                trailing = when {
                    settings.kidsMode -> "Mode enfants"
                    settings.oledProtection -> "Protection OLED active"
                    else -> null
                },
            )
        }

        IdleOverlay(visible = idle)
    }
}

/** Petit point d'état : allumée / veille / débranchée. */
@Composable
internal fun StateDot(input: HdmiInput) {
    val (color, label) = when (input.state) {
        InputState.ON -> LumenColors.On to "Allumée"
        InputState.STANDBY -> LumenColors.Standby to "Veille"
        InputState.DISCONNECTED -> LumenColors.Off to "Débranchée"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
