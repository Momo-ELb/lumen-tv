package be.lumen.tv.ui.remap

import be.lumen.tv.R
import android.content.res.Resources
import androidx.compose.ui.res.stringResource
import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.TvApp
import be.lumen.tv.remap.KeyNames
import be.lumen.tv.remap.KeyRemapBridge
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.theme.LumenColors
import kotlinx.coroutines.delay

/** Une case de la grille d'actions (textes déjà traduits). */
private data class ActionChoice(
    val action: KeyAction?,
    val title: String,
    val subtitle: String? = null,
    val color: Color? = null,
    val isAppPicker: Boolean = false,
)

/** Remappeur : touches interceptées par le service d'accessibilité et leur action courte / longue. */
@Composable
fun RemapScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val apps by vm.apps.collectAsState()
    val learning by vm.learning.collectAsState()
    val serviceOn by vm.remapServiceEnabled.collectAsState()
    val selectedId by vm.remapSelected.collectAsState()
    val context = LocalContext.current

    var editLong by remember { mutableStateOf(false) }
    var pickingApp by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshRemapStatus() }
    BackHandler(enabled = pickingApp) { pickingApp = false }

    val mappings = settings.keyMappings
    val selected = mappings.firstOrNull { it.id == selectedId } ?: mappings.firstOrNull()
    val hasHome = mappings.any { it.keyCode == KeyEvent.KEYCODE_HOME }

    Box(Modifier.fillMaxSize().background(Color.Black).testTag(TestTags.REMAP)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 24.dp),
        ) {
            ScreenHeader(
                title = stringResource(R.string.settings_remap),
                subtitle = stringResource(R.string.remap_subtitle),
                onBack = onBack,
                trailing = { PillButton(text = stringResource(R.string.remap_add), primary = true, onClick = { vm.startLearning() }) },
            )

            Spacer(Modifier.height(12.dp))

            if (serviceOn) {
                ToggleRow(
                    title = stringResource(R.string.remap_active),
                    subtitle = stringResource(R.string.remap_active_desc),
                    checked = settings.remapEnabled,
                    onToggle = { vm.setRemapEnabled(it) },
                )
            } else {
                ServiceOffCard(onOpen = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                })
            }

            Spacer(Modifier.height(14.dp))

            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                // ---- Gauche : touches remappées ----
                Column(
                    Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionLabel(stringResource(R.string.remap_list))
                    if (!hasHome) HomePresetCard(onApply = { vm.applyHomePreset() })
                    mappings.forEach { m ->
                        MappingRow(
                            mapping = m,
                            summary = summary(context.resources, m, inputs, settings.assignments),
                            selected = m.id == selected?.id,
                            onClick = { vm.selectMapping(m.id) },
                        )
                    }
                    if (mappings.isEmpty()) {
                        Text(
                            stringResource(R.string.remap_empty),
                            fontSize = 9.sp,
                            color = LumenColors.Muted,
                        )
                    }
                }

                // ---- Droite : action de la touche choisie ----
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (selected == null) {
                        Text(stringResource(R.string.remap_pick_key), fontSize = 11.sp, color = LumenColors.Muted)
                    } else {
                        ActionEditor(
                            mapping = selected,
                            editLong = editLong,
                            onEditLong = { editLong = it },
                            inputs = inputs,
                            assignments = settings.assignments,
                            onSet = { action ->
                                vm.upsertMapping(
                                    if (editLong) selected.copy(long = action)
                                    else selected.copy(short = action ?: KeyAction.Default),
                                )
                            },
                            onPickApp = { pickingApp = true },
                            onDelete = { vm.deleteMapping(selected.id) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HintBar(
                stringResource(R.string.hint_key_ok) to stringResource(R.string.common_choose),
                stringResource(R.string.hint_back) to stringResource(R.string.common_close),
                trailing = stringResource(R.string.remap_hint_long),
            )
        }

        if (pickingApp && selected != null) {
            AppPicker(
                apps = apps,
                onPick = { app ->
                    val action = KeyAction.OpenApp(app.packageName, app.label)
                    vm.upsertMapping(if (editLong) selected.copy(long = action) else selected.copy(short = action))
                    pickingApp = false
                },
            )
        }

        learning?.let { LearningOverlay(message = it.message) }
    }
}

// ---------------------------------------------------------------------------------------------
// Colonne gauche
// ---------------------------------------------------------------------------------------------

@Composable
private fun ServiceOffCard(onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(LumenColors.Standby, CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.remap_service_off), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                stringResource(R.string.remap_service_off_desc, KeyRemapBridge.ADB_ENABLE),
                fontSize = 8.sp,
                color = LumenColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        PillButton(text = stringResource(R.string.remap_open_accessibility), primary = true, onClick = onOpen)
    }
}

@Composable
private fun HomePresetCard(onApply: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.remap_home_preset), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(
            stringResource(R.string.remap_home_preset_desc),
            fontSize = 9.sp,
            color = LumenColors.Muted,
        )
        PillButton(text = stringResource(R.string.common_apply), primary = true, onClick = onApply)
    }
}

@Composable
private fun MappingRow(mapping: KeyMapping, summary: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(9.dp),
        container = if (selected) LumenColors.CardAlt else Color(0xFF0F0F12),
        focusedContainer = LumenColors.CardAlt,
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .border(1.dp, if (selected) Color.White else LumenColors.CardAlt, RoundedCornerShape(9.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(KeyNames.label(LocalContext.current.resources, mapping.keyCode, mapping.scanCode), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                Text(summary, fontSize = 9.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!mapping.isActive) {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.remap_inactive), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Muted)
            }
        }
    }
}

private fun describe(res: Resources, action: KeyAction, inputs: List<HdmiInput>, assignments: Map<String, InputAssignment>): String =
    when (action) {
        is KeyAction.Hdmi -> {
            val input = inputs.firstOrNull { it.portNumber == action.port }
            val initials = input?.let { assignments[it.inputId]?.type?.initials }
            if (initials != null) "HDMI ${action.port} · $initials" else action.label(res)
        }
        else -> action.label(res)
    }

private fun summary(res: Resources, m: KeyMapping, inputs: List<HdmiInput>, assignments: Map<String, InputAssignment>): String {
    val short = res.getString(R.string.remap_summary_short, describe(res, m.short, inputs, assignments))
    val long = m.long?.let { res.getString(R.string.remap_summary_long, describe(res, it, inputs, assignments)) } ?: ""
    return short + long
}

// ---------------------------------------------------------------------------------------------
// Colonne droite : éditeur d'action
// ---------------------------------------------------------------------------------------------

@Composable
private fun ColumnScope.ActionEditor(
    mapping: KeyMapping,
    editLong: Boolean,
    onEditLong: (Boolean) -> Unit,
    inputs: List<HdmiInput>,
    assignments: Map<String, InputAssignment>,
    onSet: (KeyAction?) -> Unit,
    onPickApp: () -> Unit,
    onDelete: () -> Unit,
) {
    val res = LocalContext.current.resources
    val label = KeyNames.label(res, mapping.keyCode, mapping.scanCode)
    val current: KeyAction? = if (editLong) mapping.long else mapping.short
    val currentApp = current as? KeyAction.OpenApp

    val choices = buildList {
        add(
            if (editLong) ActionChoice(null, res.getString(R.string.remap_no_action))
            else ActionChoice(KeyAction.Default, KeyAction.Default.label(res)),
        )
        add(ActionChoice(KeyAction.LumenHome, KeyAction.LumenHome.label(res)))
        add(ActionChoice(KeyAction.QuickSettings, KeyAction.QuickSettings.label(res)))
        add(ActionChoice(KeyAction.Decoration, KeyAction.Decoration.label(res)))
        add(ActionChoice(KeyAction.AllApps, KeyAction.AllApps.label(res)))
        add(ActionChoice(KeyAction.Search, KeyAction.Search.label(res)))
        inputs.forEach { input ->
            val assignment = assignments[input.inputId]
            add(
                ActionChoice(
                    action = KeyAction.Hdmi(input.portNumber),
                    title = input.portLabel,
                    subtitle = assignment?.type?.initials ?: input.cecDeviceName,
                    color = assignment?.type?.color,
                ),
            )
        }
        add(ActionChoice(KeyAction.NextInput, res.getString(R.string.remap_next_input), res.getString(R.string.remap_next_input_desc)))
        add(ActionChoice(KeyAction.Mute, res.getString(R.string.remap_mute)))
        add(ActionChoice(KeyAction.AndroidSettings, KeyAction.AndroidSettings.label(res)))
        add(
            ActionChoice(
                action = currentApp,
                title = currentApp?.label(res) ?: res.getString(R.string.remap_open_app),
                subtitle = if (currentApp != null) res.getString(R.string.remap_change_app) else null,
                isAppPicker = true,
            ),
        )
        if (mapping.keyCode != KeyEvent.KEYCODE_HOME) {
            add(ActionChoice(KeyAction.Block, KeyAction.Block.label(res), res.getString(R.string.remap_block_desc)))
        }
    }

    SectionLabel(stringResource(R.string.remap_action_for, label))
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(text = stringResource(R.string.remap_short_press), selected = !editLong, onClick = { onEditLong(false) })
        PillButton(text = stringResource(R.string.remap_long_press), selected = editLong, onClick = { onEditLong(true) })
    }
    Spacer(Modifier.height(12.dp))

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
    ) {
        items(choices) { choice ->
            val isSelected = if (choice.isAppPicker) current is KeyAction.OpenApp else choice.action == current
            ActionChip(
                choice = choice,
                selected = isSelected,
                onClick = { if (choice.isAppPicker) onPickApp() else onSet(choice.action) },
            )
        }
    }

    if (mapping.long != null && mapping.short == KeyAction.Default && !KeyNames.canReproduceDefault(mapping.keyCode)) {
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.remap_long_warning),
            fontSize = 9.sp,
            color = LumenColors.Standby,
        )
    }

    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PillButton(text = stringResource(R.string.remap_delete), onClick = onDelete)
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.remap_delete_desc),
            fontSize = 9.sp,
            color = LumenColors.Muted,
        )
    }
}

@Composable
private fun ActionChip(choice: ActionChoice, selected: Boolean, onClick: () -> Unit) {
    val color = choice.color
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(8.dp),
        container = color ?: LumenColors.Card,
        focusedContainer = color ?: LumenColors.CardAlt,
        glowColor = color,
        scale = 1.04f,
        borderInset = 2.dp,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp)) else Modifier),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 22.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(choice.title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (choice.subtitle != null) {
                    Text(
                        choice.subtitle,
                        fontSize = 8.sp,
                        color = if (color != null) Color.White.copy(alpha = 0.85f) else LumenColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(13.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.common_selected), tint = color ?: Color.Black, modifier = Modifier.size(9.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Fenêtres superposées
// ---------------------------------------------------------------------------------------------

/** Choix de l'app à ouvrir. Retour ferme la fenêtre (BackHandler de l'écran). */
@Composable
private fun AppPicker(apps: List<TvApp>, onPick: (TvApp) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isNotEmpty()) {
            delay(50)
            runCatching { first.requestFocus() }
        }
    }
    OverlayScrim(Modifier.testTag(TestTags.APP_SEARCH)) {
        Column(
            Modifier
                .width(760.dp)
                .height(440.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.remap_which_app), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.remap_back_to_cancel), fontSize = 9.sp, color = LumenColors.Muted)
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppTile(
                            app = app,
                            custom = AppCustom(),
                            showBanner = true,
                            locked = false,
                            onClick = { onPick(app) },
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            width = 128.dp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            app.label,
                            fontSize = 9.sp,
                            color = LumenColors.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/** Pendant l'apprentissage, le service capture la prochaine touche : rien n'est focusable ici. */
@Composable
private fun LearningOverlay(message: String?) {
    OverlayScrim(Modifier.testTag(TestTags.LEARNING)) {
        Column(
            Modifier
                .width(340.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(14.dp).background(Color.White, CircleShape))
            }
            Text(stringResource(R.string.remap_press_key), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            Text(
                message ?: stringResource(R.string.remap_press_key_desc),
                fontSize = 9.sp,
                color = if (message != null) LumenColors.Standby else LumenColors.Muted,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.remap_press_key_note),
                fontSize = 8.sp,
                color = LumenColors.Muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
