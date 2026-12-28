package be.lumen.tv.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.FocusEffect
import be.lumen.tv.model.FontChoice
import be.lumen.tv.model.HomeScenario
import be.lumen.tv.model.IconStyle
import be.lumen.tv.model.SurfaceStyle
import be.lumen.tv.model.ThemePreset
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.ui.theme.LumenFonts
import be.lumen.tv.ui.theme.ThemePalette

/**
 * Apparence (v0.6) : scénario d'accueil, thème ou couleurs du fond, effet de focus, police, surfaces,
 * pack et style d'icônes, looks enregistrés. Chaque choix s'applique tout de suite à toute l'interface.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val appearance = settings.appearance
    val scenario = settings.homeLayout.scenario
    val packs = remember { vm.installedIconPacks() }
    var lookActions by rememberSaveable { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.APPEARANCE_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.lumen_appearance), subtitle = stringResource(R.string.appearance_subtitle), onBack = onBack)
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Section(stringResource(R.string.appearance_scenario)) {
                HomeScenario.entries.forEachIndexed { index, s ->
                    PillButton(
                        stringResource(s.labelRes),
                        onClick = { vm.applyScenario(s) },
                        selected = s == scenario,
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
            Text(stringResource(scenario.descriptionRes), fontSize = 10.sp, color = LumenColors.Muted)

            Section(stringResource(R.string.appearance_theme)) {
                ThemePreset.entries.forEach { preset ->
                    ThemeTile(preset, selected = !appearance.wallpaperColors && appearance.theme == preset) {
                        vm.setAppearance { it.copy(theme = preset, wallpaperColors = false) }
                    }
                }
                PillButton(
                    stringResource(R.string.appearance_wallpaper_colors),
                    onClick = { vm.setAppearance { it.copy(wallpaperColors = !it.wallpaperColors) } },
                    selected = appearance.wallpaperColors,
                )
            }

            Section(stringResource(R.string.appearance_focus)) {
                FocusEffect.entries.forEach { f ->
                    PillButton(stringResource(f.labelRes), onClick = { vm.setAppearance { it.copy(focus = f) } }, selected = appearance.focus == f)
                }
            }

            Section(stringResource(R.string.appearance_font)) {
                FontChoice.entries.forEach { f -> FontTile(f, selected = appearance.font == f) { vm.setAppearance { it.copy(font = f) } } }
            }

            Section(stringResource(R.string.appearance_surfaces)) {
                SurfaceStyle.entries.forEach { st ->
                    PillButton(stringResource(st.labelRes), onClick = { vm.setAppearance { it.copy(surfaces = st) } }, selected = appearance.surfaces == st)
                }
            }
            Text(stringResource(R.string.appearance_glass_note), fontSize = 9.sp, color = LumenColors.Muted)

            Section(stringResource(R.string.appearance_icon_pack)) {
                PillButton(stringResource(R.string.appearance_icon_pack_none), onClick = { vm.setAppearance { it.copy(iconPack = "") } }, selected = appearance.iconPack.isBlank())
                packs.forEach { pack ->
                    PillButton(pack.label, onClick = { vm.setAppearance { it.copy(iconPack = pack.packageName) } }, selected = appearance.iconPack == pack.packageName)
                }
            }
            if (packs.isEmpty()) Text(stringResource(R.string.appearance_icon_pack_empty), fontSize = 9.sp, color = LumenColors.Muted)

            Section(stringResource(R.string.appearance_icon_style)) {
                IconStyle.entries.forEach { st ->
                    PillButton(stringResource(st.labelRes), onClick = { vm.setAppearance { it.copy(iconStyle = st) } }, selected = appearance.iconStyle == st)
                }
            }

            Section(stringResource(R.string.appearance_looks)) {
                PillButton(stringResource(R.string.look_save), onClick = vm::saveLook, primary = true)
                settings.savedLooks.forEach { look ->
                    FocusSurface(
                        onClick = { vm.applyLook(look.id) },
                        onLongClick = { lookActions = if (lookActions == look.id) null else look.id },
                        shape = RoundedCornerShape(999.dp),
                        container = if (look.appearance == appearance) Color.White else LumenColors.Card,
                        scale = 1.04f,
                    ) {
                        Text(
                            look.name,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (look.appearance == appearance) Color.Black else Color.White,
                        )
                    }
                    if (lookActions == look.id) {
                        PillButton(stringResource(R.string.menu_rename), onClick = { lookActions = null; vm.renameLook(look.id) })
                        PillButton(stringResource(R.string.look_delete), onClick = { lookActions = null; vm.deleteLook(look.id) })
                    }
                }
            }
            if (settings.savedLooks.isNotEmpty()) Text(stringResource(R.string.look_hint), fontSize = 9.sp, color = LumenColors.Muted)
        }
        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.common_choose),
            stringResource(R.string.hint_back) to stringResource(R.string.common_close),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(title, color = LumenColors.Light)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Carte d'un thème : sa couleur de surface et son accent. */
@Composable
private fun ThemeTile(preset: ThemePreset, selected: Boolean, onClick: () -> Unit) {
    val palette = ThemePalette.of(preset)
    val label = stringResource(preset.labelRes)
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .width(76.dp)
            .height(46.dp)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(9.dp),
        container = palette.card,
        glowColor = Color.White.copy(alpha = 0.3f),
    ) {
        Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(9.dp).background(palette.highlight, CircleShape))
                Box(Modifier.size(9.dp).background(palette.borderLight, CircleShape))
            }
            Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, Color.White, RoundedCornerShape(9.dp)),
            )
        }
    }
}

/** Choix d'une police, écrit dans cette police. */
@Composable
private fun FontTile(choice: FontChoice, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        container = if (selected) Color.White else LumenColors.Card,
        scale = 1.04f,
    ) {
        Text(
            stringResource(choice.labelRes),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = LumenFonts.of(choice),
            color = if (selected) Color.Black else Color.White,
        )
    }
}
