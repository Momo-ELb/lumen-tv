@file:OptIn(ExperimentalLayoutApi::class)

package be.lumen.tv.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.DockSize
import be.lumen.tv.model.DockSurface
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.RowArrangement
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.ContentState
import be.lumen.tv.model.UiScale
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.home.rowTitle
import be.lumen.tv.ui.theme.LumenColors

private const val DOCK_KEY = "dock"
private const val CHANNELS_KEY = "add_channel"

private val ArrangementLabels = mapOf(
    RowArrangement.LINE to R.string.arrangement_line,
    RowArrangement.GRID to R.string.arrangement_grid,
    RowArrangement.SPOTLIGHT to R.string.arrangement_spotlight,
    RowArrangement.FEATURED to R.string.arrangement_featured,
)

private val WidgetLabels = mapOf(
    WidgetKind.CLOCK to R.string.widget_clock,
    WidgetKind.WEATHER to R.string.widget_weather,
    WidgetKind.SYSTEM to R.string.widget_system,
    WidgetKind.LAST_APP to R.string.widget_last_app,
    WidgetKind.CITIES to R.string.widget_cities,
    WidgetKind.AGENDA to R.string.widget_agenda,
    WidgetKind.NEWS to R.string.widget_news,
    WidgetKind.MARKETS to R.string.widget_markets,
    WidgetKind.NETWORK to R.string.widget_network,
    WidgetKind.NOTE to R.string.widget_note,
    WidgetKind.WIFI_QR to R.string.widget_wifi,
    WidgetKind.HOUSE to R.string.widget_house,
    WidgetKind.TIMER to R.string.widget_timer,
)

/** « Modifier l'accueil » : rangées (ordre, disposition, apps, widgets), Dock, taille du contenu, capsule. */
@Composable
fun EditHomeScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val content by vm.content.collectAsState()
    val apps by vm.apps.collectAsState()
    val layout = settings.homeLayout
    val appName: (String) -> String = { pkg -> apps.firstOrNull { it.packageName == pkg }?.label ?: pkg.substringAfterLast('.') }
    var selected by rememberSaveable { mutableStateOf(layout.rows.firstOrNull()?.id ?: DOCK_KEY) }
    var moving by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.EDIT_HOME)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.edit_title),
            subtitle = if (moving != null) stringResource(R.string.edit_moving) else stringResource(R.string.edit_subtitle),
            onBack = onBack,
        )
        Spacer(Modifier.height(16.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            // ---- Colonne gauche : rangées et Dock ----
            Column(Modifier.width(430.dp).fillMaxHeight()) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(layout.rows, key = { it.id }) { row ->
                        RowCard(
                            title = editRowTitle(row, content, appName),
                            description = rowDescription(row, inputs.size),
                            chip = if (row.kind == RowKind.APPS) stringResource(ArrangementLabels.getValue(row.arrangement)) else null,
                            selected = selected == row.id,
                            moving = moving == row.id,
                            onClick = { if (moving == row.id) moving = null else selected = row.id },
                            onLongClick = { selected = row.id; moving = row.id },
                            onMove = { delta -> vm.moveRow(row.id, delta) },
                            onStopMoving = { moving = null },
                            modifier = if (row == layout.rows.first()) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                    item(key = DOCK_KEY) {
                        RowCard(
                            title = stringResource(R.string.dock),
                            description = stringResource(R.string.edit_dock_desc) + " · " +
                                pluralStringResource(R.plurals.items_count, layout.dock.items.size, layout.dock.items.size),
                            chip = null,
                            selected = selected == DOCK_KEY,
                            moving = false,
                            onClick = { selected = DOCK_KEY },
                            onLongClick = { selected = DOCK_KEY },
                            onMove = {},
                            onStopMoving = {},
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(stringResource(R.string.edit_new_apps_row), onClick = { selected = vm.createAppsRow() }, primary = true)
                    PillButton(stringResource(R.string.edit_new_widgets_row), onClick = { selected = vm.createWidgetsRow() })
                    if (!layout.hasContinueRow) {
                        PillButton(stringResource(R.string.edit_new_continue_row), onClick = { vm.addContinueRow() })
                    }
                    PillButton(stringResource(R.string.edit_new_channel_row), onClick = { selected = CHANNELS_KEY }, selected = selected == CHANNELS_KEY)
                }
            }

            // ---- Colonne droite : réglages de l'élément choisi, puis de tout l'accueil ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                val row = layout.row(selected)
                when {
                    selected == DOCK_KEY -> DockPanel(layout, vm)
                    selected == CHANNELS_KEY -> ChannelPickerPanel(layout, content, appName, vm, onAdded = { selected = it })
                    row != null && (row.kind == RowKind.CONTINUE || row.kind == RowKind.CHANNEL) -> ContentRowPanel(row, content, vm)
                    row?.kind == RowKind.APPS -> AppsRowPanel(row, vm)
                    row?.kind == RowKind.WIDGETS -> WidgetsRowPanel(row, vm)
                    row?.kind == RowKind.SOURCES -> SourcesPanel(vm)
                }
                GlobalPanel(layout, vm)
            }
        }
    }
}

@Composable
private fun rowDescription(row: HomeRow, inputCount: Int): String {
    val base = when (row.kind) {
        RowKind.SOURCES -> stringResource(R.string.edit_row_sources_desc) + " · " + pluralStringResource(R.plurals.items_count, inputCount, inputCount)
        RowKind.APPS -> pluralStringResource(R.plurals.items_count, row.items.size, row.items.size)
        RowKind.WIDGETS -> row.items.mapNotNull { (it as? HomeItem.Widget)?.kind }
            .map { stringResource(WidgetLabels.getValue(it)) }
            .joinToString(", ")
        RowKind.CONTINUE -> stringResource(R.string.edit_row_continue_desc)
        RowKind.CHANNEL -> stringResource(R.string.edit_row_channel_desc)
    }
    return if (row.hideInKids) base + " · " + stringResource(R.string.edit_row_hidden_kids) else base
}

@Composable
private fun RowCard(
    title: String,
    description: String,
    chip: String?,
    selected: Boolean,
    moving: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMove: (Int) -> Unit,
    onStopMoving: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Le relâchement d'OK qui suit l'appui long ne doit pas arrêter le déplacement : on attend un nouvel appui.
    var armed by remember(moving) { mutableStateOf(false) }
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onPreviewKeyEvent { event ->
                if (!moving) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        if (event.type == KeyEventType.KeyDown) onMove(-1)
                        true
                    }
                    Key.DirectionDown -> {
                        if (event.type == KeyEventType.KeyDown) onMove(+1)
                        true
                    }
                    Key.Back, Key.DirectionCenter, Key.Enter -> {
                        if (event.type == KeyEventType.KeyDown) {
                            armed = true
                        } else if (event.type == KeyEventType.KeyUp && armed) {
                            armed = false
                            onStopMoving()
                        }
                        true
                    }
                    else -> false
                }
            },
        shape = RoundedCornerShape(10.dp),
        container = when {
            moving -> Color(0xFF3F3F46)
            selected -> LumenColors.CardAlt
            else -> LumenColors.Card
        },
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (moving) "↕" else "⋮⋮", fontSize = 11.sp, color = LumenColors.Muted)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(description, fontSize = 9.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (chip != null) {
                Text(
                    chip,
                    fontSize = 9.sp,
                    color = LumenColors.Light,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AppsRowPanel(row: HomeRow, vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.edit_arrangement, rowTitle(row)))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RowArrangement.entries.forEach { arrangement ->
                ArrangementTile(
                    arrangement = arrangement,
                    label = stringResource(ArrangementLabels.getValue(arrangement)),
                    selected = row.arrangement == arrangement,
                    onClick = { vm.setArrangement(row.id, arrangement) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.edit_choose_apps), onClick = { vm.openPicker(AppPickerTarget.Container(HomeContainer.Row(row.id))) }, primary = true)
            PillButton(stringResource(R.string.menu_rename), onClick = { vm.renameRow(row.id) })
            PillButton(stringResource(R.string.edit_delete_row), onClick = { vm.deleteRow(row.id) })
        }
        ToggleRow(stringResource(R.string.edit_hide_in_kids), null, row.hideInKids, onToggle = { vm.setRowHiddenInKids(row.id, it) })
    }
}

@Composable
private fun WidgetsRowPanel(row: HomeRow, vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.edit_row_widgets))
        WidgetKind.entries.forEach { kind ->
            ToggleRow(
                stringResource(WidgetLabels.getValue(kind)),
                null,
                checked = row.items.contains(HomeItem.Widget(kind)),
                onToggle = { vm.toggleWidget(row.id, kind) },
            )
        }
        ToggleRow(stringResource(R.string.edit_hide_in_kids), null, row.hideInKids, onToggle = { vm.setRowHiddenInKids(row.id, it) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.widgets_open), onClick = { vm.navigate(Screen.Widgets) }, primary = true)
            PillButton(stringResource(R.string.menu_rename), onClick = { vm.renameRow(row.id) })
            PillButton(stringResource(R.string.edit_delete_row), onClick = { vm.deleteRow(row.id) })
        }
    }
}

/** Titre d'une rangée dans la liste : pour une rangée de contenu, « App · Chaîne ». */
@Composable
private fun editRowTitle(row: HomeRow, content: ContentState, appName: (String) -> String): String {
    if (row.kind != RowKind.CHANNEL || row.title.isNotBlank()) return rowTitle(row)
    val channel = content.channel(row.channel) ?: return appName(row.channelPackage)
    return stringResource(R.string.content_channel_title, appName(channel.packageName), channel.name)
}

/** Rangée « Reprendre » ou rangée de contenu : renommer, supprimer, masquer en mode enfants. */
@Composable
private fun ContentRowPanel(row: HomeRow, content: ContentState, vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(rowTitle(row))
        Text(
            stringResource(if (row.kind == RowKind.CONTINUE) R.string.edit_continue_info else R.string.edit_channel_info),
            fontSize = 11.sp,
            color = LumenColors.Light,
        )
        if (!content.access) {
            Text(stringResource(R.string.edit_content_no_access), fontSize = 10.sp, color = LumenColors.Standby)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.menu_rename), onClick = { vm.renameRow(row.id) })
            PillButton(stringResource(R.string.edit_delete_row), onClick = { vm.deleteRow(row.id) })
        }
        ToggleRow(stringResource(R.string.edit_hide_in_kids), null, row.hideInKids, onToggle = { vm.setRowHiddenInKids(row.id, it) })
    }
}

/** Choix d'une chaîne publiée par une app, pour en faire une rangée de l'accueil. */
@Composable
private fun ChannelPickerPanel(
    layout: HomeLayout,
    content: ContentState,
    appName: (String) -> String,
    vm: MainViewModel,
    onAdded: (String) -> Unit,
) {
    val used = layout.rows.filter { it.kind == RowKind.CHANNEL }.map { it.channel }.toSet()
    val available = content.channels.filter { it.key !in used && it.cards.isNotEmpty() }
    Column(Modifier.testTag(TestTags.CHANNEL_PICKER), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.edit_new_channel_row))
        when {
            !content.access -> Text(stringResource(R.string.edit_content_no_access), fontSize = 11.sp, color = LumenColors.Light)
            available.isEmpty() -> Text(stringResource(R.string.edit_channels_empty), fontSize = 11.sp, color = LumenColors.Light)
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { channel ->
                    PillButton(
                        stringResource(R.string.content_channel_title, appName(channel.packageName), channel.name),
                        onClick = { onAdded(vm.addChannelRow(channel.key)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourcesPanel(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.sources))
        Text(stringResource(R.string.edit_sources_info), fontSize = 11.sp, color = LumenColors.Light)
        PillButton(stringResource(R.string.assign_input), onClick = { vm.navigate(Screen.Assign(null)) })
    }
}

@Composable
private fun DockPanel(layout: HomeLayout, vm: MainViewModel) {
    val dock = layout.dock
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.dock))
        PillButton(stringResource(R.string.edit_choose_apps), onClick = { vm.openPicker(AppPickerTarget.Container(HomeContainer.Dock)) }, primary = true)
        ChoiceRow(
            label = stringResource(R.string.edit_dock_surface),
            options = listOf(
                DockSurface.DARK to stringResource(R.string.surface_dark),
                DockSurface.TRANSLUCENT to stringResource(R.string.surface_translucent),
                DockSurface.NONE to stringResource(R.string.surface_none),
            ),
            selected = dock.surface,
            onSelect = { s -> vm.setDock { it.copy(surface = s) } },
        )
        ChoiceRow(
            label = stringResource(R.string.edit_dock_size),
            options = listOf(
                DockSize.SMALL to stringResource(R.string.dock_size_small),
                DockSize.NORMAL to stringResource(R.string.dock_size_normal),
                DockSize.LARGE to stringResource(R.string.dock_size_large),
            ),
            selected = dock.size,
            onSelect = { s -> vm.setDock { it.copy(size = s) } },
        )
        ChoiceRow(
            label = stringResource(R.string.edit_dock_rest),
            options = listOf(false to stringResource(R.string.dock_rest_keep), true to stringResource(R.string.dock_rest_fade)),
            selected = dock.fadeAtRest,
            onSelect = { fade -> vm.setDock { it.copy(fadeAtRest = fade) } },
        )
    }
}

@Composable
private fun GlobalPanel(layout: HomeLayout, vm: MainViewModel) {
    val capsule = layout.capsule
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.edit_global))
        PillButton(stringResource(R.string.edit_open_appearance), onClick = { vm.navigate(Screen.Appearance) })
        ChoiceRow(
            label = stringResource(R.string.edit_ui_scale),
            options = listOf(
                UiScale.SMALL to stringResource(R.string.scale_small),
                UiScale.NORMAL to stringResource(R.string.scale_normal),
                UiScale.LARGE to stringResource(R.string.scale_large),
                UiScale.XLARGE to stringResource(R.string.scale_xlarge),
            ),
            selected = layout.uiScale,
            onSelect = vm::setUiScale,
        )
        Text(stringResource(R.string.edit_capsule), fontSize = 11.sp, color = LumenColors.Light)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.capsule_opt_input), onClick = { vm.setCapsule { it.copy(input = !it.input) } }, selected = capsule.input)
            PillButton(stringResource(R.string.capsule_opt_weather), onClick = { vm.setCapsule { it.copy(weather = !it.weather) } }, selected = capsule.weather)
            PillButton(stringResource(R.string.capsule_opt_network), onClick = { vm.setCapsule { it.copy(network = !it.network) } }, selected = capsule.network)
            PillButton(stringResource(R.string.capsule_opt_date), onClick = { vm.setCapsule { it.copy(date = !it.date) } }, selected = capsule.date)
            PillButton(stringResource(R.string.capsule_opt_now_playing), onClick = { vm.setCapsule { it.copy(nowPlaying = !it.nowPlaying) } }, selected = capsule.nowPlaying)
        }
    }
}

@Composable
private fun <T> ChoiceRow(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = LumenColors.Light, modifier = Modifier.width(110.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                PillButton(text, onClick = { onSelect(value) }, selected = value == selected)
            }
        }
    }
}

/** Vignette de disposition : un petit schéma de la rangée, dessiné avec des rectangles. */
@Composable
private fun ArrangementTile(arrangement: RowArrangement, label: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.size(width = 90.dp, height = 72.dp),
        shape = RoundedCornerShape(10.dp),
        container = if (selected) LumenColors.CardAlt else LumenColors.Card,
        borderInset = 2.dp,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            val color = if (selected) Color.White else LumenColors.BorderLight
            val block: @Composable (Float, Float) -> Unit = { w, h ->
                Box(
                    Modifier
                        .size(width = w.dp, height = h.dp)
                        .background(color, RoundedCornerShape(2.dp)),
                )
            }
            when (arrangement) {
                RowArrangement.LINE -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(4) { block(10f, 10f) } }
                RowArrangement.GRID -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(4) { block(10f, 8f) } } }
                }
                RowArrangement.SPOTLIGHT -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    block(20f, 19f); block(10f, 10f); block(10f, 10f)
                }
                RowArrangement.FEATURED -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    block(13f, 17f); block(13f, 17f); block(13f, 17f); block(7f, 10f)
                }
            }
            Text(label, fontSize = 9.sp, color = Color.White, maxLines = 1)
        }
    }
}
