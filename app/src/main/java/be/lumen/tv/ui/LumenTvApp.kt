package be.lumen.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.apps.AllAppsScreen
import be.lumen.tv.ui.assign.AssignInputScreen
import be.lumen.tv.ui.components.AppMenuOverlay
import be.lumen.tv.ui.components.PinDialog
import be.lumen.tv.ui.decoration.DecorationScreen
import be.lumen.tv.ui.home.HomeScreen
import be.lumen.tv.ui.remap.RemapScreen
import be.lumen.tv.ui.settings.QuickSettingsScreen

@Composable
fun LumenTvApp(vm: MainViewModel) {
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val pin by vm.pin.collectAsState()
    val appMenu by vm.appMenu.collectAsState()
    val learning by vm.learning.collectAsState()
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    // Retour : ferme d'abord une fenêtre superposée, puis revient à l'accueil ; sur l'accueil, ne fait rien.
    BackHandler(enabled = screen != Screen.Home || pin != null || appMenu != null || learning != null) { vm.back() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(vm)
            Screen.AllApps -> AllAppsScreen(vm, onBack = { vm.back() })
            is Screen.Assign -> AssignInputScreen(vm, initialInputId = s.inputId, onBack = { vm.back() })
            Screen.Decoration -> DecorationScreen(vm, onBack = { vm.back() })
            Screen.Settings -> QuickSettingsScreen(vm, onBack = { vm.back() })
            Screen.Remap -> RemapScreen(vm, onBack = { vm.back() })
        }

        appMenu?.let { app ->
            val isFavorite = app.packageName in settings.favorites
            AppMenuOverlay(
                app = app,
                isFavorite = isFavorite,
                onOpen = { vm.closeAppMenu(); vm.launchApp(app) },
                onToggleFavorite = { vm.toggleFavorite(app.packageName); vm.closeAppMenu() },
                onMoveLeft = { vm.moveFavorite(app.packageName, -1) },
                onMoveRight = { vm.moveFavorite(app.packageName, +1) },
                onInfo = { vm.closeAppMenu(); vm.openAppInfo(app) },
                onClose = { vm.closeAppMenu() },
            )
        }

        pin?.let { request ->
            PinDialog(
                request = request,
                onDigit = { vm.pinDigit(it) },
                onBackspace = { vm.pinBackspace() },
                onCancel = { vm.cancelPin() },
            )
        }
    }
}
