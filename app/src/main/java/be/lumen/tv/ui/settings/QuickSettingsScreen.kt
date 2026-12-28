package be.lumen.tv.ui.settings

import be.lumen.tv.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import be.lumen.tv.ui.TestTags
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import be.lumen.tv.BuildConfig
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors

/** Réglages rapides : raccourcis système + options du launcher. */
@Composable
fun QuickSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val weather by vm.weather.collectAsState()
    val content by vm.content.collectAsState()
    val notificationAccess by vm.notificationAccess.collectAsState()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), vm::onTvListingsPermission)

    fun open(action: String) {
        runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    val assignedSummary = inputs.mapNotNull { settings.assignments[it.inputId]?.type?.initials }
        .ifEmpty { listOf(stringResource(R.string.settings_none_assigned)) }
        .joinToString(" · ")

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.SETTINGS)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.quick_settings), subtitle = stringResource(R.string.settings_subtitle), onBack = onBack)
        Spacer(Modifier.height(16.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // ---- Colonne gauche : système ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel(stringResource(R.string.settings_tv))
                SettingRow(title = stringResource(R.string.network_wifi), subtitle = stringResource(R.string.settings_wifi_desc), onClick = { open(Settings.ACTION_WIFI_SETTINGS) }) { Chevron() }
                SettingRow(title = stringResource(R.string.settings_bluetooth), subtitle = stringResource(R.string.settings_bluetooth_desc), onClick = { open(Settings.ACTION_BLUETOOTH_SETTINGS) }) { Chevron() }
                SettingRow(title = stringResource(R.string.settings_sound), subtitle = stringResource(R.string.settings_sound_desc), onClick = { open(Settings.ACTION_SOUND_SETTINGS) }) { Chevron() }
                SettingRow(title = stringResource(R.string.settings_display), subtitle = stringResource(R.string.settings_display_desc), onClick = { open(Settings.ACTION_DISPLAY_SETTINGS) }) { Chevron() }
                SettingRow(title = stringResource(R.string.settings_screensaver), subtitle = stringResource(R.string.settings_screensaver_desc), onClick = { open(Settings.ACTION_DREAM_SETTINGS) }) { Chevron() }
                SettingRow(title = stringResource(R.string.settings_all_android), subtitle = null, onClick = { open(Settings.ACTION_SETTINGS) }) { Chevron() }

                Spacer(Modifier.height(6.dp))
                SectionLabel(stringResource(R.string.app_name))
                SettingRow(title = stringResource(R.string.settings_hdmi_inputs), subtitle = assignedSummary, onClick = { vm.navigate(Screen.Assign(null)) }) { Chevron() }
                SettingRow(title = stringResource(R.string.decoration), subtitle = stringResource(R.string.settings_decoration_desc), onClick = { vm.navigate(Screen.Decoration) }) { Chevron() }
                SettingRow(title = stringResource(R.string.lumen_appearance), subtitle = stringResource(R.string.settings_appearance_desc), onClick = { vm.navigate(Screen.Appearance) }) { Chevron() }
                SettingRow(title = stringResource(R.string.widgets_title), subtitle = stringResource(R.string.settings_widgets_desc), onClick = { vm.navigate(Screen.Widgets) }) { Chevron() }
                SettingRow(title = stringResource(R.string.house_title), subtitle = stringResource(R.string.settings_house_desc), onClick = { vm.navigate(Screen.House) }) { Chevron() }
                SettingRow(title = stringResource(R.string.devices_title), subtitle = stringResource(R.string.settings_devices_desc), onClick = { vm.navigate(Screen.Devices) }) { Chevron() }
                SettingRow(title = stringResource(R.string.timer_title), subtitle = stringResource(R.string.settings_timer_desc), onClick = { vm.navigate(Screen.Timer) }) { Chevron() }
                SettingRow(
                    title = stringResource(R.string.settings_remap),
                    subtitle = when (val n = settings.keyMappings.count { it.isActive }) {
                        0 -> stringResource(R.string.settings_remap_none)
                        else -> pluralStringResource(R.plurals.settings_remap_count, n, n)
                    },
                    onClick = { vm.navigate(Screen.Remap) },
                ) { Chevron() }
                SettingRow(title = stringResource(R.string.phone_title), subtitle = stringResource(R.string.settings_phone_desc), onClick = { vm.navigate(Screen.Phone) }) { Chevron() }
                SettingRow(
                    title = stringResource(R.string.search_entry_content_access),
                    subtitle = stringResource(if (content.access) R.string.settings_access_granted else R.string.settings_content_access_desc),
                    onClick = {
                        if (content.access) {
                            vm.refreshContent(force = true)
                        } else {
                            runCatching { permission.launch(TvContentRepository.PERMISSION) }.onFailure { vm.onTvListingsPermission(false) }
                        }
                    },
                ) { Chevron() }
                SettingRow(
                    title = stringResource(R.string.search_entry_now_playing),
                    subtitle = stringResource(if (notificationAccess) R.string.settings_access_granted else R.string.settings_now_playing_desc),
                    onClick = { vm.askNotificationAccess() },
                ) { Chevron() }
                WeatherCityRow(
                    city = settings.weatherCity,
                    status = weather?.let { stringResource(R.string.settings_weather_status, it.temperatureC, it.place) }
                        ?: stringResource(R.string.settings_weather_unavailable),
                    onApply = { vm.setWeatherCity(it) },
                )
            }

            // ---- Colonne droite : options ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel(stringResource(R.string.settings_options))
                ToggleRow(
                    title = stringResource(R.string.settings_kids),
                    subtitle = stringResource(if (settings.kidsPin.isBlank()) R.string.settings_kids_desc_new else R.string.settings_kids_desc),
                    checked = settings.kidsMode,
                    onToggle = { vm.requestKidsMode(it) },
                )
                SettingRow(
                    title = stringResource(if (settings.kidsPin.isBlank()) R.string.settings_pin_set else R.string.settings_pin_change),
                    subtitle = stringResource(R.string.settings_pin_desc),
                    onClick = { vm.changePin() },
                ) { Chevron() }
                if (settings.kidsPin.isNotBlank()) {
                    SettingRow(title = stringResource(R.string.settings_pin_remove), subtitle = stringResource(R.string.settings_pin_remove_desc), onClick = { vm.removePin() }) { Chevron() }
                }
                ToggleRow(
                    title = stringResource(R.string.common_oled),
                    subtitle = stringResource(R.string.common_oled_desc),
                    checked = settings.oledProtection,
                    onToggle = { vm.setOledProtection(it) },
                )
                ToggleRow(
                    title = stringResource(R.string.settings_banners),
                    subtitle = stringResource(R.string.settings_banners_desc),
                    checked = settings.appBanners,
                    onToggle = { vm.setAppBanners(it) },
                )
                ToggleRow(
                    title = stringResource(R.string.settings_non_tv),
                    subtitle = stringResource(R.string.settings_non_tv_desc),
                    checked = settings.showNonLeanback,
                    onToggle = { vm.setShowNonLeanback(it) },
                )

                Spacer(Modifier.height(6.dp))
                SettingRow(title = stringResource(R.string.about_title), subtitle = stringResource(R.string.settings_about_desc), onClick = { vm.navigate(Screen.About) }) { Chevron() }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(LumenColors.Card, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                ) {
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(
                        stringResource(R.string.settings_about),
                        fontSize = 9.sp,
                        color = LumenColors.Muted,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.hint_open),
            stringResource(R.string.hint_back) to stringResource(R.string.common_close),
        )
    }
}

@Composable
private fun Chevron() {
    Text("›", fontSize = 16.sp, color = LumenColors.Muted, modifier = Modifier.width(10.dp))
}

/** Ville pour la météo : champ texte + bouton Appliquer. */
@Composable
private fun WeatherCityRow(city: String, status: String, onApply: (String) -> Unit) {
    var value by remember(city) { mutableStateOf(city) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.settings_weather_city), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(status, fontSize = 9.sp, color = LumenColors.Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onApply(value) }),
                modifier = Modifier.weight(1f),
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
                        if (value.isEmpty()) Text(stringResource(R.string.settings_weather_placeholder), fontSize = 11.sp, color = LumenColors.Muted)
                        inner()
                    }
                },
            )
            PillButton(text = stringResource(R.string.common_apply), onClick = { onApply(value) })
        }
    }
}
