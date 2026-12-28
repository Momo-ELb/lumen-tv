package be.lumen.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.data.NetworkKind
import be.lumen.tv.model.CalendarEvent
import be.lumen.tv.model.CryptoPrice
import be.lumen.tv.model.FxRate
import be.lumen.tv.model.NewsItem
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.model.WidgetSource
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.house.countdown
import be.lumen.tv.ui.house.stateLabel
import be.lumen.tv.ui.timer.rememberRemaining
import be.lumen.tv.ui.theme.LumenColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Widgets v0.8 de la rangée de widgets (ceux de la v0.4 restent dans HomeRows). */
@Composable
internal fun MoreWidget(kind: WidgetKind, data: WidgetData, onOpen: () -> Unit, onNote: () -> Unit, onEdit: () -> Unit) {
    val w = data.widgets
    when (kind) {
        WidgetKind.CITIES -> WidgetCard(stringResource(R.string.widget_cities), onClick = onOpen, onLongClick = onEdit, width = 210.dp) {
            when {
                w.cities.isNotEmpty() -> w.cities.take(3).forEach { city ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(city.place, fontSize = 9.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.saver_temperature, city.temperatureC), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                WidgetSource.CITIES in w.failed -> Hint(stringResource(R.string.widget_source_failed))
                else -> Hint(stringResource(if (data.settings.cities.isEmpty()) R.string.widget_cities_none else R.string.pexels_loading))
            }
        }
        WidgetKind.AGENDA -> WidgetCard(stringResource(R.string.widget_agenda), onClick = onOpen, onLongClick = onEdit, width = 240.dp) {
            when {
                w.events.isNotEmpty() -> w.events.take(2).forEach { e ->
                    Text(eventLine(e), fontSize = 9.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                WidgetSource.AGENDA in w.failed -> Hint(stringResource(R.string.widget_source_failed))
                data.settings.calendars.isEmpty() -> Hint(stringResource(R.string.widget_agenda_none))
                else -> Hint(stringResource(R.string.widget_agenda_empty))
            }
        }
        WidgetKind.NEWS -> NewsWidget(data, onOpen, onEdit)
        WidgetKind.MARKETS -> {
            val title = if (w.ratesDate.isBlank()) stringResource(R.string.widget_markets) else stringResource(R.string.widget_markets_date, shortDate(w.ratesDate))
            WidgetCard(title, onClick = onOpen, onLongClick = onEdit, width = 210.dp) {
                if (w.rates.isEmpty() && w.cryptos.isEmpty()) {
                    val failed = WidgetSource.RATES in w.failed || WidgetSource.CRYPTO in w.failed
                    Hint(stringResource(if (failed) R.string.widget_source_failed else R.string.pexels_loading))
                } else {
                    if (w.rates.isNotEmpty()) Text(ratesLine(w.rates.take(2)), fontSize = 9.sp, color = Color.White, maxLines = 1)
                    w.cryptos.firstOrNull()?.let { c ->
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(cryptoLine(c), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            c.change24h?.let { Text(changeText(it), fontSize = 9.sp, color = changeColor(it)) }
                        }
                    }
                }
            }
        }
        WidgetKind.NETWORK -> WidgetCard(stringResource(R.string.widget_network), onClick = {}, onLongClick = onEdit) {
            val label = when (data.network) {
                NetworkKind.WIFI -> R.string.network_wifi
                NetworkKind.ETHERNET -> R.string.network_ethernet
                NetworkKind.OTHER -> R.string.network_other
                NetworkKind.NONE -> R.string.network_none
            }
            Text(stringResource(label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            val status = stringResource(if (data.internet) R.string.widget_internet_ok else R.string.widget_internet_none)
            Text(listOfNotNull(data.ip, status).joinToString(" · "), fontSize = 9.sp, color = if (data.internet) LumenColors.Light else LumenColors.Standby, maxLines = 1)
        }
        WidgetKind.NOTE -> {
            val note = data.note
            WidgetCard(
                if (note?.author.isNullOrBlank()) stringResource(R.string.widget_note) else stringResource(R.string.widget_note_from, note?.author.orEmpty()),
                onClick = onNote,
                onLongClick = onEdit,
                width = 210.dp,
                titleColor = Color(0xFFFDE68A),
            ) {
                if (note == null) {
                    Hint(stringResource(R.string.widget_note_none))
                } else {
                    Text(note.text, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        WidgetKind.WIFI_QR -> {
            val wifi = data.settings.wifi
            WidgetCard(stringResource(R.string.widget_wifi), onClick = onOpen, onLongClick = onEdit, width = 180.dp) {
                if (!wifi.configured) {
                    Hint(stringResource(R.string.widget_wifi_none))
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        QrImage(text = wifi.qrPayload(), modifier = Modifier.size(34.dp), sizePx = 256)
                        Column {
                            Text(wifi.ssid, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(R.string.widget_wifi_hint), fontSize = 8.sp, color = LumenColors.Light, maxLines = 1)
                        }
                    }
                }
            }
        }
        WidgetKind.HOUSE -> WidgetCard(stringResource(R.string.widget_house), onClick = onOpen, onLongClick = onEdit, width = 210.dp) {
            when {
                !data.houseConfigured -> Hint(stringResource(R.string.widget_house_none))
                data.houseFavorites.isEmpty() -> Hint(stringResource(R.string.widget_house_no_favorites))
                else -> data.houseFavorites.take(3).forEach { e ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).background(if (e.active) LumenColors.On else LumenColors.Border, CircleShape))
                        Text(e.name, fontSize = 9.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(stateLabel(e), fontSize = 8.sp, color = LumenColors.Light, maxLines = 1)
                    }
                }
            }
        }
        WidgetKind.TIMER -> {
            val timer = data.timer
            val remaining = rememberRemaining(timer)
            WidgetCard(stringResource(R.string.widget_timer), onClick = onOpen, onLongClick = onEdit) {
                when {
                    timer.finished -> Text(stringResource(R.string.timer_done_title), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LumenColors.Standby)
                    timer.running -> {
                        Text(countdown(remaining), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Hint(stringResource(R.string.widget_timer_left))
                    }
                    else -> Hint(stringResource(R.string.widget_timer_off))
                }
            }
        }
        else -> Unit
    }
}

/** Actualités : un titre à la fois, le suivant toutes les 8 secondes (5 premiers titres). */
@Composable
private fun NewsWidget(data: WidgetData, onOpen: () -> Unit, onEdit: () -> Unit) {
    val news = data.widgets.news
    var index by remember(news) { mutableIntStateOf(0) }
    LaunchedEffect(news) {
        if (news.size < 2) return@LaunchedEffect
        while (true) {
            delay(NEWS_ROTATION_MS)
            index = (index + 1) % news.size.coerceAtMost(NEWS_ROTATED)
        }
    }
    val item = news.getOrNull(index)
    val ago = item?.let { agoText(it) }.orEmpty()
    val title = when {
        item == null -> stringResource(R.string.widget_news)
        ago.isBlank() -> item.source
        else -> stringResource(R.string.widget_news_from, item.source, ago)
    }
    WidgetCard(title, onClick = onOpen, onLongClick = onEdit, width = 260.dp) {
        when {
            item != null -> Text(item.title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            WidgetSource.NEWS in data.widgets.failed -> Hint(stringResource(R.string.widget_source_failed))
            data.settings.feeds.isEmpty() -> Hint(stringResource(R.string.widget_news_none))
            else -> Hint(stringResource(R.string.pexels_loading))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 9.sp, color = LumenColors.Light, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

// ---- Mise en forme (partagée avec la fenêtre de détail) ------------------------------------------

private val TIME = DateTimeFormatter.ofPattern("HH:mm")

/** « Aujourd'hui 17:30 · Cours », « Demain toute la journée · Anniversaire », « ven. 2 09:00 · … ». */
@Composable
internal fun eventLine(e: CalendarEvent, today: LocalDate = LocalDate.now()): String {
    val day = when (e.start.toLocalDate()) {
        today -> stringResource(R.string.widget_today)
        today.plusDays(1) -> stringResource(R.string.widget_tomorrow)
        else -> DateTimeFormatter.ofPattern("EEE d", LocalConfiguration.current.locales[0]).format(e.start)
    }
    val time = if (e.allDay) stringResource(R.string.widget_all_day) else TIME.format(e.start)
    return "$day $time · ${e.title}"
}

/** « il y a 12 min », « il y a 3 h », sinon la date. */
@Composable
internal fun agoText(item: NewsItem, now: Long = System.currentTimeMillis()): String {
    val published = item.published ?: return ""
    val minutes = ((now - published) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 60 -> stringResource(R.string.widget_minutes_ago, minutes.toInt())
        minutes < 48 * 60 -> stringResource(R.string.widget_hours_ago, (minutes / 60).toInt())
        else -> DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0]).format(java.time.Instant.ofEpochMilli(published).atZone(java.time.ZoneId.systemDefault()))
    }
}

internal fun ratesLine(rates: List<FxRate>): String = rates.joinToString(" · ") { rateText(it) }

/** « 1,1750 USD » (4 décimales, comme la BCE ; 2 au-delà de 100). */
internal fun rateText(rate: FxRate): String {
    val digits = if (rate.rate >= 100) 2 else 4
    return String.format(Locale.getDefault(), "%.${digits}f", rate.rate) + " " + rate.currency
}

internal fun cryptoLine(c: CryptoPrice): String =
    c.symbol + " " + String.format(Locale.getDefault(), if (c.eur >= 100) "%,.0f" else "%,.2f", c.eur) + " €"

internal fun changeText(change: Double): String =
    (if (change >= 0) "+" else "-") + String.format(Locale.getDefault(), "%.1f", abs(change)) + " %"

internal fun changeColor(change: Double): Color = if (change >= 0) Color(0xFF4ADE80) else Color(0xFFF87171)

/** « 2026-12-24 » → « 24/12 ». */
internal fun shortDate(iso: String): String =
    runCatching { DateTimeFormatter.ofPattern("dd/MM").format(LocalDate.parse(iso)) }.getOrDefault(iso)

private const val NEWS_ROTATION_MS = 8_000L
private const val NEWS_ROTATED = 5
