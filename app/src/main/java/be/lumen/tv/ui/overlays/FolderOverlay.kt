package be.lumen.tv.ui.overlays

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppFolder
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.home.AddTile
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.home.AppTileWidth
import be.lumen.tv.ui.theme.LumenColors

/** Dossier ouvert : ses apps en grille, ajouter, renommer, dissoudre. */
@Composable
fun FolderOverlay(folder: AppFolder, apps: List<TvApp>, settings: AppSettings, vm: MainViewModel) {
    val container = HomeContainer.Folder(folder.id)
    val first = remember { FocusRequester() }
    LaunchedEffect(folder.id) { runCatching { first.requestFocus() } }
    val kids = settings.kidsMode

    OverlayScrim(Modifier.testTag(TestTags.FOLDER)) {
        Column(
            Modifier
                .width(470.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(folder.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                Text(pluralStringResource(R.plurals.apps_count, apps.size, apps.size), fontSize = 9.sp, color = LumenColors.Light)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.heightIn(max = 300.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
                    AppTile(
                        app = app,
                        custom = settings.custom(app.packageName),
                        showBanner = settings.appBanners,
                        locked = app.packageName in settings.lockedApps,
                        onClick = { vm.closeFolder(); vm.launchApp(app) },
                        onLongClick = { vm.openAppMenu(app, container) },
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                        width = AppTileWidth + 20.dp,
                    )
                }
                if (!kids) {
                    item(key = "add") {
                        AddTile(
                            label = stringResource(R.string.folder_add),
                            onClick = { vm.openPicker(AppPickerTarget.Container(container)) },
                            modifier = if (apps.isEmpty()) Modifier.focusRequester(first) else Modifier,
                            width = AppTileWidth + 20.dp,
                            height = (AppTileWidth + 20.dp) * 9 / 16,
                        )
                    }
                }
            }
            if (!kids) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(stringResource(R.string.folder_rename), onClick = { vm.renameFolder(folder.id) })
                    PillButton(stringResource(R.string.folder_dissolve), onClick = { vm.dissolveFolder(folder.id) })
                }
            }
            Text(stringResource(R.string.folder_hint), fontSize = 9.sp, color = LumenColors.Light)
        }
    }
}
