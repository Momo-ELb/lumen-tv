package be.lumen.tv.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.home.AppTile
import be.lumen.tv.ui.theme.LumenColors

/** Toutes les applications : OK = ouvrir, appui long = favori (affiché sur l'accueil). */
@Composable
fun AllAppsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val apps by vm.apps.collectAsState()
    val settings by vm.settings.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = "Toutes les apps",
            subtitle = "${apps.size} applications · ${settings.favorites.size} favorites sur l'accueil",
            onBack = onBack,
        )
        Spacer(Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(apps, key = { it.packageName }) { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppTile(
                        app = app,
                        showBanner = settings.appBanners,
                        onClick = { vm.launchApp(app) },
                        onLongClick = { vm.openAppMenu(app) },
                        isFavorite = app.packageName in settings.favorites,
                        width = 116.dp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        app.label,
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

        Spacer(Modifier.height(10.dp))
        HintBar("OK" to "Ouvrir", "Maintenir OK" to "Favoris, déplacer, infos", "Retour" to "Accueil")
    }
}
