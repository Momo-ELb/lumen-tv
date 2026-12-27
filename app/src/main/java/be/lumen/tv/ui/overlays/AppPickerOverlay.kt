package be.lumen.tv.ui.overlays

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.home.displayName
import be.lumen.tv.ui.home.rowTitle
import be.lumen.tv.ui.theme.LumenColors

/** Choix des apps d'un Dock, d'une rangée, d'un dossier ou d'une catégorie : OK ajoute ou retire. */
@Composable
fun AppPickerOverlay(target: AppPickerTarget, apps: List<TvApp>, settings: AppSettings, vm: MainViewModel) {
    val layout = settings.homeLayout
    val selected: Set<String> = when (target) {
        is AppPickerTarget.Container -> layout.items(target.container)
            .mapNotNull { (it as? HomeItem.App)?.packageName }
            .toSet()
        is AppPickerTarget.Category -> settings.userCategories.firstOrNull { it.id == target.id }?.apps.orEmpty().toSet()
    }
    val title = when (target) {
        is AppPickerTarget.Container -> when (val c = target.container) {
            HomeContainer.Dock -> stringResource(R.string.picker_title_dock)
            is HomeContainer.Row -> stringResource(R.string.picker_title_in, layout.row(c.id)?.let { rowTitle(it) }.orEmpty())
            is HomeContainer.Folder -> stringResource(R.string.picker_title_in, layout.folder(c.id)?.name.orEmpty())
        }
        is AppPickerTarget.Category -> stringResource(
            R.string.picker_title_in,
            settings.userCategories.firstOrNull { it.id == target.id }?.name.orEmpty(),
        )
    }
    val visible = apps.filter { it.packageName !in settings.hiddenApps }
    val first = remember(target) { FocusRequester() }
    LaunchedEffect(target) { runCatching { first.requestFocus() } }

    OverlayScrim(Modifier.testTag(TestTags.PICKER)) {
        Column(
            Modifier
                .width(760.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(stringResource(R.string.picker_hint), fontSize = 9.sp, color = LumenColors.Light)
                }
                PillButton(stringResource(R.string.action_done), onClick = { vm.closePicker() }, primary = true)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.heightIn(max = 380.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                    val isSelected = app.packageName in selected
                    val name = app.displayName(settings.custom(app.packageName))
                    val selectedLabel = stringResource(R.string.picker_selected, name)
                    Box(Modifier.semantics { contentDescription = if (isSelected) selectedLabel else name }) {
                        AppTile(
                            app = app,
                            custom = settings.custom(app.packageName),
                            showBanner = settings.appBanners,
                            locked = false,
                            onClick = { vm.togglePicked(target, app.packageName) },
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            width = 112.dp,
                        )
                        if (isSelected) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(16.dp)
                                    .background(LumenColors.On, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
