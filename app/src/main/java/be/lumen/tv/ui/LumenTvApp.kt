package be.lumen.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.apps.AllAppsScreen
import be.lumen.tv.ui.assign.AssignInputScreen
import be.lumen.tv.ui.components.PinDialog
import be.lumen.tv.ui.decoration.DecorationScreen
import be.lumen.tv.ui.edit.EditHomeScreen
import be.lumen.tv.ui.home.HomeScreen
import be.lumen.tv.ui.overlays.AppMenuOverlay
import be.lumen.tv.ui.overlays.AppPickerOverlay
import be.lumen.tv.ui.overlays.AppearanceOverlay
import be.lumen.tv.ui.overlays.FolderOverlay
import be.lumen.tv.ui.overlays.RenameDialog
import be.lumen.tv.ui.remap.RemapScreen
import be.lumen.tv.ui.settings.QuickSettingsScreen

@Composable
fun LumenTvApp(vm: MainViewModel) {
    val screen by vm.screen.collectAsState()
    val message by vm.message.collectAsState()
    val pin by vm.pin.collectAsState()
    val appMenu by vm.appMenu.collectAsState()
    val folderId by vm.openFolder.collectAsState()
    val picker by vm.picker.collectAsState()
    val rename by vm.rename.collectAsState()
    val appearance by vm.appearance.collectAsState()
    val learning by vm.learning.collectAsState()
    val settings by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    // Retour : ferme d'abord une fenêtre superposée, puis revient à l'accueil ; sur l'accueil, ne fait rien.
    val hasOverlay = pin != null || appMenu != null || learning != null || folderId != null ||
        picker != null || rename != null || appearance != null
    BackHandler(enabled = screen != Screen.Home || hasOverlay) { vm.back() }

    // Taille du contenu : on agrandit ou réduit toute l'interface en changeant la densité.
    val density = LocalDensity.current
    val factor = settings.homeLayout.uiScale.factor
    CompositionLocalProvider(LocalDensity provides Density(density.density * factor, density.fontScale)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(vm)
                Screen.AllApps -> AllAppsScreen(vm, onBack = { vm.back() })
                is Screen.Assign -> AssignInputScreen(vm, initialInputId = s.inputId, onBack = { vm.back() })
                Screen.Decoration -> DecorationScreen(vm, onBack = { vm.back() })
                Screen.Settings -> QuickSettingsScreen(vm, onBack = { vm.back() })
                Screen.Remap -> RemapScreen(vm, onBack = { vm.back() })
                Screen.EditHome -> EditHomeScreen(vm, onBack = { vm.back() })
            }

            folderId?.let { id ->
                settings.homeLayout.folder(id)?.let { folder ->
                    val folderApps = folder.apps.mapNotNull { pkg ->
                        apps.firstOrNull { it.packageName == pkg && pkg !in settings.hiddenApps }
                    }
                    FolderOverlay(folder, folderApps, settings, vm)
                }
            }

            appearance?.let { app -> AppearanceOverlay(app, settings, vm) }

            appMenu?.let { state -> AppMenuOverlay(state, settings, vm) }

            picker?.let { target -> AppPickerOverlay(target, apps, settings, vm) }

            rename?.let { request ->
                RenameDialog(request, onSubmit = vm::submitRename, onCancel = vm::cancelRename)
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
}
