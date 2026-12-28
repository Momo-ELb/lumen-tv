package be.lumen.tv.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.model.WidgetsState
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.house.EntityTile
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import be.lumen.tv.ui.home.agoText
import be.lumen.tv.ui.home.changeColor
import be.lumen.tv.ui.home.changeText
import be.lumen.tv.ui.home.cryptoLine
import be.lumen.tv.ui.home.eventLine
import be.lumen.tv.ui.home.rateText
import be.lumen.tv.ui.home.shortDate
import be.lumen.tv.ui.theme.LumenColors

/** Un widget en grand : tous les titres, l'agenda de la semaine, tous les taux, le QR du Wi-Fi invités. */
@Composable
fun WidgetDetail(vm: MainViewModel, kind: WidgetKind, data: WidgetsState, settings: AppSettings) {
    val close = remember { FocusRequester() }
    LaunchedEffect(kind) { runCatching { close.requestFocus() } }
    OverlayScrim(Modifier.testTag(TestTags.WIDGET_DETAIL)) {
        Column(
            Modifier
                .width(560.dp)
                .heightIn(max = 460.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(titleOf(kind)), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                when (kind) {
                    WidgetKind.HOUSE -> PillButton(stringResource(R.string.house_open), onClick = { vm.closeWidget(); vm.navigate(Screen.House) })
                    WidgetKind.WIFI_QR -> Unit
                    else -> PillButton(stringResource(R.string.widgets_refresh), onClick = { vm.refreshWidgets(force = true) })
                }
                PillButton(stringResource(R.string.common_close), onClick = vm::closeWidget, modifier = Modifier.focusRequester(close), primary = true)
            }
            when (kind) {
                WidgetKind.NEWS -> NewsList(vm, data)
                WidgetKind.AGENDA -> AgendaList(data)
                WidgetKind.MARKETS -> MarketsList(data)
                WidgetKind.CITIES -> CitiesList(data)
                WidgetKind.WIFI_QR -> WifiDetail(settings)
                WidgetKind.HOUSE -> HouseDetail(vm, settings)
                else -> Unit
            }
        }
    }
}

private fun titleOf(kind: WidgetKind): Int = when (kind) {
    WidgetKind.NEWS -> R.string.widget_news
    WidgetKind.AGENDA -> R.string.widget_agenda
    WidgetKind.MARKETS -> R.string.widget_markets
    WidgetKind.CITIES -> R.string.widget_cities
    WidgetKind.HOUSE -> R.string.widget_house
    else -> R.string.widget_wifi
}

/** Favoris Home Assistant : OK = commander sans quitter l'accueil. */
@Composable
private fun HouseDetail(vm: MainViewModel, settings: AppSettings) {
    val house by vm.house.collectAsState()
    val favorites = house.favorites(settings.house.favorites)
    if (!settings.house.homeAssistant.configured) {
        Text(stringResource(R.string.widget_house_none), fontSize = 10.sp, color = LumenColors.Muted)
        return
    }
    if (favorites.isEmpty()) {
        Text(stringResource(R.string.widget_house_no_favorites), fontSize = 10.sp, color = LumenColors.Muted)
        return
    }
    LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        gridItems(favorites, key = { it.id }) { e ->
            EntityTile(entity = e, favorite = false, busy = house.busy == e.id, onClick = { vm.runEntity(e) }, onLongClick = null)
        }
    }
}

@Composable
private fun Empty() {
    Text(stringResource(R.string.widget_detail_empty), fontSize = 10.sp, color = LumenColors.Muted)
}

@Composable
private fun NewsList(vm: MainViewModel, data: WidgetsState) {
    if (data.news.isEmpty()) return Empty()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(data.news) { item ->
            FocusSurface(
                onClick = { if (item.link.isNotBlank()) vm.openLink(item.link) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                container = LumenColors.CardAlt,
                scale = 1.02f,
                borderInset = 2.dp,
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    val ago = agoText(item)
                    Text(if (ago.isBlank()) item.source else item.source + " · " + ago, fontSize = 8.sp, color = LumenColors.Light)
                    Text(item.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (item.summary.isNotBlank()) Text(item.summary, fontSize = 9.sp, color = LumenColors.Light, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AgendaList(data: WidgetsState) {
    if (data.events.isEmpty()) return Empty()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(data.events) { e ->
            FocusSurface(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), container = LumenColors.CardAlt, scale = 1.02f, borderInset = 2.dp) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(eventLine(e), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val extra = listOf(e.location, e.calendar).filter { it.isNotBlank() }.joinToString(" · ")
                    if (extra.isNotBlank()) Text(extra, fontSize = 9.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MarketsList(data: WidgetsState) {
    if (data.rates.isEmpty() && data.cryptos.isEmpty()) return Empty()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (data.rates.isNotEmpty()) {
            item(key = "fx") { SectionLabel(stringResource(R.string.widget_markets_ecb, shortDate(data.ratesDate))) }
            items(data.rates) { r -> Line(stringResource(R.string.widget_one_euro), rateText(r), null) }
        }
        if (data.cryptos.isNotEmpty()) {
            item(key = "crypto") { SectionLabel(stringResource(R.string.widget_markets_crypto)) }
            items(data.cryptos) { c -> Line(c.symbol, cryptoLine(c).removePrefix(c.symbol).trim(), c.change24h) }
        }
    }
}

@Composable
private fun Line(label: String, value: String, change: Double?) {
    FocusSurface(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), container = LumenColors.CardAlt, scale = 1.02f, borderInset = 2.dp) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, fontSize = 11.sp, color = LumenColors.Light, modifier = Modifier.weight(1f))
            Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            change?.let { Text(changeText(it), fontSize = 11.sp, color = changeColor(it)) }
        }
    }
}

@Composable
private fun CitiesList(data: WidgetsState) {
    if (data.cities.isEmpty()) return Empty()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(data.cities) { w ->
            val label = if (w.labelRes != 0) stringResource(w.labelRes) else ""
            Line(w.place, listOf(stringResource(R.string.saver_temperature, w.temperatureC), label).filter { it.isNotBlank() }.joinToString(" · "), null)
        }
    }
}

@Composable
private fun WifiDetail(settings: AppSettings) {
    val wifi = settings.widgets.wifi
    if (!wifi.configured) {
        Text(stringResource(R.string.widget_wifi_none), fontSize = 10.sp, color = LumenColors.Muted)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        QrImage(text = wifi.qrPayload(), modifier = Modifier.size(200.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.widget_wifi_scan), fontSize = 11.sp, color = LumenColors.Light)
            Spacer(Modifier.size(4.dp))
            SectionLabel(stringResource(R.string.wifi_ssid))
            Text(wifi.ssid, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (wifi.password.isNotBlank()) {
                SectionLabel(stringResource(R.string.wifi_password))
                Text(wifi.password, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(stringResource(wifi.security.labelRes), fontSize = 10.sp, color = LumenColors.Light)
        }
    }
}
