package be.lumen.tv.ui.widgets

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.data.widgets.WidgetsRepository
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.WidgetSource
import be.lumen.tv.model.WifiSecurity
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Réglages des widgets : villes, agendas ICS, flux d'actualités, devises et cryptos, Wi-Fi invités. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val state by vm.widgets.collectAsState()
    val w = settings.widgets
    // L'écran ouvert relit toutes les sources (même sans widget sur l'accueil) pour montrer ce qui marche.
    LaunchedEffect(Unit) { vm.refreshWidgets(force = true) }
    val notSet = stringResource(R.string.server_not_set)

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.WIDGETS_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.widgets_title),
            subtitle = stringResource(R.string.widgets_subtitle),
            onBack = onBack,
            trailing = { PillButton(text = stringResource(R.string.widgets_refresh), primary = true, onClick = { vm.refreshWidgets(force = true) }) },
        )
        Spacer(Modifier.height(6.dp))
        Text(statusLine(state.updatedAt, state.loading, state.failed), fontSize = 9.sp, color = if (state.failed.isEmpty()) LumenColors.Muted else LumenColors.Standby)
        Spacer(Modifier.height(10.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // ---- Météo et agenda ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.widgets_cities))
                repeat(WidgetSettings.MAX_CITIES) { i ->
                    SettingRow(stringResource(R.string.widgets_city_n, i + 1), w.cities.getOrNull(i) ?: notSet, onClick = { vm.editCity(i) }) { Edit() }
                }
                SectionLabel(stringResource(R.string.widgets_calendars))
                w.calendars.forEach { cal ->
                    SettingRow(cal.name.ifBlank { WidgetsRepository.hostOf(cal.url) }, cal.url, onClick = { vm.removeCalendar(cal.url) }) {
                        Text(stringResource(R.string.widgets_remove), fontSize = 9.sp, color = LumenColors.Muted)
                    }
                }
                if (w.calendars.size < WidgetSettings.MAX_CALENDARS) {
                    PillButton(text = stringResource(R.string.widgets_calendar_add), onClick = vm::addCalendar)
                }
                Text(stringResource(R.string.widgets_calendar_help), fontSize = 9.sp, color = LumenColors.Muted)
            }

            // ---- Actualités ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.widgets_feeds, w.feeds.size, WidgetSettings.MAX_FEEDS))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WidgetSettings.FEED_PRESETS.forEach { preset ->
                        PillButton(text = preset.name, selected = w.feeds.any { it.url == preset.url }, onClick = { vm.toggleFeed(preset) })
                    }
                }
                w.feeds.filter { f -> WidgetSettings.FEED_PRESETS.none { it.url == f.url } }.forEach { feed ->
                    SettingRow(feed.name, feed.url, onClick = { vm.toggleFeed(feed) }) {
                        Text(stringResource(R.string.widgets_remove), fontSize = 9.sp, color = LumenColors.Muted)
                    }
                }
                if (w.feeds.size < WidgetSettings.MAX_FEEDS) PillButton(text = stringResource(R.string.widgets_feed_add), onClick = vm::addFeed)
                Text(stringResource(R.string.widgets_feed_help), fontSize = 9.sp, color = LumenColors.Muted)
            }

            // ---- Marchés et Wi-Fi invités ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.widgets_currencies))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WidgetSettings.CURRENCIES.forEach { code ->
                        PillButton(text = code, selected = code in w.currencies, onClick = { vm.toggleCurrency(code) })
                    }
                }
                SectionLabel(stringResource(R.string.widgets_cryptos))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WidgetSettings.CRYPTOS.forEach { coin ->
                        PillButton(text = coin.name, selected = coin.id in w.cryptos, onClick = { vm.toggleCrypto(coin.id) })
                    }
                }
                Text(stringResource(R.string.widgets_markets_help), fontSize = 9.sp, color = LumenColors.Muted)

                SectionLabel(stringResource(R.string.widgets_wifi))
                SettingRow(stringResource(R.string.wifi_ssid), w.wifi.ssid.ifBlank { notSet }, onClick = vm::editWifiSsid) { Edit() }
                if (w.wifi.security != WifiSecurity.OPEN) {
                    SettingRow(stringResource(R.string.wifi_password), if (w.wifi.password.isBlank()) notSet else MASK, onClick = vm::editWifiPassword) { Edit() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WifiSecurity.entries.forEach { sec ->
                        PillButton(text = stringResource(sec.labelRes), selected = w.wifi.security == sec, onClick = { vm.setWifi(w.wifi.copy(security = sec)) })
                    }
                }
                ToggleRow(stringResource(R.string.wifi_hidden), null, w.wifi.hidden, onToggle = { vm.setWifi(w.wifi.copy(hidden = it)) })
                if (w.wifi.configured) QrImage(text = w.wifi.qrPayload(), modifier = Modifier.size(96.dp))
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
private fun Edit() {
    Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
}

@Composable
private fun statusLine(updatedAt: Long, loading: Boolean, failed: Set<WidgetSource>): String {
    if (loading) return stringResource(R.string.pexels_loading)
    if (updatedAt == 0L) return stringResource(R.string.widgets_never)
    val time = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault()))
    if (failed.isEmpty()) return stringResource(R.string.widgets_updated, time)
    val names = failed.sortedBy { it.ordinal }.map { stringResource(sourceLabel(it)) }.joinToString(", ")
    return stringResource(R.string.widgets_updated_failed, time, names)
}

private fun sourceLabel(source: WidgetSource): Int = when (source) {
    WidgetSource.CITIES -> R.string.widget_cities
    WidgetSource.AGENDA -> R.string.widget_agenda
    WidgetSource.NEWS -> R.string.widget_news
    WidgetSource.RATES -> R.string.widgets_currencies
    WidgetSource.CRYPTO -> R.string.widgets_cryptos
}

private const val MASK = "••••••"
