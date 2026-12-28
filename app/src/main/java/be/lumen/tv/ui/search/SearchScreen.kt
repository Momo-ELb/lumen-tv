package be.lumen.tv.ui.search

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.model.ContentCard
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.searchBy
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.home.ContentTile
import be.lumen.tv.ui.home.displayName
import be.lumen.tv.ui.theme.LumenColors

/** Une destination de Lumen trouvable par la recherche (écran ou réglage), avec ses mots-clés traduits. */
internal data class LumenEntry(
    @StringRes val title: Int,
    @StringRes val place: Int,
    @StringRes val keywords: Int,
    val screen: Screen,
)

internal val lumenEntries = listOf(
    LumenEntry(R.string.decoration, R.string.app_name, R.string.search_kw_decoration, Screen.Decoration),
    LumenEntry(R.string.edit_title, R.string.app_name, R.string.search_kw_edit_home, Screen.EditHome),
    LumenEntry(R.string.lumen_appearance, R.string.app_name, R.string.search_kw_appearance, Screen.Appearance),
    LumenEntry(R.string.widgets_title, R.string.app_name, R.string.search_kw_widgets, Screen.Widgets),
    LumenEntry(R.string.house_title, R.string.app_name, R.string.search_kw_house, Screen.House),
    LumenEntry(R.string.devices_title, R.string.app_name, R.string.search_kw_devices, Screen.Devices),
    LumenEntry(R.string.timer_title, R.string.app_name, R.string.search_kw_timer, Screen.Timer),
    LumenEntry(R.string.about_title, R.string.app_name, R.string.search_kw_about, Screen.About),
    LumenEntry(R.string.search_entry_dock, R.string.edit_title, R.string.search_kw_dock, Screen.EditHome),
    LumenEntry(R.string.quick_settings, R.string.app_name, R.string.search_kw_settings, Screen.Settings),
    LumenEntry(R.string.search_entry_kids, R.string.quick_settings, R.string.search_kw_kids, Screen.Settings),
    LumenEntry(R.string.search_entry_oled, R.string.quick_settings, R.string.search_kw_oled, Screen.Settings),
    LumenEntry(R.string.search_entry_weather, R.string.quick_settings, R.string.search_kw_weather, Screen.Settings),
    LumenEntry(R.string.search_entry_content_access, R.string.quick_settings, R.string.search_kw_content, Screen.Settings),
    LumenEntry(R.string.search_entry_now_playing, R.string.quick_settings, R.string.search_kw_now_playing, Screen.Settings),
    LumenEntry(R.string.settings_remap, R.string.quick_settings, R.string.search_kw_remap, Screen.Remap),
    LumenEntry(R.string.all_apps, R.string.app_name, R.string.search_kw_all_apps, Screen.AllApps),
    LumenEntry(R.string.phone_title, R.string.app_name, R.string.search_kw_phone, Screen.Phone),
    LumenEntry(R.string.assign_input, R.string.quick_settings, R.string.search_kw_assign, Screen.Assign(null)),
)

private const val MAX_RESULTS = 12

/** Recherche globale : apps, entrées HDMI, réglages de Lumen et contenus ; saisie possible depuis le téléphone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: MainViewModel, onBack: () -> Unit) {
    val query by vm.searchQuery.collectAsState()
    val settings by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val content by vm.content.collectAsState()
    val upload by vm.upload.collectAsState()
    val res = LocalContext.current.resources
    val kids = settings.kidsMode
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }

    // Le téléphone peut taper la recherche tant que l'écran est ouvert.
    LifecycleResumeEffect(Unit) {
        vm.startUploadServer(UploadTarget.SEARCH)
        onPauseOrDispose { vm.stopUploadServer() }
    }

    val visibleApps = remember(apps, settings.hiddenApps, kids, settings.kidsAllowedApps) {
        apps.filter { it.packageName !in settings.hiddenApps && (!kids || it.packageName in settings.kidsAllowedApps) }
    }
    val foundApps = remember(query, visibleApps, settings.appCustom) {
        visibleApps.searchBy(query, MAX_RESULTS) { listOf(it.displayName(settings.custom(it.packageName)), it.label) }
    }
    val visibleInputs = remember(inputs, settings.assignments, kids) {
        if (kids) inputs.filter { settings.assignments[it.inputId]?.hideInKids != true } else inputs
    }
    val inputName: (HdmiInput) -> String = { input ->
        settings.assignments[input.inputId]?.displayName(res) ?: input.cecDeviceName ?: input.portLabel
    }
    val foundInputs = remember(query, visibleInputs, settings.assignments) {
        visibleInputs.searchBy(query, MAX_RESULTS) { input ->
            listOfNotNull(inputName(input), input.portLabel, input.cecDeviceName, settings.assignments[input.inputId]?.type?.initials)
        }
    }
    val foundEntries = remember(query, kids) {
        if (kids) emptyList() else lumenEntries.searchBy(query, MAX_RESULTS) { e -> listOf(res.getString(e.title), res.getString(e.keywords)) }
    }
    val foundContent = remember(query, content, visibleApps) {
        val allowed = visibleApps.map { it.packageName }.toSet()
        (content.watchNext + content.channels.flatMap { it.cards })
            .filter { it.packageName in allowed }
            .distinctBy { it.key }
            .searchBy(query, MAX_RESULTS) { listOf(it.title, it.episodeTitle) }
    }
    val appName: (String) -> String = { pkg -> visibleApps.firstOrNull { it.packageName == pkg }?.displayName(settings.custom(pkg)) ?: pkg }
    val nothing = query.isNotBlank() && foundApps.isEmpty() && foundInputs.isEmpty() && foundEntries.isEmpty() && foundContent.isEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.SEARCH)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.search_title), subtitle = stringResource(R.string.search_subtitle), onBack = onBack)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SearchField(query, onChange = vm::setSearchQuery, modifier = Modifier.focusRequester(field))
                if (query.isBlank()) {
                    Text(stringResource(R.string.search_hint), fontSize = 11.sp, color = LumenColors.Muted)
                }
                if (nothing) {
                    Text(stringResource(R.string.search_nothing, query), fontSize = 12.sp, color = LumenColors.Light)
                }
                if (foundApps.isNotEmpty()) {
                    ResultSection(stringResource(R.string.search_section_apps, foundApps.size)) {
                        foundApps.forEach { app -> ResultTile(app.displayName(settings.custom(app.packageName)), null) { vm.launchApp(app) } }
                    }
                }
                if (foundInputs.isNotEmpty()) {
                    ResultSection(stringResource(R.string.search_section_inputs, foundInputs.size)) {
                        foundInputs.forEach { input -> ResultTile(inputName(input), input.portLabel) { vm.switchTo(input) } }
                    }
                }
                if (foundEntries.isNotEmpty()) {
                    ResultSection(stringResource(R.string.search_section_lumen, foundEntries.size)) {
                        foundEntries.forEach { e -> ResultTile(stringResource(e.title), stringResource(e.place)) { vm.navigate(e.screen) } }
                    }
                }
                if (foundContent.isNotEmpty()) {
                    ResultSection(stringResource(R.string.search_section_content, foundContent.size)) {
                        foundContent.forEach { card: ContentCard -> ContentTile(card, appName(card.packageName), onClick = { vm.openContent(card) }) }
                    }
                }
            }
            PhoneTypingPanel(upload)
        }
        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.hint_open),
            stringResource(R.string.hint_back) to stringResource(R.string.common_close),
        )
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.search_title)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {}),
        modifier = modifier
            .fillMaxWidth()
            .testTag(TestTags.SEARCH_FIELD)
            .semantics { contentDescription = label },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(LumenColors.Card, RoundedCornerShape(999.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(999.dp))
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(stringResource(R.string.search_placeholder), fontSize = 16.sp, color = LumenColors.Muted)
                inner()
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(title, color = LumenColors.Light)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun ResultTile(title: String, subtitle: String?, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .width(170.dp)
            .height(48.dp),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 9.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Panneau « Taper depuis le téléphone » : QR code du serveur local en mode texte. */
@Composable
private fun PhoneTypingPanel(upload: UploadState) {
    Column(
        Modifier
            .width(230.dp)
            .background(LumenColors.Card, RoundedCornerShape(14.dp))
            .border(1.dp, LumenColors.Border, RoundedCornerShape(14.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.search_phone_title), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        when (upload) {
            is UploadState.Ready -> QrImage(upload.url, Modifier.size(140.dp))
            is UploadState.Error -> Text(upload.message, fontSize = 10.sp, color = LumenColors.Light, textAlign = TextAlign.Center)
            UploadState.Stopped -> Spacer(Modifier.size(140.dp))
        }
        Text(stringResource(R.string.search_phone_body), fontSize = 10.sp, color = LumenColors.Light, textAlign = TextAlign.Center)
        Text(stringResource(R.string.phone_same_network), fontSize = 9.sp, color = LumenColors.Muted, textAlign = TextAlign.Center)
    }
}
