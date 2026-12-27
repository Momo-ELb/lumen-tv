package be.lumen.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import be.lumen.tv.R
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.DockConfig
import be.lumen.tv.model.DockSurface
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.theme.LumenColors

/**
 * Dock en bas de l'accueil : apps et dossiers choisis, puis « Toutes les apps » et « + ».
 * Il s'estompe au repos si l'option est active ; une touche le fait revenir.
 */
@Composable
fun Dock(
    config: DockConfig,
    entries: List<RowEntry>,
    customOf: (String) -> AppCustom,
    lockedApps: Set<String>,
    showBanners: Boolean,
    resting: Boolean,
    showEditButtons: Boolean,
    actions: TileActions,
    onAllApps: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileWidth = 96.dp * config.size.scale
    val (background, border) = when (config.surface) {
        DockSurface.DARK -> Color(0xFF09090B).copy(alpha = 0.94f) to Color.White.copy(alpha = 0.14f)
        DockSurface.TRANSLUCENT -> LumenColors.Card.copy(alpha = 0.62f) to Color.White.copy(alpha = 0.14f)
        DockSurface.NONE -> Color.Transparent to Color.Transparent
    }
    val dockLabel = stringResource(R.string.dock)
    Row(
        modifier
            .testTag(TestTags.DOCK)
            .semantics { contentDescription = dockLabel }
            .alpha(if (config.fadeAtRest && resting) 0.35f else 1f)
            .background(background, RoundedCornerShape(14.dp))
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (entries.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(entries, key = { it.key }) { entry ->
                    when (entry) {
                        is RowEntry.App -> AppTile(
                            app = entry.app,
                            custom = customOf(entry.app.packageName),
                            showBanner = showBanners,
                            locked = entry.app.packageName in lockedApps,
                            onClick = { actions.onApp(entry.app) },
                            onLongClick = { actions.onAppLong(entry.app) },
                            width = tileWidth,
                        )
                        is RowEntry.Folder -> FolderTile(
                            folder = entry.folder,
                            apps = entry.apps,
                            onClick = { actions.onFolder(entry.folder) },
                            onLongClick = { actions.onFolderLong(entry.folder) },
                            width = tileWidth,
                        )
                    }
                }
            }
            if (showEditButtons) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(tileWidth * 0.4f)
                        .background(Color.White.copy(alpha = 0.2f)),
                )
            }
        }
        if (showEditButtons) {
            DockButton(stringResource(R.string.all_apps), onAllApps, tileWidth) {
                Icon(Icons.Filled.Menu, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            DockButton(stringResource(R.string.dock_add), onAdd, tileWidth) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = LumenColors.Light, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DockButton(label: String, onClick: () -> Unit, tileWidth: androidx.compose.ui.unit.Dp, icon: @Composable () -> Unit) {
    val side = tileWidth * 9 / 16
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .size(side)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
        borderInset = 2.dp,
    ) {
        Box(Modifier.size(side), contentAlignment = Alignment.Center) { icon() }
    }
}
