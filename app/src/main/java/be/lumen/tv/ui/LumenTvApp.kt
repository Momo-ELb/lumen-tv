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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import be.lumen.tv.ui.overlays.ProposalDialog
import be.lumen.tv.ui.overlays.SharedDialog
import be.lumen.tv.ui.phone.PhoneScreen
import be.lumen.tv.ui.phone.VideoPlayerScreen
import be.lumen.tv.ui.search.SearchScreen
import be.lumen.tv.ui.appearance.AppearanceScreen
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.ui.theme.LumenFonts
import androidx.tv.material3.LocalTextStyle
import be.lumen.tv.ui.overlays.RenameDialog
import be.lumen.tv.ui.overlays.FieldDialog
import be.lumen.tv.ui.overlays.WidgetDetail
import be.lumen.tv.ui.devices.DevicesScreen
import be.lumen.tv.ui.house.HouseScreen
import be.lumen.tv.ui.timer.TimerDoneOverlay
import be.lumen.tv.ui.timer.TimerScreen
import be.lumen.tv.ui.about.AboutScreen
import be.lumen.tv.ui.overlays.DisclosureDialog
import be.lumen.tv.ui.widgets.WidgetsScreen
import be.lumen.tv.ui.screensaver.InAppScreensaver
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
    val proposal by vm.proposal.collectAsState()
    val shared by vm.shared.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val imageColors by vm.imageColors.collectAsState()
    val field by vm.field.collectAsState()
    val fieldPhoneText by vm.fieldPhoneText.collectAsState()
    val upload by vm.upload.collectAsState()
    val screensaver by vm.screensaver.collectAsState()
    val widgetDetail by vm.widgetDetail.collectAsState()
    val disclosure by vm.disclosure.collectAsState()
    val widgetsData by vm.widgets.collectAsState()
    val context = LocalContext.current

    // Apparence (v0.6) : couleurs, focus, surfaces et style d'icônes lus par tous les écrans.
    LaunchedEffect(settings.appearance, imageColors) { LumenColors.apply(settings.appearance, imageColors) }
    val fontFamily = LumenFonts.of(settings.appearance.font)

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    // Retour : ferme d'abord une fenêtre superposée, puis revient à l'accueil ; sur l'accueil, ne fait rien.
    val hasOverlay = pin != null || appMenu != null || learning != null || folderId != null ||
        picker != null || rename != null || appearance != null || proposal != null || shared != null || field != null ||
        widgetDetail != null || settings.kidsTimer.finished || disclosure != null
    BackHandler(enabled = screen != Screen.Home || hasOverlay) { vm.back() }

    // Taille du contenu : on agrandit ou réduit toute l'interface en changeant la densité.
    val density = LocalDensity.current
    val factor = settings.homeLayout.uiScale.factor
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * factor, density.fontScale),
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = fontFamily ?: LocalTextStyle.current.fontFamily),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onPreviewKeyEvent { event ->
                    // Veille de Lumen : toute touche est avalée, la veille se ferme au relâchement.
                    if (!vm.screensaver.value) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyUp) vm.dismissScreensaver()
                    true
                },
        ) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(vm)
                Screen.AllApps -> AllAppsScreen(vm, onBack = { vm.back() })
                is Screen.Assign -> AssignInputScreen(vm, initialInputId = s.inputId, onBack = { vm.back() })
                Screen.Decoration -> DecorationScreen(vm, onBack = { vm.back() })
                Screen.Settings -> QuickSettingsScreen(vm, onBack = { vm.back() })
                Screen.Remap -> RemapScreen(vm, onBack = { vm.back() })
                Screen.EditHome -> EditHomeScreen(vm, onBack = { vm.back() })
                Screen.Search -> SearchScreen(vm, onBack = { vm.back() })
                Screen.Phone -> PhoneScreen(vm, onBack = { vm.back() })
                is Screen.Video -> VideoPlayerScreen(s.path, onDone = { vm.back() })
                Screen.Appearance -> AppearanceScreen(vm, onBack = { vm.back() })
                Screen.Widgets -> WidgetsScreen(vm, onBack = { vm.back() })
                Screen.House -> HouseScreen(vm, onBack = { vm.back() })
                Screen.Devices -> DevicesScreen(vm, onBack = { vm.back() })
                Screen.Timer -> TimerScreen(vm, onBack = { vm.back() })
                Screen.About -> AboutScreen(vm, onBack = { vm.back() })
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

            shared?.let { media ->
                SharedDialog(
                    media = media,
                    settings = settings,
                    inputs = inputs,
                    onWallpaper = vm::useSharedAsWallpaper,
                    onTile = vm::useSharedForTile,
                    onPlay = vm::playShared,
                    onKeep = vm::keepShared,
                )
            }

            proposal?.let { p ->
                ProposalDialog(p, settings, apps, onAccept = vm::acceptProposal, onRefuse = vm::refuseProposal)
            }

            widgetDetail?.let { kind -> WidgetDetail(vm, kind, widgetsData, settings) }

            field?.let { request -> FieldDialog(vm, request, upload, fieldPhoneText) }

            if (settings.kidsTimer.finished) TimerDoneOverlay(vm, settings.kidsTimer, canStandby = settings.braviaPsk.isNotBlank())

            disclosure?.let { DisclosureDialog(it, onAccept = vm::acceptDisclosure, onRefuse = vm::refuseDisclosure) }

            if (screensaver) InAppScreensaver(vm, settings)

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
