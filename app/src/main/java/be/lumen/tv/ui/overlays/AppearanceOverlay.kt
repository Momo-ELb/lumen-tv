package be.lumen.tv.ui.overlays

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.TileShape
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.assign.TileImagePicker
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.tileShape
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.theme.LumenColors

private val ShapeLabels = mapOf(
    TileShape.DEFAULT to R.string.shape_default,
    TileShape.ROUNDED to R.string.shape_rounded,
    TileShape.CAPSULE to R.string.shape_capsule,
    TileShape.SQUARE to R.string.shape_square,
    TileShape.SQUIRCLE to R.string.shape_squircle,
)

private val ColorLabels = listOf(R.string.color_white, R.string.color_light_grey, R.string.color_soft_yellow, R.string.color_soft_blue)

/** Apparence d'une app : image perso (téléphone ou TV/USB), forme de la tuile, couleur du nom. */
@Composable
fun AppearanceOverlay(app: TvApp, settings: AppSettings, vm: MainViewModel) {
    var draft by remember(app.packageName) { mutableStateOf(settings.custom(app.packageName)) }
    var pickingImage by remember { mutableStateOf(false) }
    BackHandler(enabled = pickingImage) { pickingImage = false }
    val first = remember { FocusRequester() }
    LaunchedEffect(app.packageName) { runCatching { first.requestFocus() } }

    OverlayScrim(Modifier.testTag(TestTags.APPEARANCE)) {
        Column(
            Modifier
                .width(380.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.appearance_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Box(Modifier.align(Alignment.CenterHorizontally)) {
                AppTile(
                    app = app,
                    custom = draft,
                    showBanner = settings.appBanners,
                    locked = false,
                    onClick = {},
                    width = 160.dp,
                )
            }

            SectionLabel(stringResource(R.string.appearance_image))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.appearance_choose_image), onClick = { pickingImage = true }, modifier = Modifier.focusRequester(first))
                PillButton(stringResource(R.string.appearance_original_image), onClick = { draft = draft.copy(imagePath = "") })
            }

            SectionLabel(stringResource(R.string.appearance_shape))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TileShape.entries.forEach { shape ->
                    val label = stringResource(ShapeLabels.getValue(shape))
                    FocusSurface(
                        onClick = { draft = draft.copy(shape = shape) },
                        modifier = Modifier
                            .size(width = 62.dp, height = 46.dp)
                            .semantics {
                                contentDescription = label
                                selected = draft.shape == shape
                            },
                        shape = RoundedCornerShape(8.dp),
                        container = if (draft.shape == shape) LumenColors.CardAlt else Color(0xFF0F0F12),
                        borderInset = 2.dp,
                    ) {
                        Column(
                            Modifier.padding(4.dp).align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(width = 28.dp, height = 16.dp)
                                    .background(if (draft.shape == shape) Color.White else LumenColors.BorderLight, tileShape(shape, RoundedCornerShape(4.dp))),
                            )
                            Text(label, fontSize = 8.sp, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.appearance_label_color))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppCustom.LABEL_COLORS.forEachIndexed { index, argb ->
                    val label = stringResource(ColorLabels[index])
                    val isSelected = !draft.hideLabel && (draft.labelColor ?: AppCustom.LABEL_COLORS.first()) == argb
                    FocusSurface(
                        onClick = { draft = draft.copy(labelColor = if (index == 0) null else argb, hideLabel = false) },
                        modifier = Modifier
                            .size(24.dp)
                            .semantics {
                                contentDescription = label
                                selected = isSelected
                            },
                        shape = CircleShape,
                        container = Color(argb),
                        borderInset = 1.dp,
                    ) {
                        if (isSelected) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .border(2.dp, Color.Black, CircleShape),
                            )
                        }
                    }
                }
                PillButton(
                    stringResource(R.string.appearance_no_label),
                    onClick = { draft = draft.copy(hideLabel = !draft.hideLabel) },
                    selected = draft.hideLabel,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(stringResource(R.string.action_save), onClick = { vm.saveAppearance(app.packageName, draft) }, primary = true)
                PillButton(stringResource(R.string.action_cancel), onClick = { vm.closeAppearance() })
            }
        }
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
