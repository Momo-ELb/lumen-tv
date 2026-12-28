package be.lumen.tv.ui.home

import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.data.NetworkKind
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.HomeScenario
import be.lumen.tv.model.InputState
import be.lumen.tv.model.Weather
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.IdleOverlay
import be.lumen.tv.ui.components.WallpaperBackdrop
import be.lumen.tv.data.upload.PhoneServer
import be.lumen.tv.ui.components.RoundIconButton
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.util.rememberClock
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Accueil modulable (v0.4) : horloge + capsule d'état, puis les rangées de la mise en page
 * (Sources HDMI, rangées d'apps, widgets) et le Dock en bas.
 */
@Composable
fun HomeScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val apps by vm.apps.collectAsState()
    val idle by vm.idle.collectAsState()
    val resting by vm.resting.collectAsState()
    val weather by vm.weather.collectAsState()
    val network by vm.network.collectAsState()
    val widgets by vm.widgets.collectAsState()
    val internet by vm.internet.collectAsState()
    val house by vm.house.collectAsState()
    val localIp = remember(network) { PhoneServer.localIpv4() }
    val content by vm.content.collectAsState()
    val nowPlaying by vm.nowPlaying.collectAsState()
    val clock = rememberClock()
    val layout = settings.homeLayout
    val kids = settings.kidsMode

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

    val appsByPackage = remember(apps, settings.hiddenApps) {
        apps.filter { it.packageName !in settings.hiddenApps }.associateBy { it.packageName }
    }
    val resolve: (List<HomeItem>) -> List<RowEntry> = remember(appsByPackage, layout.folders) {
        { items ->
            items.mapNotNull { item ->
                when (item) {
                    is HomeItem.App -> appsByPackage[item.packageName]?.let { RowEntry.App(it, item.big) }
                    is HomeItem.Folder -> layout.folder(item.id)?.let { f ->
                        RowEntry.Folder(f, f.apps.mapNotNull(appsByPackage::get))
                    }
                    is HomeItem.Widget -> null
                }
            }
        }
    }
    val visibleInputs = remember(inputs, settings.assignments, kids) {
        if (kids) inputs.filter { settings.assignments[it.inputId]?.hideInKids != true } else inputs
    }
    val rows = remember(layout.rows, kids) { layout.rows.filter { !kids || !it.hideInKids } }

    // Contenus des apps : jamais ceux d'une app masquée, ni (en mode enfants) d'une app non autorisée.
    val allowedContent: (String) -> Boolean = remember(settings.hiddenApps, kids, settings.kidsAllowedApps) {
        { pkg -> pkg !in settings.hiddenApps && (!kids || pkg in settings.kidsAllowedApps) }
    }
    val appName: (String) -> String = remember(appsByPackage, settings.appCustom) {
        { pkg -> appsByPackage[pkg]?.displayName(settings.custom(pkg)) ?: pkg.substringAfterLast('.') }
    }
    val now = System.currentTimeMillis()
    val note = settings.homeNote?.takeIf { it.isActive(now) }
    val media = nowPlaying?.takeIf { layout.capsule.nowPlaying && allowedContent(it.packageName) }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // La rangée Sources n'est composée qu'au premier passage de la LazyColumn : quelques essais suffisent.
        repeat(5) {
            delay(60)
            if (runCatching { firstFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    fun actions(container: HomeContainer) = TileActions(
        onApp = vm::launchApp,
        onAppLong = { app -> vm.openAppMenu(app, container) },
        onFolder = { vm.openFolder(it.id) },
        onFolderLong = { if (!kids) vm.navigate(Screen.EditHome) },
    )

    Box(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.HOME),
    ) {
        val album by vm.albumImages.collectAsState()
        val backdrop = remember(settings.wallpaper, settings.album, album) { vm.backdropSource(settings, album) }
        WallpaperBackdrop(backdrop, settings.dimPercent, settings.blur, settings.art.takeIf { it.onWallpaper })

        Column(
            Modifier
                .fillMaxSize()
                .offset { shift }
                .padding(horizontal = 32.dp, vertical = 22.dp),
        ) {
            val zen = layout.scenario == HomeScenario.ZEN
            TopBar(vm, settings, if (zen) "" else clock.time, if (layout.capsule.date && !zen) clock.date else null, weather, network, inputs)
            Spacer(Modifier.height(12.dp))
            if (media != null || note != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    media?.let {
                        MiniPlayer(
                            media = it,
                            appName = appName(it.packageName),
                            onToggle = vm::mediaToggle,
                            onPrevious = vm::mediaPrevious,
                            onNext = vm::mediaNext,
                            onOpen = vm::mediaOpen,
                        )
                    }
                    note?.let { NoteCard(it, now, onClear = vm::clearHomeNote) }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (zen) {
                ZenClock(clock.time, clock.date, weather, Modifier.weight(1f))
            } else LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(rows, key = { it.id }) { row ->
                    when (row.kind) {
                        RowKind.SOURCES -> SourcesRow(
                            row = row,
                            inputs = visibleInputs,
                            assignments = settings.assignments,
                            lockedInputs = settings.lockedInputs,
                            showAdd = !kids,
                            firstFocus = firstFocus,
                            onInput = vm::switchTo,
                            onInputLong = { vm.navigate(Screen.Assign(it.inputId)) },
                            onAdd = { vm.navigate(Screen.Assign(null)) },
                        )
                        RowKind.APPS -> AppsRow(
                            row = row,
                            entries = resolve(row.items),
                            customOf = settings::custom,
                            lockedApps = settings.lockedApps,
                            showBanners = settings.appBanners,
                            actions = actions(HomeContainer.Row(row.id)),
                        )
                        RowKind.CONTINUE -> ContentRow(
                            title = rowTitle(row),
                            chip = null,
                            cards = content.watchNext.filter { allowedContent(it.packageName) },
                            appName = appName,
                            onOpen = vm::openContent,
                            empty = {
                                when {
                                    !content.loaded -> Unit
                                    !content.access -> ContentPermissionCard(onResult = vm::onTvListingsPermission)
                                    else -> EmptyRowText(stringResource(R.string.content_continue_empty))
                                }
                            },
                        )
                        RowKind.CHANNEL -> {
                            val channel = content.channel(row.channel)
                            if (channel != null && allowedContent(channel.packageName)) {
                                ContentRow(
                                    title = row.title.ifBlank { stringResource(R.string.content_channel_title, appName(channel.packageName), channel.name) },
                                    chip = null,
                                    cards = channel.cards,
                                    appName = appName,
                                    onOpen = vm::openContent,
                                )
                            }
                        }
                        RowKind.WIDGETS -> {
                            val last = appsByPackage[settings.lastApp]
                            WidgetsRow(
                                row = row,
                                data = WidgetData(
                                    clock = clock,
                                    weather = weather,
                                    lastApp = last,
                                    lastAppName = last?.displayName(settings.custom(last.packageName)).orEmpty(),
                                    stats = vm::systemStats,
                                    widgets = widgets,
                                    settings = settings.widgets,
                                    network = network,
                                    ip = localIp,
                                    internet = internet,
                                    note = note,
                                    houseFavorites = house.favorites(settings.house.favorites),
                                    houseConfigured = settings.house.homeAssistant.configured,
                                    timer = settings.kidsTimer,
                                ),
                                showAdd = !kids,
                                onLastApp = vm::launchApp,
                                onEdit = { vm.navigate(Screen.EditHome) },
                                onOpen = vm::openWidget,
                                onNote = { vm.navigate(Screen.Phone) },
                            )
                        }
                    }
                }
            }
        }

        Dock(
            config = layout.dock,
            entries = resolve(layout.dock.items),
            customOf = settings::custom,
            lockedApps = settings.lockedApps,
            showBanners = settings.appBanners,
            resting = resting,
            showEditButtons = !kids,
            actions = actions(HomeContainer.Dock),
            onAllApps = { vm.navigate(Screen.AllApps) },
            onAdd = { vm.openPicker(AppPickerTarget.Container(HomeContainer.Dock)) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset { shift }
                .padding(bottom = 16.dp),
        )

        IdleOverlay(visible = idle)
        // Horloge au repos : grande heure sur l'accueil atténué (protection OLED).
        if (idle && settings.screensaver.idleClock) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset { shift }
                    .testTag(TestTags.IDLE_CLOCK),
            ) { ZenClock(clock.time, clock.date, weather) }
        }
    }
}

@Composable
private fun TopBar(
    vm: MainViewModel,
    settings: AppSettings,
    time: String,
    date: String?,
    weather: Weather?,
    network: NetworkKind,
    inputs: List<HdmiInput>,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(time, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = (-1).sp)
            if (date != null) {
                Spacer(Modifier.width(12.dp))
                Text(date, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LumenColors.Light, modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        StatusCapsule(settings, weather, network, inputs)
        Spacer(Modifier.width(10.dp))
        RoundIconButton(
            onClick = { vm.navigate(Screen.Search) },
            contentDescription = stringResource(R.string.search_title),
            modifier = Modifier.testTag(TestTags.OPEN_SEARCH),
        ) {
            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title), tint = Color.White, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(8.dp))
        if (!settings.kidsMode) {
            RoundIconButton(
                onClick = { vm.navigate(Screen.Phone) },
                contentDescription = stringResource(R.string.phone_title),
                modifier = Modifier.testTag(TestTags.OPEN_PHONE),
            ) {
                Icon(Icons.Filled.Phone, contentDescription = stringResource(R.string.phone_title), tint = Color.White, modifier = Modifier.size(13.dp))
            }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(
                onClick = { vm.navigate(Screen.EditHome) },
                contentDescription = stringResource(R.string.action_edit_home),
                modifier = Modifier.testTag(TestTags.OPEN_EDIT_HOME),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit_home), tint = Color.White, modifier = Modifier.size(13.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        RoundIconButton(onClick = { vm.navigate(Screen.Decoration) }, contentDescription = stringResource(R.string.decoration)) {
            Icon(Icons.Filled.Star, contentDescription = stringResource(R.string.decoration), tint = Color.White, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(8.dp))
        RoundIconButton(
            onClick = { vm.navigate(Screen.Settings) },
            contentDescription = stringResource(R.string.quick_settings),
            modifier = Modifier.testTag(TestTags.OPEN_SETTINGS),
        ) {
            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.quick_settings), tint = Color.White, modifier = Modifier.size(13.dp))
        }
    }
}

/** Capsule d'état : dernière entrée ouverte, météo, réseau, mode enfants. */
@Composable
private fun StatusCapsule(settings: AppSettings, weather: Weather?, network: NetworkKind, inputs: List<HdmiInput>) {
    val capsule = settings.homeLayout.capsule
    val parts = buildList {
        if (capsule.input) {
            inputs.firstOrNull { it.inputId == settings.lastInput }?.let { input ->
                val name = settings.assignments[input.inputId]?.displayName(LocalContext.current.resources) ?: input.cecDeviceName ?: input.portLabel
                add(CapsulePart(stringResource(R.string.capsule_input, input.portLabel, name), dot = input.state))
            }
        }
        if (capsule.weather && weather != null) {
            add(CapsulePart(stringResource(R.string.capsule_weather, weather.temperatureC, weather.place)))
        }
        if (capsule.network) {
            val label = when (network) {
                NetworkKind.WIFI -> R.string.network_wifi
                NetworkKind.ETHERNET -> R.string.network_ethernet
                NetworkKind.OTHER -> R.string.network_other
                NetworkKind.NONE -> R.string.network_none
            }
            add(CapsulePart(stringResource(label)))
        }
        if (settings.kidsMode) add(CapsulePart(stringResource(R.string.status_kids_mode)))
    }
    if (parts.isEmpty()) return
    val description = stringResource(R.string.capsule_label) + " : " + parts.joinToString(", ") { it.text }
    Row(
        Modifier
            .semantics { contentDescription = description }
            .background(LumenColors.surface(0.72f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(Color.White.copy(alpha = 0.2f)),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                part.dot?.let { state ->
                    val color = when (state) {
                        InputState.ON -> LumenColors.On
                        InputState.STANDBY -> LumenColors.Standby
                        InputState.DISCONNECTED -> LumenColors.Off
                    }
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(color, CircleShape),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(part.text, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White)
            }
        }
    }
}

private data class CapsulePart(val text: String, val dot: InputState? = null)

/** Scénario Zen : grande horloge centrée, date et météo ; les rangées restent dans la mise en page, masquées. */
@Composable
private fun ZenClock(time: String, date: String, weather: Weather?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .testTag(TestTags.ZEN_CLOCK)
            .padding(bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(time, fontSize = 72.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = (-2).sp)
        val line = listOfNotNull(date, weather?.let { stringResource(R.string.capsule_weather, it.temperatureC, it.place) }).joinToString(" · ")
        Text(line, fontSize = 14.sp, color = LumenColors.Light)
    }
}
