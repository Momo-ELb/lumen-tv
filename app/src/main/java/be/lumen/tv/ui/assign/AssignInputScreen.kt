package be.lumen.tv.ui.assign

import androidx.compose.ui.platform.LocalContext
import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.home.SourceTile
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import java.io.File

/** Assigner un appareil (type, nom, options) à une entrée HDMI. */
@Composable
fun AssignInputScreen(vm: MainViewModel, initialInputId: String?, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()

    var selectedId by remember(initialInputId) { mutableStateOf(initialInputId ?: inputs.firstOrNull()?.inputId) }
    val selectedInput: HdmiInput? = inputs.firstOrNull { it.inputId == selectedId } ?: inputs.firstOrNull()
    val saved = selectedInput?.let { settings.assignments[it.inputId] }

    var draft by remember(selectedInput?.inputId, saved) {
        mutableStateOf(
            saved ?: InputAssignment(type = DeviceType.guessFromCec(selectedInput?.cecDeviceName) ?: DeviceType.PS5),
        )
    }
    var pickingImage by remember { mutableStateOf(false) }
    BackHandler(enabled = pickingImage) { pickingImage = false }

    Box(Modifier.fillMaxSize().testTag(TestTags.ASSIGN)) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.assign_input),
            subtitle = stringResource(R.string.assign_subtitle),
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (saved != null) {
                        PillButton(text = stringResource(R.string.assign_remove), onClick = {
                            selectedInput?.let { vm.assign(it.inputId, null) }
                            onBack()
                        })
                    }
                    PillButton(text = stringResource(R.string.action_save), primary = true, onClick = {
                        selectedInput?.let { vm.assign(it.inputId, draft) }
                        onBack()
                    })
                }
            },
        )

        Spacer(Modifier.height(18.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // ---- Colonne gauche : les ports HDMI ----
            Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.settings_hdmi_inputs))
                Spacer(Modifier.height(2.dp))
                inputs.forEach { input ->
                    InputRow(
                        input = input,
                        assignment = settings.assignments[input.inputId],
                        selected = input.inputId == selectedInput?.inputId,
                        onClick = { selectedId = input.inputId },
                    )
                }
                if (inputs.isEmpty()) {
                    Text(stringResource(R.string.assign_no_input), fontSize = 10.sp, color = LumenColors.Muted)
                }
            }

            // ---- Colonne droite : type + options ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
            ) {
                SectionLabel(
                    selectedInput?.let { stringResource(R.string.assign_type_for, it.portLabel) } ?: stringResource(R.string.assign_type),
                )
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(134.dp),
                ) {
                    items(DeviceType.values().toList(), key = { it.name }) { type ->
                        DeviceChip(
                            type = type,
                            selected = draft.type == type,
                            onClick = { draft = draft.copy(type = type) },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel(stringResource(R.string.assign_preview))
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(192.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedInput != null) {
                            SourceTile(input = selectedInput, assignment = draft, locked = false, onClick = { pickingImage = true }, onLongClick = {}, width = 192.dp)
                        }
                        SectionLabel(stringResource(R.string.tile_image))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PillButton(
                                text = stringResource(R.string.assign_initials),
                                selected = !draft.hasImage,
                                onClick = { draft = draft.copy(imagePath = "") },
                            )
                            PillButton(
                                text = stringResource(if (draft.hasImage) R.string.assign_change_image else R.string.assign_my_image),
                                selected = draft.hasImage,
                                onClick = { pickingImage = true },
                            )
                        }
                        Text(
                            stringResource(R.string.assign_image_hint),
                            fontSize = 8.sp,
                            color = LumenColors.Muted,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NameField(value = draft.customName, placeholder = stringResource(draft.type.labelRes), onValueChange = { draft = draft.copy(customName = it) })
                        ToggleRow(
                            title = stringResource(R.string.assign_cec_wake),
                            subtitle = null,
                            checked = draft.cecWake,
                            onToggle = { draft = draft.copy(cecWake = it) },
                        )
                        ToggleRow(
                            title = stringResource(R.string.assign_game_mode),
                            subtitle = stringResource(R.string.assign_game_mode_desc),
                            checked = draft.gameMode,
                            onToggle = { draft = draft.copy(gameMode = it) },
                        )
                        ToggleRow(
                            title = stringResource(R.string.assign_hide_kids),
                            subtitle = null,
                            checked = draft.hideInKids,
                            onToggle = { draft = draft.copy(hideInKids = it) },
                        )
                        if (selectedInput != null) {
                            // Le verrou s'applique tout de suite (il demande le code pour être retiré).
                            ToggleRow(
                                title = stringResource(R.string.menu_lock),
                                subtitle = stringResource(R.string.menu_status_locked).takeIf { selectedInput.inputId in settings.lockedInputs },
                                checked = selectedInput.inputId in settings.lockedInputs,
                                onToggle = { vm.toggleInputLock(selectedInput.inputId) },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.common_choose),
            stringResource(R.string.hint_back) to stringResource(R.string.action_cancel),
            trailing = stringResource(R.string.assign_hint_cec),
        )
    }

    if (pickingImage) {
        TileImagePicker(
            vm = vm,
            onPick = { path ->
                draft = draft.copy(imagePath = path)
                pickingImage = false
            },
        )
    }
    }
}

@Composable
private fun InputRow(input: HdmiInput, assignment: InputAssignment?, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = RoundedCornerShape(9.dp),
        container = if (selected) LumenColors.CardAlt else Color(0xFF0F0F12),
        focusedContainer = LumenColors.CardAlt,
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .then(if (selected) Modifier.border(1.dp, Color.White, RoundedCornerShape(9.dp)) else Modifier.border(1.dp, LumenColors.CardAlt, RoundedCornerShape(9.dp)))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(input.portLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    text = when {
                        input.cecDeviceName != null -> stringResource(R.string.assign_detected_cec, input.cecDeviceName)
                        input.isDemo -> stringResource(R.string.assign_demo_port)
                        else -> stringResource(R.string.assign_no_device)
                    },
                    fontSize = 9.sp,
                    color = LumenColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (assignment != null && assignment.hasImage) {
                AsyncImage(
                    model = File(assignment.imagePath),
                    contentDescription = assignment.displayName(LocalContext.current.resources),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(50.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else if (assignment != null) {
                Box(
                    Modifier
                        .width(44.dp)
                        .height(28.dp)
                        .background(assignment.type.color, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(assignment.type.initials, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            } else {
                Box(
                    Modifier
                        .width(44.dp)
                        .height(28.dp)
                        .border(1.dp, LumenColors.Border, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.assign_free), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Muted)
                }
            }
        }
    }
}

@Composable
private fun DeviceChip(type: DeviceType, selected: Boolean, onClick: () -> Unit) {
    val isOther = type == DeviceType.OTHER
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.height(62.dp),
        shape = RoundedCornerShape(8.dp),
        container = if (isOther) Color.Transparent else type.color,
        glowColor = if (isOther) null else type.color,
        borderInset = 2.dp,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    when {
                        selected -> Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp))
                        isOther -> Modifier.border(1.dp, LumenColors.Border, RoundedCornerShape(8.dp))
                        else -> Modifier
                    },
                ),
        ) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(type.initials, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(stringResource(type.labelRes), fontSize = 7.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(13.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.common_selected), tint = if (isOther) Color.Black else type.color, modifier = Modifier.size(9.dp))
                }
            }
        }
    }
}

/** Champ « Nom affiché » (clavier à l'écran de la TV). */
@Composable
private fun NameField(value: String, placeholder: String, onValueChange: (String) -> Unit) {
    val label = stringResource(R.string.assign_display_name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Muted, modifier = Modifier.width(80.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Color(0xFF0F0F12), RoundedCornerShape(6.dp))
                        .border(1.dp, LumenColors.Border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, fontSize = 11.sp, color = LumenColors.Muted)
                    }
                    inner()
                }
            },
        )
    }
}
