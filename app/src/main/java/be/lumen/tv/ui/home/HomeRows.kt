package be.lumen.tv.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.data.NetworkKind
import be.lumen.tv.data.SystemStats
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.WidgetsState
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppFolder
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.RowArrangement
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.TvApp
import be.lumen.tv.model.Weather
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.util.ClockValue

/** Un élément affichable d'une rangée d'apps : une app (normale ou grande) ou un dossier. */
sealed class RowEntry {
    abstract val key: String

    data class App(val app: TvApp, val big: Boolean) : RowEntry() {
        override val key: String get() = "app:" + app.packageName
    }

    data class Folder(val folder: AppFolder, val apps: List<TvApp>) : RowEntry() {
        override val key: String get() = "folder:" + folder.id
    }
}

/** Actions communes aux tuiles d'apps et de dossiers d'une rangée ou du Dock. */
class TileActions(
    val onApp: (TvApp) -> Unit,
    val onAppLong: (TvApp) -> Unit,
    val onFolder: (AppFolder) -> Unit,
    val onFolderLong: (AppFolder) -> Unit,
)

/** Titre d'une rangée : celui choisi par l'utilisateur, sinon le titre par défaut traduit. */
@Composable
fun rowTitle(row: HomeRow): String = row.title.ifBlank {
    when (row.kind) {
        RowKind.SOURCES -> stringResource(R.string.sources)
        RowKind.WIDGETS -> stringResource(R.string.home_widgets)
        RowKind.APPS -> stringResource(R.string.home_apps_row)
        RowKind.CONTINUE -> stringResource(R.string.content_continue)
        RowKind.CHANNEL -> stringResource(R.string.content_channel_row)
    }
}

@Composable
fun SourcesRow(
    row: HomeRow,
    inputs: List<HdmiInput>,
    assignments: Map<String, InputAssignment>,
    lockedInputs: Set<String>,
    showAdd: Boolean,
    firstFocus: FocusRequester,
    onInput: (HdmiInput) -> Unit,
    onInputLong: (HdmiInput) -> Unit,
    onAdd: () -> Unit,
) {
    Column {
        SectionLabel(rowTitle(row), color = LumenColors.Light)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(inputs, key = { _, input -> input.inputId }) { index, input ->
                SourceTile(
                    input = input,
                    assignment = assignments[input.inputId],
                    locked = input.inputId in lockedInputs,
                    onClick = { onInput(input) },
                    onLongClick = { onInputLong(input) },
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
            if (showAdd) {
                item(key = "add") { AddTile(stringResource(R.string.assign_input), onClick = onAdd) }
            }
        }
    }
}

@Composable
fun AppsRow(
    row: HomeRow,
    entries: List<RowEntry>,
    customOf: (String) -> AppCustom,
    lockedApps: Set<String>,
    showBanners: Boolean,
    actions: TileActions,
    firstFocus: FocusRequester? = null,
) {
    if (entries.isEmpty()) return
    Column {
        SectionLabel(rowTitle(row), color = LumenColors.Light)
        Spacer(Modifier.height(6.dp))
        val tile: @Composable (Int, RowEntry, Dp) -> Unit = { index, entry, width ->
            val modifier = if (index == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier
            when (entry) {
                is RowEntry.App -> AppTile(
                    app = entry.app,
                    custom = customOf(entry.app.packageName),
                    showBanner = showBanners,
                    locked = entry.app.packageName in lockedApps,
                    onClick = { actions.onApp(entry.app) },
                    onLongClick = { actions.onAppLong(entry.app) },
                    modifier = modifier,
                    width = width,
                )
                is RowEntry.Folder -> FolderTile(
                    folder = entry.folder,
                    apps = entry.apps,
                    onClick = { actions.onFolder(entry.folder) },
                    onLongClick = { actions.onFolderLong(entry.folder) },
                    modifier = modifier,
                    width = width,
                )
            }
        }
        if (row.arrangement == RowArrangement.GRID) {
            val tileHeight = AppTileWidth * 9 / 16
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                modifier = Modifier.height(tileHeight * 2 + 10.dp + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            ) {
                itemsIndexed(entries, key = { _, e -> e.key }) { index, entry -> tile(index, entry, AppTileWidth) }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                    val big = when (row.arrangement) {
                        RowArrangement.SPOTLIGHT -> index == 0
                        RowArrangement.FEATURED -> index < 3
                        else -> false
                    } || (entry is RowEntry.App && entry.big)
                    tile(index, entry, if (big) BigAppTileWidth else AppTileWidth)
                }
            }
        }
    }
}

/** Données dont les widgets ont besoin. */
class WidgetData(
    val clock: ClockValue,
    val weather: Weather?,
    val lastApp: TvApp?,
    val lastAppName: String,
    val stats: () -> SystemStats,
    // v0.8
    val widgets: WidgetsState = WidgetsState(),
    val settings: WidgetSettings = WidgetSettings(),
    val network: NetworkKind = NetworkKind.NONE,
    val ip: String? = null,
    val internet: Boolean = false,
    val note: HomeNote? = null,
    // v0.9
    val houseFavorites: List<HaEntity> = emptyList(),
    val houseConfigured: Boolean = false,
    val timer: KidsTimer = KidsTimer(),
)

@Composable
fun WidgetsRow(
    row: HomeRow,
    data: WidgetData,
    showAdd: Boolean,
    onLastApp: (TvApp) -> Unit,
    onEdit: () -> Unit,
    onOpen: (WidgetKind) -> Unit = {},
    onNote: () -> Unit = {},
) {
    val kinds = row.items.mapNotNull { (it as? HomeItem.Widget)?.kind }
    if (kinds.isEmpty() && !showAdd) return
    Column {
        SectionLabel(rowTitle(row), color = LumenColors.Light)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        ) {
            itemsIndexed(kinds, key = { _, k -> k.name }) { _, kind ->
                when (kind) {
                    WidgetKind.CLOCK -> WidgetCard(stringResource(R.string.widget_clock), onClick = {}, onLongClick = onEdit) {
                        Text(data.clock.time, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(data.clock.date, fontSize = 9.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    WidgetKind.WEATHER -> WidgetCard(stringResource(R.string.widget_weather), onClick = {}, onLongClick = onEdit) {
                        val w = data.weather
                        if (w == null) {
                            Text(stringResource(R.string.widget_weather_none), fontSize = 9.sp, color = LumenColors.Light, maxLines = 2)
                        } else {
                            Text("${w.temperatureC} °C", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(if (w.labelRes != 0) "${stringResource(w.labelRes)} · ${w.place}" else w.place, fontSize = 9.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    WidgetKind.SYSTEM -> {
                        val context = LocalContext.current
                        val stats = remember { data.stats() }
                        WidgetCard(stringResource(R.string.widget_system), onClick = {}, onLongClick = onEdit) {
                            Text(
                                stringResource(R.string.widget_storage_free, Formatter.formatShortFileSize(context, stats.freeStorageBytes)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            UsageBar(
                                used = if (stats.totalStorageBytes > 0) 1f - stats.freeStorageBytes.toFloat() / stats.totalStorageBytes else 0f,
                            )
                            Text(
                                stringResource(R.string.widget_memory_free, Formatter.formatShortFileSize(context, stats.freeMemoryBytes)),
                                fontSize = 9.sp,
                                color = LumenColors.Light,
                            )
                        }
                    }
                    WidgetKind.LAST_APP -> {
                        val app = data.lastApp
                        WidgetCard(
                            stringResource(R.string.widget_last_app),
                            onClick = { app?.let(onLastApp) },
                            onLongClick = onEdit,
                        ) {
                            if (app == null) {
                                Text(stringResource(R.string.widget_last_app_none), fontSize = 9.sp, color = LumenColors.Light)
                            } else {
                                Text(data.lastAppName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(R.string.widget_last_app_hint), fontSize = 9.sp, color = LumenColors.Light)
                            }
                        }
                    }
                    else -> MoreWidget(kind, data, onOpen = { onOpen(kind) }, onNote = onNote, onEdit = onEdit)
                }
            }
            if (showAdd) {
                item(key = "add") { AddTile(stringResource(R.string.widget_add), onClick = onEdit, width = 90.dp, height = 65.dp) }
            }
        }
    }
}

@Composable
internal fun WidgetCard(
    title: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    width: Dp = 160.dp,
    container: Color = LumenColors.surface(0.8f),
    titleColor: Color = LumenColors.Light,
    content: @Composable () -> Unit,
) {
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .width(width)
            .height(65.dp),
        shape = RoundedCornerShape(9.dp),
        container = container,
        scale = 1.04f,
        borderInset = 2.dp,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(title, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            content()
        }
    }
}

@Composable
private fun UsageBar(used: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(LumenColors.Border, RoundedCornerShape(2.dp)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(used.coerceIn(0f, 1f))
                .height(4.dp)
                .background(Color(0xFFE4E4E7), RoundedCornerShape(2.dp)),
        )
    }
}
