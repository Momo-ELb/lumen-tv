package be.lumen.tv.ui.overlays

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.RowArrangement
import be.lumen.tv.ui.AppMenuPage
import be.lumen.tv.ui.AppMenuState
import be.lumen.tv.ui.components.OverlayMenuItem
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.home.displayName
import be.lumen.tv.ui.home.rowTitle
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage

/** Une ligne du menu : libellé, action, couleur (rouge pour Désinstaller). */
private data class MenuEntry(val label: String, val color: Color = Color.White, val action: () -> Unit)

/**
 * Menu d'app (appui long) : ouvrir, Dock, rangées, dossiers, déplacer, renommer, apparence, masquer,
 * verrouiller, infos, désinstaller. En mode enfants, seule l'ouverture est proposée.
 */
@Composable
fun AppMenuOverlay(state: AppMenuState, settings: AppSettings, vm: MainViewModel) {
    val app = state.app
    val layout = settings.homeLayout
    val name = app.displayName(settings.custom(app.packageName))
    val first = remember(state.page) { FocusRequester() }
    LaunchedEffect(state.page) { runCatching { first.requestFocus() } }

    val entries: List<MenuEntry> = when (state.page) {
        AppMenuPage.MAIN -> mainEntries(state, settings, vm)
        AppMenuPage.PICK_ROW -> buildList {
            layout.appRows.forEach { row ->
                add(MenuEntry(rowTitle(row)) {
                    vm.addTo(HomeContainer.Row(row.id), app.packageName)
                    vm.closeAppMenu()
                })
            }
            add(MenuEntry(stringResource(R.string.menu_new_row)) { vm.newRowWith(app) })
            add(MenuEntry(stringResource(R.string.menu_back)) { vm.showAppMenuPage(AppMenuPage.MAIN) })
        }
        AppMenuPage.PICK_FOLDER -> buildList {
            layout.folders.forEach { folder ->
                add(MenuEntry(folder.name) { vm.putInFolder(folder.id, app, state.container) })
            }
            add(MenuEntry(stringResource(R.string.menu_new_folder)) { vm.newFolderWith(app, state.container) })
            add(MenuEntry(stringResource(R.string.menu_back)) { vm.showAppMenuPage(AppMenuPage.MAIN) })
        }
    }

    val subtitle = when {
        state.page == AppMenuPage.PICK_ROW -> stringResource(R.string.menu_pick_row, name)
        state.page == AppMenuPage.PICK_FOLDER -> stringResource(R.string.menu_pick_folder, name)
        app.packageName in settings.lockedApps -> stringResource(R.string.menu_status_locked)
        app.packageName in settings.hiddenApps -> stringResource(R.string.menu_status_hidden)
        layout.contains(HomeContainer.Dock, app.packageName) -> stringResource(R.string.menu_status_dock)
        state.container is HomeContainer.Row -> layout.row(state.container.id)?.let { stringResource(R.string.menu_status_row, rowTitle(it)) }
        else -> null
    }

    OverlayScrim(Modifier.testTag(TestTags.APP_MENU)) {
        Column(
            Modifier
                .width(300.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = app.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    if (subtitle != null) Text(subtitle, fontSize = 9.sp, color = LumenColors.Muted)
                }
            }
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(entries.size) { index ->
                    val entry = entries[index]
                    OverlayMenuItem(
                        label = entry.label,
                        onClick = entry.action,
                        color = entry.color,
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun mainEntries(state: AppMenuState, settings: AppSettings, vm: MainViewModel): List<MenuEntry> {
    val app = state.app
    val layout = settings.homeLayout
    val container = state.container
    val item = HomeItem.App(app.packageName)
    val open = MenuEntry(stringResource(R.string.menu_open)) {
        vm.closeAppMenu()
        vm.launchApp(app)
    }
    val close = MenuEntry(stringResource(R.string.menu_close)) { vm.closeAppMenu() }
    if (settings.kidsMode) return listOf(open, close)

    val inDock = layout.contains(HomeContainer.Dock, app.packageName)
    val red = Color(0xFFF87171)
    return buildList {
        add(open)
        add(
            if (inDock) {
                MenuEntry(stringResource(R.string.menu_remove_dock)) { vm.removeFrom(HomeContainer.Dock, item); vm.closeAppMenu() }
            } else {
                MenuEntry(stringResource(R.string.menu_add_dock)) { vm.addTo(HomeContainer.Dock, app.packageName); vm.closeAppMenu() }
            },
        )
        add(MenuEntry(stringResource(R.string.menu_add_row)) { vm.showAppMenuPage(AppMenuPage.PICK_ROW) })
        add(MenuEntry(stringResource(R.string.menu_add_folder)) { vm.showAppMenuPage(AppMenuPage.PICK_FOLDER) })
        when (container) {
            is HomeContainer.Row -> {
                add(MenuEntry(stringResource(R.string.menu_remove_row)) { vm.removeFrom(container, item); vm.closeAppMenu() })
                val row = layout.row(container.id)
                if (row != null && row.arrangement != RowArrangement.GRID) {
                    val big = row.items.any { it is HomeItem.App && it.packageName == app.packageName && it.big }
                    add(MenuEntry(stringResource(if (big) R.string.menu_normal_tile else R.string.menu_big_tile)) {
                        vm.toggleBigTile(container.id, app.packageName)
                        vm.closeAppMenu()
                    })
                }
            }
            is HomeContainer.Folder -> add(MenuEntry(stringResource(R.string.menu_remove_folder)) { vm.removeFrom(container, item); vm.closeAppMenu() })
            else -> Unit
        }
        if (container != null && (container !is HomeContainer.Dock || inDock)) {
            add(MenuEntry(stringResource(R.string.menu_move_left)) { vm.moveIn(container, item, -1) })
            add(MenuEntry(stringResource(R.string.menu_move_right)) { vm.moveIn(container, item, +1) })
        }
        state.categoryId?.let { id ->
            add(MenuEntry(stringResource(R.string.menu_remove_category)) { vm.removeFromCategory(id, app.packageName) })
        }
        add(MenuEntry(stringResource(R.string.menu_rename)) { vm.renameApp(app) })
        add(MenuEntry(stringResource(R.string.menu_appearance)) { vm.openAppearance(app) })
        add(MenuEntry(stringResource(if (app.packageName in settings.hiddenApps) R.string.menu_unhide else R.string.menu_hide)) { vm.toggleHidden(app) })
        add(MenuEntry(stringResource(if (app.packageName in settings.lockedApps) R.string.menu_unlock else R.string.menu_lock)) { vm.toggleAppLock(app) })
        add(MenuEntry(stringResource(R.string.menu_info)) { vm.closeAppMenu(); vm.openAppInfo(app) })
        add(MenuEntry(stringResource(R.string.menu_uninstall), color = red) { vm.closeAppMenu(); vm.uninstall(app) })
        add(close)
    }
}
