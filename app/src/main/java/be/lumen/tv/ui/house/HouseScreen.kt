package be.lumen.tv.ui.house

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import be.lumen.tv.ui.HouseFilter
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors

/** Maison : entités Home Assistant par pièce (OK = commander, appui long = favori) et webhooks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HouseScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val state by vm.house.collectAsState()
    val house = settings.house
    val ha = house.homeAssistant
    LaunchedEffect(Unit) { vm.refreshHouse(quiet = state.entities.isNotEmpty()) }
    var filter by remember { mutableStateOf<HouseFilter>(if (house.favorites.isEmpty()) HouseFilter.All else HouseFilter.Favorites) }
    val notSet = stringResource(R.string.server_not_set)

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.HOUSE_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        val error = state.error
        val subtitle = when {
            !ha.configured -> stringResource(R.string.house_subtitle_none)
            error != null -> stringResource(houseErrorRes(error))
            state.loading && state.entities.isEmpty() -> stringResource(R.string.pexels_loading)
            else -> stringResource(R.string.house_subtitle, hostOf(ha.baseUrl), state.entities.size)
        }
        ScreenHeader(
            title = stringResource(R.string.house_title),
            subtitle = subtitle,
            onBack = onBack,
            trailing = { if (ha.configured) PillButton(text = stringResource(R.string.widgets_refresh), primary = true, onClick = { vm.refreshHouse() }) },
        )
        Spacer(Modifier.height(12.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // ---- Entités ----
            Column(Modifier.weight(2.4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!ha.configured) {
                    Text(stringResource(R.string.house_intro), fontSize = 11.sp, color = LumenColors.Light)
                    Text(stringResource(R.string.house_token_help), fontSize = 9.sp, color = LumenColors.Muted)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PillButton(stringResource(R.string.house_filter_favorites), selected = filter == HouseFilter.Favorites, onClick = { filter = HouseFilter.Favorites })
                        state.areas.forEach { area ->
                            PillButton(area, selected = filter == HouseFilter.Area(area), onClick = { filter = HouseFilter.Area(area) })
                        }
                        if (state.entities.any { it.area.isBlank() } && state.areas.isNotEmpty()) {
                            PillButton(stringResource(R.string.house_filter_no_area), selected = filter == HouseFilter.NoArea, onClick = { filter = HouseFilter.NoArea })
                        }
                        PillButton(stringResource(R.string.house_filter_all), selected = filter == HouseFilter.All, onClick = { filter = HouseFilter.All })
                    }
                    val shown = filter.select(state.entities, house.favorites)
                    if (shown.isEmpty()) {
                        val empty = if (filter == HouseFilter.Favorites) R.string.house_favorites_empty else R.string.widget_detail_empty
                        Text(stringResource(empty), fontSize = 10.sp, color = LumenColors.Muted)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(6.dp),
                    ) {
                        items(shown, key = { it.id }) { entity ->
                            EntityTile(
                                entity = entity,
                                favorite = entity.id in house.favorites,
                                busy = state.busy == entity.id,
                                onClick = { vm.runEntity(entity) },
                                onLongClick = { vm.toggleHouseFavorite(entity) },
                            )
                        }
                    }
                }
            }

            // ---- Serveur et webhooks ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.house_server))
                SettingRow(stringResource(R.string.house_ha_url), ha.url.ifBlank { notSet }, onClick = vm::editHaUrl) { Edit() }
                SettingRow(stringResource(R.string.house_ha_token), if (ha.token.isBlank()) notSet else MASK, onClick = vm::editHaToken) { Edit() }

                SectionLabel(stringResource(R.string.webhooks_title))
                house.webhooks.forEach { hook -> WebhookCard(vm, hook) }
                PillButton(stringResource(R.string.webhook_add), onClick = vm::addWebhook)
                Text(stringResource(R.string.webhooks_help), fontSize = 9.sp, color = LumenColors.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.house_hint_ok),
            stringResource(R.string.hint_key_hold_ok) to stringResource(R.string.house_hint_favorite),
            stringResource(R.string.hint_back) to stringResource(R.string.all_apps_back_home),
        )
    }
}

@Composable
internal fun EntityTile(entity: HaEntity, favorite: Boolean, busy: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val state = stateLabel(entity)
    val description = listOf(entity.name, state, actionLabel(entity)).joinToString(", ")
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().height(84.dp).semantics { contentDescription = description },
        shape = RoundedCornerShape(10.dp),
        container = if (entity.active) LumenColors.CardAlt else LumenColors.Card,
        glowColor = LumenColors.Highlight.copy(alpha = 0.5f),
    ) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.padding(top = 4.dp).size(8.dp).background(if (entity.active) LumenColors.On else LumenColors.Border, CircleShape))
                Text(entity.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (favorite) Text("★", fontSize = 10.sp, color = LumenColors.Light)
            }
            Column {
                Text(if (busy) stringResource(R.string.house_busy) else state, fontSize = 10.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(actionLabel(entity), fontSize = 8.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun WebhookCard(vm: MainViewModel, hook: WebhookButton) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingRow(hook.name, hook.url, onClick = { vm.fireWebhook(hook.id) }) {
            Text(stringResource(R.string.webhook_send), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton(hook.method.name, selected = hook.method == WebhookMethod.POST, onClick = { vm.toggleWebhookMethod(hook.id) })
            PillButton(stringResource(R.string.webhook_rename), onClick = { vm.renameWebhook(hook.id) })
            PillButton(stringResource(R.string.webhook_url), onClick = { vm.editWebhookUrl(hook.id) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (hook.method == WebhookMethod.POST) PillButton(stringResource(R.string.webhook_body), onClick = { vm.editWebhookBody(hook.id) })
            PillButton(stringResource(R.string.widgets_remove), onClick = { vm.removeWebhook(hook.id) })
        }
        ToggleRow(stringResource(R.string.webhook_protected), stringResource(R.string.webhook_protected_desc), hook.protected, onToggle = { vm.toggleWebhookProtected(hook.id) })
    }
}

@Composable
private fun Edit() {
    Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
}

internal fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/')

private const val MASK = "••••••"
