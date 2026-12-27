package be.lumen.tv.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppCategory
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.home.displayName
import be.lumen.tv.ui.theme.LumenColors

val CategoryLabels = mapOf(
    AppCategory.VIDEO to R.string.category_video,
    AppCategory.MUSIC to R.string.category_music,
    AppCategory.GAMES to R.string.category_games,
    AppCategory.NEWS to R.string.category_news,
    AppCategory.PHOTOS to R.string.category_photos,
    AppCategory.EDUCATION to R.string.category_education,
    AppCategory.TOOLS to R.string.category_tools,
    AppCategory.OTHER to R.string.category_other,
)

private const val ALL = "all"
private const val HIDDEN = "hidden"
private const val AUTO = "auto:"
private const val USER = "user:"

/** Toutes les apps, par catégorie (automatiques ou perso) ; les apps masquées ont leur propre liste. */
@Composable
fun AllAppsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val apps by vm.apps.collectAsState()
    val settings by vm.settings.collectAsState()
    var selected by rememberSaveable { mutableStateOf(ALL) }

    val visible = remember(apps, settings.hiddenApps) { apps.filter { it.packageName !in settings.hiddenApps } }
    val hidden = remember(apps, settings.hiddenApps) { apps.filter { it.packageName in settings.hiddenApps } }
    val byCategory = remember(visible) { visible.groupBy { it.category } }
    val userCategory = settings.userCategories.firstOrNull { USER + it.id == selected }
    val shown: List<TvApp> = when {
        selected == ALL -> visible
        selected == HIDDEN -> hidden
        selected.startsWith(AUTO) -> AppCategory.entries.firstOrNull { AUTO + it.name == selected }?.let { byCategory[it] }.orEmpty()
        userCategory != null -> userCategory.apps.mapNotNull { pkg -> visible.firstOrNull { it.packageName == pkg } }
        else -> visible
    }
    val title = when {
        selected == ALL -> stringResource(R.string.category_all)
        selected == HIDDEN -> stringResource(R.string.hidden_apps)
        selected.startsWith(AUTO) -> AppCategory.entries.firstOrNull { AUTO + it.name == selected }
            ?.let { stringResource(CategoryLabels.getValue(it)) }.orEmpty()
        else -> userCategory?.name.orEmpty()
    }
    val firstCategory = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstCategory.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.ALL_APPS)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.all_apps),
            subtitle = pluralStringResource(R.plurals.apps_count, visible.size, visible.size),
            onBack = onBack,
        )
        Spacer(Modifier.height(14.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            LazyColumn(
                Modifier
                    .width(190.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = ALL) {
                    CategoryButton(stringResource(R.string.category_all), visible.size, selected == ALL, { selected = ALL }, Modifier.focusRequester(firstCategory))
                }
                items(AppCategory.entries.filter { byCategory[it].orEmpty().isNotEmpty() }, key = { AUTO + it.name }) { category ->
                    CategoryButton(
                        stringResource(CategoryLabels.getValue(category)),
                        byCategory[category].orEmpty().size,
                        selected == AUTO + category.name,
                        { selected = AUTO + category.name },
                    )
                }
                item(key = "mine") {
                    SectionLabel(stringResource(R.string.my_categories), modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 2.dp))
                }
                items(settings.userCategories, key = { USER + it.id }) { category ->
                    CategoryButton(category.name, category.apps.size, selected == USER + category.id, { selected = USER + category.id })
                }
                item(key = "new") {
                    CategoryButton("+ " + stringResource(R.string.new_category), null, false, { vm.createCategory() })
                }
                item(key = HIDDEN) {
                    Spacer(Modifier.height(8.dp))
                    CategoryButton(stringResource(R.string.hidden_apps), hidden.size, selected == HIDDEN, { selected = HIDDEN })
                }
            }

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            pluralStringResource(R.plurals.apps_count, shown.size, shown.size) +
                                if (userCategory != null) " · " + stringResource(R.string.category_kind_user)
                                else if (selected.startsWith(AUTO)) " · " + stringResource(R.string.category_kind_auto) else "",
                            fontSize = 9.sp,
                            color = LumenColors.Muted,
                        )
                    }
                    if (userCategory != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(stringResource(R.string.edit_choose_apps), onClick = { vm.openPicker(AppPickerTarget.Category(userCategory.id)) })
                            PillButton(stringResource(R.string.menu_rename), onClick = { vm.renameCategory(userCategory.id) })
                            PillButton(stringResource(R.string.category_delete), onClick = {
                                vm.deleteCategory(userCategory.id)
                                selected = ALL
                            })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(shown, key = { _, app -> app.packageName }) { _, app ->
                        val custom = settings.custom(app.packageName)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AppTile(
                                app = app,
                                custom = custom,
                                showBanner = settings.appBanners,
                                locked = app.packageName in settings.lockedApps,
                                onClick = { vm.launchApp(app) },
                                onLongClick = { vm.openAppMenu(app, container = null, categoryId = userCategory?.id) },
                                width = 128.dp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                app.displayName(custom),
                                fontSize = 9.sp,
                                color = LumenColors.Light,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.hint_open),
            stringResource(R.string.hint_key_hold_ok) to stringResource(R.string.hint_options),
            stringResource(R.string.hint_back) to stringResource(R.string.all_apps_back_home),
        )
    }
}

@Composable
private fun CategoryButton(label: String, count: Int?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(8.dp),
        container = if (selected) Color.White else Color.Transparent,
        contentColor = if (selected) Color.Black else Color.White,
        scale = 1.03f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.Black else Color.White,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) Text(count.toString(), fontSize = 10.sp, color = if (selected) Color.Black else LumenColors.Muted)
        }
    }
}
