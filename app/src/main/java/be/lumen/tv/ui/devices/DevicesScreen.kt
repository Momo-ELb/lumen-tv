package be.lumen.tv.ui.devices

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.data.device.BraviaCommand
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.BtDevice
import be.lumen.tv.ui.BraviaStatus
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors

/** TV et appareils : veille et écran éteint (contrôle IP Bravia), HDMI-CEC, Bluetooth, son, recopie, ambiance. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val state by vm.devices.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val notSet = stringResource(R.string.server_not_set)
    val resources = LocalContext.current.resources
    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshDevices() }
    LaunchedEffect(Unit) {
        vm.refreshDevices()
        if (settings.braviaPsk.isNotBlank()) vm.testBravia()
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.DEVICES_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.devices_title),
            subtitle = stringResource(R.string.devices_subtitle),
            onBack = onBack,
            trailing = { PillButton(text = stringResource(R.string.widgets_refresh), primary = true, onClick = vm::refreshDevices) },
        )
        Spacer(Modifier.height(12.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // ---- TV : contrôle IP et HDMI-CEC ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.bravia_section))
                SettingRow(stringResource(R.string.bravia_psk), if (settings.braviaPsk.isBlank()) notSet else MASK, onClick = vm::editBraviaPsk) {
                    Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
                }
                Text(braviaStatus(state.bravia, state.braviaModel, settings.braviaPsk.isBlank()), fontSize = 9.sp, color = if (state.bravia == BraviaStatus.OK) LumenColors.On else LumenColors.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillButton(stringResource(R.string.bravia_standby), onClick = { vm.tvCommand(BraviaCommand.STANDBY) })
                    PillButton(stringResource(R.string.bravia_picture_off), onClick = { vm.tvCommand(BraviaCommand.PICTURE_OFF) })
                    PillButton(stringResource(R.string.bravia_test), onClick = { vm.testBravia() })
                }
                Text(stringResource(R.string.bravia_help), fontSize = 9.sp, color = LumenColors.Muted)

                SectionLabel(stringResource(R.string.cec_section))
                inputs.forEach { input ->
                    val name = settings.assignments[input.inputId]?.displayName(resources) ?: input.cecDeviceName
                    SettingRow(listOfNotNull(input.portLabel, name).joinToString(" · "), stringResource(R.string.cec_wake_desc), onClick = { vm.switchTo(input) }) {
                        Text(stringResource(R.string.cec_wake), fontSize = 9.sp, color = Color.White)
                    }
                }
                Text(stringResource(R.string.cec_help), fontSize = 9.sp, color = LumenColors.Muted)
            }

            // ---- Bluetooth, son, recopie d'écran ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.bt_section))
                if (!state.bluetoothAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PillButton(stringResource(R.string.bt_allow), primary = true, onClick = { btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) })
                } else if (state.bluetooth.isEmpty()) {
                    Text(stringResource(R.string.bt_none), fontSize = 9.sp, color = LumenColors.Muted)
                }
                state.bluetooth.forEach { device ->
                    SettingRow(device.name, btLine(device), onClick = vm::openBluetoothSettings) {
                        if (device.battery >= 0) Text(stringResource(R.string.bt_battery, device.battery), fontSize = 10.sp, color = batteryColor(device.battery))
                    }
                }
                PillButton(stringResource(R.string.bt_settings), onClick = vm::openBluetoothSettings)

                SectionLabel(stringResource(R.string.audio_section))
                if (state.outputs.isEmpty()) Text(stringResource(R.string.widget_detail_empty), fontSize = 9.sp, color = LumenColors.Muted)
                state.outputs.forEach { out ->
                    val current = state.currentOutput?.typeRes == out.typeRes && (state.currentOutput?.name == out.name)
                    SettingRow(stringResource(out.typeRes), out.name.ifBlank { null }, onClick = vm::openSoundSettings) {
                        if (current) Text(stringResource(R.string.audio_active), fontSize = 9.sp, color = LumenColors.On)
                    }
                }
                PillButton(stringResource(R.string.audio_settings), onClick = vm::openSoundSettings)

                SectionLabel(stringResource(R.string.mirror_section))
                if (state.mirroring.isEmpty()) {
                    Text(stringResource(R.string.mirror_none), fontSize = 9.sp, color = LumenColors.Muted)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.mirroring.forEach { app -> PillButton(app.label, onClick = { vm.launchApp(app) }) }
                    }
                }
                Text(stringResource(R.string.mirror_help), fontSize = 9.sp, color = LumenColors.Muted)
            }

            // ---- Éclairage d'ambiance ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val ambient = settings.ambient
                SectionLabel(stringResource(R.string.ambient_section))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AmbientProvider.entries.forEach { p ->
                        PillButton(stringResource(p.labelRes), selected = ambient.provider == p, onClick = { vm.setAmbientProvider(p) })
                    }
                }
                if (ambient.provider != AmbientProvider.NONE) {
                    SettingRow(stringResource(R.string.ambient_url), ambient.url.ifBlank { notSet }, onClick = vm::editAmbientUrl) {
                        Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
                    }
                    if (ambient.provider == AmbientProvider.HYPERION) {
                        SettingRow(stringResource(R.string.ambient_token), if (ambient.token.isBlank()) stringResource(R.string.ambient_token_none) else MASK, onClick = vm::editAmbientToken) {
                            Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
                        }
                    }
                    SectionLabel(stringResource(R.string.ambient_brightness, ambient.brightness))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AmbientSettings.BRIGHTNESS.forEach { b ->
                            PillButton(stringResource(R.string.percent_value, b), selected = ambient.brightness == b, onClick = { vm.setAmbientBrightness(b) })
                        }
                    }
                    ToggleRow(stringResource(R.string.ambient_off_leaving), stringResource(R.string.ambient_off_leaving_desc), ambient.offWhenLeaving, onToggle = vm::setAmbientOffWhenLeaving)
                    PillButton(stringResource(R.string.ambient_test), primary = true, onClick = vm::testAmbient)
                }
                Text(stringResource(R.string.ambient_help), fontSize = 9.sp, color = LumenColors.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.common_choose),
            stringResource(R.string.hint_back) to stringResource(R.string.all_apps_back_home),
        )
    }
}

@Composable
private fun braviaStatus(status: BraviaStatus, model: String, noKey: Boolean): String = when {
    noKey -> stringResource(R.string.bravia_status_none)
    status == BraviaStatus.OK -> stringResource(R.string.bravia_status_ok, model.ifBlank { stringResource(R.string.bravia_tv) })
    status == BraviaStatus.TESTING -> stringResource(R.string.pexels_loading)
    status == BraviaStatus.AUTH -> stringResource(R.string.bravia_auth_failed)
    status == BraviaStatus.UNREACHABLE -> stringResource(R.string.bravia_unreachable)
    else -> stringResource(R.string.bravia_status_unknown)
}

@Composable
private fun btLine(device: BtDevice): String =
    stringResource(device.kind.labelRes) + " · " + stringResource(if (device.connected) R.string.bt_connected else R.string.bt_paired)

private fun batteryColor(level: Int): Color = when {
    level <= 15 -> Color(0xFFF87171)
    level <= 30 -> LumenColors.Standby
    else -> LumenColors.Light
}

private const val MASK = "••••••"
