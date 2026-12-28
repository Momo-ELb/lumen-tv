package be.lumen.tv

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.NetworkKind
import be.lumen.tv.data.SystemStats
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.data.IconPack
import be.lumen.tv.data.IconPackInfo
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.ImageColors
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.model.Appearance
import be.lumen.tv.model.HomeScenario
import be.lumen.tv.model.SavedLook
import be.lumen.tv.model.suggestedDim
import be.lumen.tv.model.withScenario
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.data.upload.PhoneFeature
import be.lumen.tv.data.upload.PhoneHandler
import be.lumen.tv.data.upload.PhoneServer
import be.lumen.tv.model.ContentCard
import be.lumen.tv.model.ContentState
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.NowPlaying
import be.lumen.tv.model.PhoneProposal
import be.lumen.tv.model.ProposalStatus
import be.lumen.tv.model.SharedMedia
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DockConfig
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.RowArrangement
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.StatusCapsule
import be.lumen.tv.model.UiScale
import be.lumen.tv.model.UserCategory
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.model.BuiltInWallpaper
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.TvApp
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import be.lumen.tv.model.Weather
import be.lumen.tv.remap.KeyNames
import be.lumen.tv.remap.KeyRemapBridge
import be.lumen.tv.ui.AppMenuPage
import be.lumen.tv.ui.AppMenuState
import be.lumen.tv.ui.AppPickerTarget
import be.lumen.tv.ui.RenameRequest
import be.lumen.tv.ui.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** État de l'envoi de photos depuis le téléphone (serveur local). */
sealed class UploadState {
    object Stopped : UploadState()
    data class Ready(val url: String, val received: Int) : UploadState()
    data class Error(val message: String) : UploadState()
}

/** Écran de la TV qui a ouvert le serveur du téléphone : décide de ce que la page peut faire. */
enum class UploadTarget {
    /** Fonds d'écran (Décoration → Depuis mon téléphone) : photos. */
    WALLPAPER,

    /** Image d'une tuile de console (Assigner une entrée → Image de la tuile) : photos. */
    TILE,

    /** Recherche : texte tapé sur le téléphone. */
    SEARCH,

    /** « Depuis mon téléphone » : photos, vidéos, note sur l'accueil, proposition d'accueil. */
    HUB,
}

enum class PinMode { CREATE, CONFIRM, VERIFY }

/** Apprentissage d'une touche en cours (message d'erreur éventuel). */
data class LearningState(val message: String? = null)

/** Demande de code PIN affichée par-dessus l'écran courant. */
data class PinRequest(
    val title: String,
    val mode: PinMode,
    val firstEntry: String = "",
    val input: String = "",
    val error: String? = null,
    val onSuccess: () -> Unit,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    app: Application,
    private val settingsRepo: SettingsRepository,
    private val inputsRepo: InputsRepository,
    private val appsRepo: AppsRepository,
    private val wallpaperRepo: WallpaperRepository,
    private val weatherRepo: WeatherRepository,
    private val deviceStatus: DeviceStatusRepository,
    private val contentRepo: TvContentRepository,
    private val nowPlayingRepo: NowPlayingRepository,
    private val iconPacks: IconPackRepository,
    private val colorsRepo: WallpaperColorsRepository,
) : AndroidViewModel(app) {

    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val inputs: StateFlow<List<HdmiInput>> = inputsRepo.inputs

    private val _apps = MutableStateFlow<List<TvApp>>(emptyList())
    val apps: StateFlow<List<TvApp>> = _apps

    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen: StateFlow<Screen> = _screen

    private val _idle = MutableStateFlow(false)
    val idle: StateFlow<Boolean> = _idle

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private val _upload = MutableStateFlow<UploadState>(UploadState.Stopped)
    val upload: StateFlow<UploadState> = _upload
    private var uploadServer: PhoneServer? = null

    /** Incrémenté à chaque photo reçue ou supprimée, pour rafraîchir la grille. */
    private val _uploadedVersion = MutableStateFlow(0)
    val uploadedVersion: StateFlow<Int> = _uploadedVersion
    private var uploadTarget = UploadTarget.WALLPAPER

    /** Dernière image de tuile reçue du téléphone (le sélecteur la prend puis la consomme). */
    private val _receivedTileImage = MutableStateFlow<String?>(null)
    val receivedTileImage: StateFlow<String?> = _receivedTileImage
    private val _tileImagesVersion = MutableStateFlow(0)
    val tileImagesVersion: StateFlow<Int> = _tileImagesVersion

    private val _pin = MutableStateFlow<PinRequest?>(null)
    val pin: StateFlow<PinRequest?> = _pin

    private val _appMenu = MutableStateFlow<AppMenuState?>(null)
    val appMenu: StateFlow<AppMenuState?> = _appMenu

    private val _folder = MutableStateFlow<String?>(null)
    val openFolder: StateFlow<String?> = _folder

    private val _picker = MutableStateFlow<AppPickerTarget?>(null)
    val picker: StateFlow<AppPickerTarget?> = _picker

    private val _rename = MutableStateFlow<RenameRequest?>(null)
    val rename: StateFlow<RenameRequest?> = _rename

    private val _appearance = MutableStateFlow<TvApp?>(null)
    val appearance: StateFlow<TvApp?> = _appearance

    /** Plus de 30 s sans toucher la télécommande : le Dock peut s'estomper. */
    private val _resting = MutableStateFlow(false)
    val resting: StateFlow<Boolean> = _resting

    val network: StateFlow<NetworkKind> = deviceStatus.network

    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather
    private var weatherJob: Job? = null

    private val _learning = MutableStateFlow<LearningState?>(null)
    val learning: StateFlow<LearningState?> = _learning
    private var learningTimeout: Job? = null

    private val _remapSelected = MutableStateFlow<String?>(null)
    val remapSelected: StateFlow<String?> = _remapSelected

    private val _remapServiceEnabled = MutableStateFlow(false)
    val remapServiceEnabled: StateFlow<Boolean> = _remapServiceEnabled

    // ---- v0.5 : contenus des apps, lecture en cours, téléphone, partage, recherche ----------

    private val _content = MutableStateFlow(ContentState())
    val content: StateFlow<ContentState> = _content
    private var contentJob: Job? = null

    val nowPlaying: StateFlow<NowPlaying?> = nowPlayingRepo.state
    val notificationAccess: StateFlow<Boolean> = nowPlayingRepo.access

    private val _proposal = MutableStateFlow<PhoneProposal?>(null)
    val proposal: StateFlow<PhoneProposal?> = _proposal
    private val proposalStatuses = ConcurrentHashMap<String, ProposalStatus>()

    private val _shared = MutableStateFlow<SharedMedia?>(null)
    val shared: StateFlow<SharedMedia?> = _shared

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    /** Augmente à chaque vidéo reçue ou supprimée (relecture de la liste). */
    private val _videosVersion = MutableStateFlow(0)
    val videosVersion: StateFlow<Int> = _videosVersion

    // ---- v0.6 : apparence -------------------------------------------------------------------

    /** Couleurs du fond d'écran (option « Couleurs du fond » de l'apparence), null sinon. */
    private val _imageColors = MutableStateFlow<ImageColors?>(null)
    val imageColors: StateFlow<ImageColors?> = _imageColors

    @Volatile
    private var iconPack: IconPack? = null

    @Volatile
    private var iconPackName = ""

    private var lastInteraction = SystemClock.elapsedRealtime()

    val builtInWallpapers: List<BuiltInWallpaper> get() = wallpaperRepo.builtIn

    init {
        refreshApps()
        // État du service d'accessibilité du remappeur.
        viewModelScope.launch {
            KeyRemapBridge.connected.collect { refreshRemapStatus() }
        }
        // Recharger la liste des apps quand l'option "apps non TV" change.
        viewModelScope.launch {
            settings.map { it.showNonLeanback to it.appearance.iconPack }.distinctUntilChanged().collect { refreshApps() }
        }
        // Couleurs tirées du fond : relues à chaque nouveau fond quand l'option est active.
        viewModelScope.launch {
            settings.map { it.wallpaper to it.appearance.wallpaperColors }.distinctUntilChanged().collect { (wallpaper, on) ->
                _imageColors.value = if (on) {
                    runCatching { colorsRepo.colorsOf(wallpaperRepo.modelFor(wallpaper)) }.getOrNull()
                } else {
                    null
                }
            }
        }
        // Rotation du fond d'écran au démarrage.
        viewModelScope.launch {
            val s = settingsRepo.settings.first()
            applyRotation(s, startup = true)
        }
        // Protection OLED : atténuation après 2 minutes sans interaction.
        viewModelScope.launch {
            while (true) {
                delay(10_000)
                val idleFor = SystemClock.elapsedRealtime() - lastInteraction
                _idle.value = settings.value.oledProtection && idleFor > IDLE_DIM_MS
                _resting.value = idleFor > REST_MS
            }
        }
        // Contenus des apps (Reprendre, rangées) : au démarrage puis à chaque changement du TvProvider.
        refreshContent()
        viewModelScope.launch {
            contentRepo.changes().collect {
                delay(CONTENT_DEBOUNCE_MS)
                refreshContent()
            }
        }
        nowPlayingRepo.refresh()
        // Note du téléphone : effacée à son expiration.
        viewModelScope.launch {
            while (true) {
                val note = settings.value.homeNote
                if (note != null && !note.isActive(System.currentTimeMillis())) update { it.copy(homeNote = null) }
                delay(NOTE_CHECK_MS)
            }
        }
        // Météo : première lecture puis toutes les 30 minutes.
        viewModelScope.launch {
            settingsRepo.settings.first()
            while (true) {
                refreshWeather(force = false)
                delay(WEATHER_REFRESH_MS)
            }
        }
    }

    // ---- Navigation ----------------------------------------------------------------------

    /** En mode enfants (avec un code défini), tout écran autre que l'accueil demande le code. */
    fun navigate(screen: Screen) {
        val s = settings.value
        if (screen != Screen.Home && s.kidsMode && s.kidsPin.isNotBlank()) {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { _screen.value = screen }
        } else {
            _screen.value = screen
        }
    }

    fun back(): Boolean {
        if (_proposal.value != null) {
            refuseProposal()
            return true
        }
        if (_shared.value != null) {
            _shared.value = null
            return true
        }
        if (_learning.value != null) {
            stopLearning()
            return true
        }
        if (_pin.value != null) {
            cancelPin()
            return true
        }
        if (_rename.value != null) {
            cancelRename()
            return true
        }
        if (_picker.value != null) {
            closePicker()
            return true
        }
        if (_appearance.value != null) {
            closeAppearance()
            return true
        }
        _appMenu.value?.let { menu ->
            if (menu.page != AppMenuPage.MAIN) _appMenu.value = menu.copy(page = AppMenuPage.MAIN) else closeAppMenu()
            return true
        }
        if (_folder.value != null) {
            closeFolder()
            return true
        }
        if (_screen.value == Screen.Home) return false
        _screen.value = Screen.Home
        return true
    }

    val isHome: Boolean get() = _screen.value == Screen.Home
    val hasOverlay: Boolean
        get() = _pin.value != null || _appMenu.value != null || _learning.value != null || _folder.value != null ||
            _picker.value != null || _rename.value != null || _appearance.value != null ||
            _proposal.value != null || _shared.value != null

    /** Retour à l'accueil (bouton Home), en fermant les fenêtres superposées. */
    fun goHome() {
        if (_learning.value != null) return
        _pin.value = null
        _appMenu.value = null
        _folder.value = null
        _picker.value = null
        _rename.value = null
        _appearance.value = null
        _shared.value = null
        if (_proposal.value != null) refuseProposal()
        _screen.value = Screen.Home
    }

    /** Ouverture demandée par un intent (bouton Home, touche remappée). */
    fun openFromIntent(target: String?) {
        when (target) {
            null -> Unit
            MainActivity.OPEN_HOME -> goHome()
            MainActivity.OPEN_SETTINGS -> { goHome(); navigate(Screen.Settings) }
            MainActivity.OPEN_DECORATION -> { goHome(); navigate(Screen.Decoration) }
            MainActivity.OPEN_APPS -> { goHome(); navigate(Screen.AllApps) }
            MainActivity.OPEN_REMAP -> { goHome(); navigate(Screen.Remap) }
            MainActivity.OPEN_SEARCH -> { goHome(); navigate(Screen.Search) }
            MainActivity.OPEN_PHONE -> { goHome(); navigate(Screen.Phone) }
        }
    }

    // ---- Interaction / OLED -------------------------------------------------------------

    fun onUserInteraction() {
        lastInteraction = SystemClock.elapsedRealtime()
        if (_idle.value) _idle.value = false
        if (_resting.value) _resting.value = false
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun toast(text: String) {
        _message.value = text
    }

    // ---- Sources HDMI ------------------------------------------------------------------

    fun refreshAll() {
        inputsRepo.refresh()
        refreshApps()
        refreshRemapStatus()
        viewModelScope.launch { applyRotation(settings.value, startup = false) }
        refreshWeather(force = false)
        refreshContent()
        nowPlayingRepo.refresh()
    }

    /** Bascule sur une entrée HDMI ; une entrée verrouillée demande le code parental. */
    fun switchTo(input: HdmiInput) {
        val s = settings.value
        if (input.inputId in s.lockedInputs && s.kidsPin.isNotBlank()) {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { doSwitch(input) }
        } else {
            doSwitch(input)
        }
    }

    private fun doSwitch(input: HdmiInput) {
        if (inputsRepo.switchTo(input)) {
            update { it.copy(lastInput = input.inputId) }
        } else {
            toast(if (input.isDemo) str(R.string.toast_demo_input) else str(R.string.toast_switch_failed, input.portLabel))
        }
    }

    fun switchToPort(port: Int) {
        inputs.value.firstOrNull { it.portNumber == port }?.let { switchTo(it) }
    }

    fun assign(inputId: String, assignment: InputAssignment?) {
        viewModelScope.launch {
            settingsRepo.update { s ->
                val map = s.assignments.toMutableMap()
                if (assignment == null) map.remove(inputId) else map[inputId] = assignment
                s.copy(assignments = map)
            }
            cleanupTileImages()
        }
    }

    // ---- Images des tuiles -------------------------------------------------------------

    fun tileImages(): List<File> = wallpaperRepo.tileImages()

    fun consumeReceivedTileImage() {
        _receivedTileImage.value = null
    }

    /** Copie une image de la TV / clé USB pour une tuile ; onDone reçoit le chemin, ou null si illisible. */
    fun importTileImage(uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { wallpaperRepo.importTileImage(uri) }
            if (path == null) toast(str(R.string.toast_image_unreadable)) else _tileImagesVersion.value++
            onDone(path)
        }
    }

    // ---- Apps --------------------------------------------------------------------------

    fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            // Le PackageManager peut échouer pendant une mise à jour d'app ou à l'arrêt de Lumen : on garde
            // alors la liste précédente plutôt que de laisser l'exception remonter.
            val loaded = runCatching {
                val s = settings.value
                val packName = s.appearance.iconPack
                if (packName != iconPackName) {
                    iconPack = iconPacks.load(packName)
                    iconPackName = packName
                }
                iconPacks.apply(iconPack, appsRepo.load(s.showNonLeanback))
            }.onFailure { Log.w(TAG, "Liste des apps illisible", it) }.getOrNull() ?: return@launch
            _apps.value = loaded
        }
    }

    /** Ouvre une app ; une app verrouillée demande le code parental. */
    fun launchApp(app: TvApp) {
        val s = settings.value
        if (app.packageName in s.lockedApps && s.kidsPin.isNotBlank()) {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { doLaunch(app) }
        } else {
            doLaunch(app)
        }
    }

    fun launchPackage(packageName: String) {
        val app = _apps.value.firstOrNull { it.packageName == packageName }
        if (app != null) launchApp(app) else toast(str(R.string.toast_not_installed, packageName))
    }

    private fun doLaunch(app: TvApp) {
        if (appsRepo.launch(app)) {
            update { it.copy(lastApp = app.packageName) }
        } else {
            toast(str(R.string.toast_open_failed, app.label))
        }
    }

    fun openAppMenu(app: TvApp, container: HomeContainer? = null, categoryId: String? = null) {
        _appMenu.value = AppMenuState(app, container, categoryId)
    }

    fun showAppMenuPage(page: AppMenuPage) {
        _appMenu.value = _appMenu.value?.copy(page = page)
    }

    fun closeAppMenu() {
        _appMenu.value = null
    }

    fun openAppInfo(app: TvApp) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { toast(str(R.string.toast_app_info_unavailable)) }
    }

    fun uninstall(app: TvApp) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { toast(str(R.string.toast_uninstall_failed)) }
    }

    fun systemStats(): SystemStats = deviceStatus.systemStats()

    // ---- Accueil modulable : rangées, Dock, dossiers (v0.4) ------------------------------

    private fun updateLayout(block: (HomeLayout) -> HomeLayout) = update { it.copy(homeLayout = block(it.homeLayout)) }

    private fun newId(prefix: String): String = prefix + "_" + UUID.randomUUID().toString().take(8)

    fun addTo(container: HomeContainer, packageName: String) = updateLayout { it.add(container, HomeItem.App(packageName)) }

    fun removeFrom(container: HomeContainer, item: HomeItem) = updateLayout { it.remove(container, item) }

    fun moveIn(container: HomeContainer, item: HomeItem, delta: Int) = updateLayout { it.move(container, item, delta) }

    fun toggleBigTile(rowId: String, packageName: String) = updateLayout { it.toggleBig(rowId, packageName) }

    /** Crée une rangée d'apps et ouvre tout de suite le choix des apps. Renvoie son identifiant. */
    fun createAppsRow(): String {
        val id = newId("row")
        updateLayout { it.addRow(HomeRow(id, RowKind.APPS, title = str(R.string.edit_new_row_name))) }
        _picker.value = AppPickerTarget.Container(HomeContainer.Row(id))
        return id
    }

    /** « Ajouter à une rangée → Nouvelle rangée » : la rangée naît avec l'app, puis on la nomme. */
    fun newRowWith(app: TvApp) {
        val id = newId("row")
        updateLayout { it.addRow(HomeRow(id, RowKind.APPS, title = str(R.string.edit_new_row_name), items = listOf(HomeItem.App(app.packageName)))) }
        closeAppMenu()
        renameRow(id)
    }

    fun createWidgetsRow(): String {
        val id = newId("widgets")
        updateLayout { it.addRow(HomeRow(id, RowKind.WIDGETS, items = WidgetKind.entries.map { k -> HomeItem.Widget(k) })) }
        return id
    }

    fun deleteRow(id: String) = updateLayout { it.deleteRow(id) }

    fun moveRow(id: String, delta: Int) = updateLayout { it.moveRow(id, delta) }

    fun setArrangement(id: String, arrangement: RowArrangement) =
        updateLayout { it.updateRow(id) { r -> r.copy(arrangement = arrangement) } }

    fun setRowHiddenInKids(id: String, hidden: Boolean) =
        updateLayout { it.updateRow(id) { r -> r.copy(hideInKids = hidden) } }

    fun toggleWidget(rowId: String, kind: WidgetKind) = updateLayout { layout ->
        val item = HomeItem.Widget(kind)
        val row = layout.row(rowId) ?: return@updateLayout layout
        if (item in row.items) layout.remove(HomeContainer.Row(rowId), item) else layout.add(HomeContainer.Row(rowId), item)
    }

    fun renameRow(id: String) {
        val row = settings.value.homeLayout.row(id) ?: return
        _rename.value = RenameRequest(str(R.string.rename_row), row.title, allowReset = false) { name ->
            if (!name.isNullOrBlank()) updateLayout { it.updateRow(id) { r -> r.copy(title = name.trim()) } }
        }
    }

    fun setDock(block: (DockConfig) -> DockConfig) = updateLayout { it.copy(dock = block(it.dock)) }

    fun setUiScale(scale: UiScale) = updateLayout { it.copy(uiScale = scale) }

    fun setCapsule(block: (StatusCapsule) -> StatusCapsule) = updateLayout { it.copy(capsule = block(it.capsule)) }

    fun openFolder(id: String) {
        _folder.value = id
    }

    fun closeFolder() {
        _folder.value = null
    }

    /** Nouveau dossier qui prend la place de l'app, puis saisie de son nom. */
    fun newFolderWith(app: TvApp, container: HomeContainer?) {
        val id = newId("folder")
        val name = str(R.string.folder_default_name)
        updateLayout { layout ->
            val source = container ?: HomeContainer.Dock
            val cleaned = if (container is HomeContainer.Folder) layout.remove(container, HomeItem.App(app.packageName)) else layout
            cleaned.createFolder(id, name, source, app.packageName)
        }
        closeAppMenu()
        renameFolder(id)
    }

    /** Range l'app dans un dossier existant (et la retire de l'endroit d'où elle vient). */
    fun putInFolder(folderId: String, app: TvApp, container: HomeContainer?) {
        val item = HomeItem.App(app.packageName)
        updateLayout { layout ->
            val cleaned = if (container != null) layout.remove(container, item) else layout
            cleaned.add(HomeContainer.Folder(folderId), item)
        }
        closeAppMenu()
    }

    fun renameFolder(id: String) {
        val folder = settings.value.homeLayout.folder(id)
        _rename.value = RenameRequest(str(R.string.rename_folder), folder?.name ?: str(R.string.folder_default_name), allowReset = false) { name ->
            if (!name.isNullOrBlank()) updateLayout { it.updateFolder(id) { f -> f.copy(name = name.trim()) } }
        }
    }

    fun dissolveFolder(id: String) {
        updateLayout { it.dissolveFolder(id) }
        if (_folder.value == id) _folder.value = null
    }

    fun openPicker(target: AppPickerTarget) {
        _picker.value = target
    }

    fun closePicker() {
        _picker.value = null
    }

    /** Sélecteur d'apps : OK ajoute l'app à la cible, ou l'en retire si elle y est déjà. */
    fun togglePicked(target: AppPickerTarget, packageName: String) {
        when (target) {
            is AppPickerTarget.Container -> updateLayout { layout ->
                val item = HomeItem.App(packageName)
                if (layout.contains(target.container, packageName)) layout.remove(target.container, item) else layout.add(target.container, item)
            }
            is AppPickerTarget.Category -> update { s ->
                s.copy(userCategories = s.userCategories.map { c ->
                    if (c.id != target.id) c else if (packageName in c.apps) c.copy(apps = c.apps - packageName) else c.copy(apps = c.apps + packageName)
                })
            }
        }
    }

    // ---- Personnalisation, masquage et verrous des apps ----------------------------------

    private fun updateCustom(packageName: String, block: (AppCustom) -> AppCustom) = update { s ->
        val custom = block(s.custom(packageName))
        s.copy(appCustom = if (custom.isEmpty) s.appCustom - packageName else s.appCustom + (packageName to custom))
    }

    fun renameApp(app: TvApp) {
        val current = settings.value.custom(app.packageName).name.ifBlank { app.label }
        closeAppMenu()
        _rename.value = RenameRequest(str(R.string.rename_app), current, allowReset = true) { name ->
            val cleaned = name?.trim().orEmpty()
            updateCustom(app.packageName) { it.copy(name = if (cleaned == app.label) "" else cleaned) }
        }
    }

    fun submitRename(value: String?) {
        val request = _rename.value ?: return
        _rename.value = null
        request.onDone(value)
    }

    fun cancelRename() {
        _rename.value = null
    }

    fun openAppearance(app: TvApp) {
        closeAppMenu()
        _appearance.value = app
    }

    fun closeAppearance() {
        _appearance.value = null
    }

    fun saveAppearance(packageName: String, custom: AppCustom) {
        viewModelScope.launch {
            settingsRepo.update { s ->
                s.copy(appCustom = if (custom.isEmpty) s.appCustom - packageName else s.appCustom + (packageName to custom))
            }
            cleanupTileImages()
        }
        _appearance.value = null
    }

    private suspend fun cleanupTileImages() {
        val keep = settingsRepo.settings.first().usedTileImages
        withContext(Dispatchers.IO) { wallpaperRepo.cleanupTileImages(keep) }
    }

    fun toggleHidden(app: TvApp) {
        val hidden = app.packageName in settings.value.hiddenApps
        update { s -> s.copy(hiddenApps = if (hidden) s.hiddenApps - app.packageName else s.hiddenApps + app.packageName) }
        closeAppMenu()
        if (!hidden) toast(str(R.string.toast_hidden, settings.value.custom(app.packageName).name.ifBlank { app.label }))
    }

    /** Verrouiller ne demande que de créer un code s'il n'existe pas ; déverrouiller demande le code. */
    fun toggleAppLock(app: TvApp) {
        closeAppMenu()
        toggleLock(app.packageName in settings.value.lockedApps) { locked ->
            update { s -> s.copy(lockedApps = if (locked) s.lockedApps + app.packageName else s.lockedApps - app.packageName) }
        }
    }

    fun toggleInputLock(inputId: String) {
        toggleLock(inputId in settings.value.lockedInputs) { locked ->
            update { s -> s.copy(lockedInputs = if (locked) s.lockedInputs + inputId else s.lockedInputs - inputId) }
        }
    }

    private fun toggleLock(isLocked: Boolean, apply: (Boolean) -> Unit) {
        val pin = settings.value.kidsPin
        when {
            isLocked && pin.isNotBlank() -> askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { apply(false) }
            isLocked -> apply(false)
            pin.isBlank() -> askPin(str(R.string.pin_title_create), PinMode.CREATE) { apply(true) }
            else -> apply(true)
        }
    }

    // ---- Catégories perso de « Toutes les apps » -------------------------------------------

    fun createCategory() {
        _rename.value = RenameRequest(str(R.string.rename_category), "", allowReset = false) { name ->
            if (!name.isNullOrBlank()) {
                val id = newId("cat")
                update { s -> s.copy(userCategories = s.userCategories + UserCategory(id, name.trim())) }
                _picker.value = AppPickerTarget.Category(id)
            }
        }
    }

    fun renameCategory(id: String) {
        val category = settings.value.userCategories.firstOrNull { it.id == id } ?: return
        _rename.value = RenameRequest(str(R.string.rename_category), category.name, allowReset = false) { name ->
            if (!name.isNullOrBlank()) {
                update { s -> s.copy(userCategories = s.userCategories.map { if (it.id == id) it.copy(name = name.trim()) else it }) }
            }
        }
    }

    fun deleteCategory(id: String) = update { s -> s.copy(userCategories = s.userCategories.filterNot { it.id == id }) }

    fun removeFromCategory(id: String, packageName: String) {
        update { s -> s.copy(userCategories = s.userCategories.map { if (it.id == id) it.copy(apps = it.apps - packageName) else it }) }
        closeAppMenu()
    }

    // ---- Réglages ----------------------------------------------------------------------

    private fun update(block: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(block) }
    }

    fun setWallpaper(choice: WallpaperChoice) = update { it.copy(wallpaper = choice) }
    fun setDim(percent: Int) = update { it.copy(dimPercent = percent.coerceIn(0, 90)) }
    fun setBlur(enabled: Boolean) = update { it.copy(blur = enabled) }
    fun setRotation(rotation: WallpaperRotation) = update { it.copy(rotation = rotation) }
    fun setOledProtection(enabled: Boolean) = update { it.copy(oledProtection = enabled) }
    fun setShowNonLeanback(enabled: Boolean) = update { it.copy(showNonLeanback = enabled) }
    fun setAppBanners(enabled: Boolean) = update { it.copy(appBanners = enabled) }

    fun setWeatherCity(city: String) {
        update { it.copy(weatherCity = city.trim(), weatherLat = null, weatherLon = null, weatherLabel = "") }
        viewModelScope.launch {
            delay(300)
            refreshWeather(force = true)
        }
    }

    fun wallpaperModel(s: AppSettings): Any? = wallpaperRepo.modelFor(s.wallpaper)
    fun localImages(): List<Uri> = wallpaperRepo.localImages()
    fun uploadedPhotos(): List<File> = wallpaperRepo.uploadedPhotos()

    private suspend fun applyRotation(s: AppSettings, startup: Boolean) {
        val catalog = builtInWallpapers
        val current = s.wallpaper as? WallpaperChoice.BuiltIn ?: return
        if (catalog.isEmpty()) return
        val today = LocalDate.now().toString()
        val shouldAdvance = when (s.rotation) {
            WallpaperRotation.NEVER -> false
            WallpaperRotation.DAILY -> s.rotationLastDay != today
            WallpaperRotation.EACH_START -> startup
        }
        if (!shouldAdvance) return
        val currentIndex = catalog.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        val nextIndex = (currentIndex + 1) % catalog.size
        settingsRepo.update {
            it.copy(
                wallpaper = WallpaperChoice.BuiltIn(catalog[nextIndex].id),
                rotationLastDay = today,
                rotationIndex = nextIndex,
            )
        }
    }

    // ---- Mode enfants / code PIN -------------------------------------------------------

    /** Activer : crée un code s'il n'y en a pas. Désactiver : demande le code. */
    fun requestKidsMode(enabled: Boolean) {
        val s = settings.value
        if (enabled) {
            if (s.kidsPin.isBlank()) {
                askPin(str(R.string.pin_title_create), PinMode.CREATE) { update { it.copy(kidsMode = true) } }
            } else {
                update { it.copy(kidsMode = true) }
            }
        } else {
            if (s.kidsPin.isBlank()) {
                update { it.copy(kidsMode = false) }
            } else {
                askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { update { it.copy(kidsMode = false) } }
            }
        }
    }

    fun changePin() {
        if (settings.value.kidsPin.isBlank()) {
            askPin(str(R.string.pin_title_create), PinMode.CREATE) {}
        } else {
            askPin(str(R.string.pin_title_current), PinMode.VERIFY) {
                askPin(str(R.string.pin_title_new), PinMode.CREATE) {}
            }
        }
    }

    fun removePin() {
        askPin(str(R.string.pin_title_current), PinMode.VERIFY) { update { it.copy(kidsPin = "", kidsMode = false) } }
    }

    private fun askPin(title: String, mode: PinMode, onSuccess: () -> Unit) {
        _pin.value = PinRequest(title = title, mode = mode, onSuccess = onSuccess)
    }

    fun pinDigit(digit: Int) {
        val req = _pin.value ?: return
        if (req.input.length >= PIN_LENGTH) return
        val input = req.input + digit.toString()
        if (input.length < PIN_LENGTH) {
            _pin.value = req.copy(input = input, error = null)
            return
        }
        when (req.mode) {
            PinMode.CREATE -> _pin.value = req.copy(mode = PinMode.CONFIRM, title = str(R.string.pin_title_confirm), firstEntry = input, input = "", error = null)
            PinMode.CONFIRM -> if (input == req.firstEntry) {
                _pin.value = null
                update { it.copy(kidsPin = input) }
                req.onSuccess()
            } else {
                _pin.value = req.copy(mode = PinMode.CREATE, title = str(R.string.pin_title_create), firstEntry = "", input = "", error = str(R.string.pin_mismatch))
            }
            PinMode.VERIFY -> if (input == settings.value.kidsPin) {
                _pin.value = null
                req.onSuccess()
            } else {
                _pin.value = req.copy(input = "", error = str(R.string.pin_wrong))
            }
        }
    }

    fun pinBackspace() {
        val req = _pin.value ?: return
        _pin.value = req.copy(input = req.input.dropLast(1), error = null)
    }

    fun cancelPin() {
        _pin.value = null
    }

    // ---- Remappeur de touches ----------------------------------------------------------

    fun refreshRemapStatus() {
        _remapServiceEnabled.value = KeyRemapBridge.isServiceEnabled(getApplication())
    }

    fun selectMapping(id: String?) {
        _remapSelected.value = id
    }

    fun setRemapEnabled(enabled: Boolean) = update { it.copy(remapEnabled = enabled) }

    fun upsertMapping(mapping: KeyMapping) {
        update { s ->
            val list = s.keyMappings.toMutableList()
            val index = list.indexOfFirst { it.id == mapping.id }
            if (index >= 0) list[index] = mapping else list += mapping
            s.copy(keyMappings = list)
        }
    }

    fun deleteMapping(id: String) {
        update { s -> s.copy(keyMappings = s.keyMappings.filterNot { it.id == id }) }
        if (_remapSelected.value == id) _remapSelected.value = null
    }

    /** Préréglage le plus utile : le bouton Home de la télécommande ouvre Lumen TV. */
    fun applyHomePreset() {
        val mapping = KeyMapping(KeyEvent.KEYCODE_HOME, 0, short = KeyAction.LumenHome)
        upsertMapping(mapping)
        _remapSelected.value = mapping.id
        if (!_remapServiceEnabled.value) toast(str(R.string.toast_enable_remap))
    }

    fun startLearning() {
        if (!KeyRemapBridge.connected.value) {
            toast(str(R.string.toast_enable_remap_first))
            return
        }
        _learning.value = LearningState()
        KeyRemapBridge.learner = { event -> onLearned(event) }
        learningTimeout?.cancel()
        learningTimeout = viewModelScope.launch {
            delay(LEARN_TIMEOUT_MS)
            stopLearning()
        }
    }

    fun stopLearning() {
        KeyRemapBridge.learner = null
        learningTimeout?.cancel()
        _learning.value = null
    }

    private fun onLearned(event: KeyEvent) {
        val code = event.keyCode
        when {
            code == KeyEvent.KEYCODE_BACK -> stopLearning()
            KeyNames.isReserved(code) -> _learning.value = LearningState(str(R.string.toast_learn_reserved))
            else -> {
                stopLearning()
                val mapping = KeyMapping(code, event.scanCode)
                if (settings.value.keyMappings.none { it.id == mapping.id }) upsertMapping(mapping)
                _remapSelected.value = mapping.id
                toast(str(R.string.toast_learned, KeyNames.label(getApplication<Application>().resources, code, event.scanCode)))
            }
        }
    }

    override fun onCleared() {
        stopLearning()
        stopUploadServer()
        super.onCleared()
    }

    // ---- Météo -------------------------------------------------------------------------

    fun refreshWeather(force: Boolean) {
        val s = settings.value
        if (s.weatherCity.isBlank()) {
            _weather.value = null
            return
        }
        val cached = _weather.value
        if (!force && cached != null && System.currentTimeMillis() - cached.fetchedAt < WEATHER_REFRESH_MS) return
        if (weatherJob?.isActive == true) return
        weatherJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val repo = weatherRepo
                val lat = s.weatherLat
                val lon = s.weatherLon
                val place = if (lat != null && lon != null && s.weatherLabel.isNotBlank()) {
                    WeatherRepository.Place(lat, lon, s.weatherLabel)
                } else {
                    val found = repo.geocode(s.weatherCity) ?: return@launch
                    settingsRepo.update { it.copy(weatherLat = found.latitude, weatherLon = found.longitude, weatherLabel = found.label) }
                    found
                }
                _weather.value = repo.current(place)
            }
        }
    }

    // ---- Téléphone : serveur local (photos, vidéos, note, accueil, texte) ----------------

    /**
     * Démarre le serveur local du téléphone (écran ou onglet ouvert). [target] décide de ce que la page
     * propose et où vont les photos : fonds d'écran, images de tuile, recherche ou tout (« Depuis mon téléphone »).
     */
    fun startUploadServer(target: UploadTarget = UploadTarget.WALLPAPER) {
        if (uploadServer != null && uploadTarget == target) return
        stopUploadServer()
        uploadTarget = target
        val ip = PhoneServer.localIpv4()
        if (ip == null) {
            _upload.value = UploadState.Error(str(R.string.toast_no_network))
            return
        }
        val app = getApplication<Application>()
        val page = { app.assets.open("upload.html").bufferedReader().use { it.readText() } }
        val handler = PhoneBridge(target)
        for (port in PhoneServer.DEFAULT_PORT until PhoneServer.DEFAULT_PORT + 5) {
            val server = PhoneServer(port, page, handler)
            val started = runCatching { server.start(SERVER_SOCKET_TIMEOUT_MS, false) }.isSuccess
            if (started) {
                uploadServer = server
                val url = "http://$ip:${server.listeningPort}/?t=${server.token}"
                // Build debug uniquement : permet de récupérer le jeton avec « adb logcat -s LumenUpload » (plan de test).
                if (BuildConfig.DEBUG) Log.d("LumenUpload", "Serveur d'envoi prêt : $url")
                _upload.value = UploadState.Ready(url, 0)
                return
            }
        }
        _upload.value = UploadState.Error(str(R.string.toast_upload_failed))
    }

    fun stopUploadServer() {
        uploadServer?.stop()
        uploadServer = null
        if (_upload.value is UploadState.Ready) _upload.value = UploadState.Stopped
    }

    /** Ce que la TV fait des envois du téléphone (appelé sur un thread du serveur → repasse sur le principal). */
    private inner class PhoneBridge(private val target: UploadTarget) : PhoneHandler {
        private var received = 0

        override val features: Set<PhoneFeature> = when (target) {
            UploadTarget.WALLPAPER, UploadTarget.TILE -> setOf(PhoneFeature.PHOTOS)
            UploadTarget.SEARCH -> setOf(PhoneFeature.TEXT)
            UploadTarget.HUB -> setOf(PhoneFeature.PHOTOS, PhoneFeature.VIDEOS, PhoneFeature.NOTE, PhoneFeature.HOME)
        }

        override fun photoDir(): File = if (target == UploadTarget.TILE) wallpaperRepo.tileImagesDir else wallpaperRepo.uploadsDir

        override fun videoDir(): File = wallpaperRepo.videosDir

        override fun onFile(file: File, video: Boolean) {
            viewModelScope.launch {
                received++
                (_upload.value as? UploadState.Ready)?.let { _upload.value = it.copy(received = received) }
                when {
                    video -> _videosVersion.value++
                    target == UploadTarget.TILE -> {
                        _tileImagesVersion.value++
                        _receivedTileImage.value = file.absolutePath
                    }
                    else -> {
                        _uploadedVersion.value++
                        // Décoration : la première photo reçue devient le fond d'écran.
                        if (target == UploadTarget.WALLPAPER && received == 1) setWallpaper(WallpaperChoice.Uploaded(file.absolutePath))
                    }
                }
            }
        }

        override fun onText(text: String) {
            viewModelScope.launch { _searchQuery.value = text }
        }

        override fun onNote(text: String, author: String, hours: Int) {
            viewModelScope.launch { setHomeNote(text, author, hours) }
        }

        override fun onProposal(proposal: PhoneProposal) {
            viewModelScope.launch { receiveProposal(proposal) }
        }

        override fun proposalStatus(id: String): ProposalStatus = proposalStatuses[id] ?: ProposalStatus.UNKNOWN

        override fun homeState(): JSONObject = phoneHomeState()
    }

    /** Dock et apps visibles, pour l'onglet « Accueil » de la page du téléphone. */
    internal fun phoneHomeState(): JSONObject {
        val s = settings.value
        val res = getApplication<Application>().resources
        val visible = _apps.value.filter { it.packageName !in s.hiddenApps }
        val byPackage = visible.associateBy { it.packageName }
        val dock = JSONArray()
        s.homeLayout.dock.items.forEach { item ->
            val label = when (item) {
                is HomeItem.App -> byPackage[item.packageName]?.let { app -> s.custom(app.packageName).name.ifBlank { app.label } }
                is HomeItem.Folder -> s.homeLayout.folder(item.id)?.name?.ifBlank { res.getString(R.string.folder_default_name) }
                is HomeItem.Widget -> null
            }
            if (label != null) dock.put(JSONObject().put("key", item.serialize()).put("label", label))
        }
        val apps = JSONArray()
        visible.map { it.packageName to s.custom(it.packageName).name.ifBlank { it.label } }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, label) -> apps.put(JSONObject().put("pkg", pkg).put("label", label)) }
        return JSONObject().put("dock", dock).put("apps", apps)
    }

    fun deleteUploaded(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!wallpaperRepo.deleteUploaded(file)) return@launch
            if (settings.value.wallpaper == WallpaperChoice.Uploaded(file.absolutePath)) {
                settingsRepo.update { it.copy(wallpaper = AppSettings().wallpaper) }
            }
            _uploadedVersion.value++
            toast(str(R.string.toast_photo_deleted))
        }
    }

    // ---- Contenus des apps : Reprendre et rangées de contenu (v0.5) ------------------------

    fun refreshContent(force: Boolean = false) {
        if (!force && contentJob?.isActive == true) return
        contentJob?.cancel()
        contentJob = viewModelScope.launch { _content.value = contentRepo.load() }
    }

    /** Réponse à la demande de permission READ_TV_LISTINGS (fenêtre Android). */
    fun onTvListingsPermission(granted: Boolean) {
        refreshContent(force = true)
        if (!granted) toast(str(R.string.content_permission_denied, TvContentRepository.ADB_GRANT))
    }

    /** Ouvre un programme dans son app ; en mode enfants, seulement les apps autorisées ; app verrouillée = code. */
    fun openContent(card: ContentCard) {
        val s = settings.value
        if (s.kidsMode && card.packageName !in s.kidsAllowedApps) {
            toast(str(R.string.toast_kids_blocked))
            return
        }
        val run = {
            val intent = contentRepo.intentFor(card)
            val opened = intent != null && runCatching { getApplication<Application>().startActivity(intent) }.isSuccess
            if (opened) update { it.copy(lastApp = card.packageName) } else launchPackage(card.packageName)
        }
        if (card.packageName in s.lockedApps && s.kidsPin.isNotBlank()) {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { run() }
        } else {
            run()
        }
    }

    /** Ajoute la rangée « Reprendre » (sous les Sources) si elle n'existe plus. */
    fun addContinueRow() {
        updateLayout { layout ->
            if (layout.hasContinueRow) layout else layout.addRowBelowSources(HomeRow(newId("continue"), RowKind.CONTINUE))
        }
    }

    /** Ajoute une rangée de contenu d'une app (chaîne [channelKey]). */
    fun addChannelRow(channelKey: String): String {
        val id = newId("channel")
        updateLayout { layout ->
            if (layout.rows.any { it.kind == RowKind.CHANNEL && it.channel == channelKey }) layout
            else layout.addRow(HomeRow(id, RowKind.CHANNEL, channel = channelKey))
        }
        return id
    }

    // ---- Lecture en cours (v0.5) ----------------------------------------------------------

    fun mediaToggle() = nowPlayingRepo.togglePlay()
    fun mediaNext() = nowPlayingRepo.next()
    fun mediaPrevious() = nowPlayingRepo.previous()

    fun mediaOpen() {
        if (!nowPlayingRepo.open()) toast(str(R.string.now_playing_open_failed))
    }

    /** Ouvre le réglage Android de l'accès aux notifications ; s'il n'existe pas sur la TV, donne la commande ADB. */
    fun openNotificationAccess() {
        val app = getApplication<Application>()
        val intents = buildList {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        android.content.ComponentName(app, be.lumen.tv.media.LumenNotificationListener::class.java).flattenToString(),
                    ),
                )
            }
            add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val opened = intents.any { intent ->
            runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (!opened) toast(str(R.string.now_playing_access_adb, NowPlayingRepository.ADB_ALLOW))
    }

    // ---- Note sur l'accueil (v0.5) ---------------------------------------------------------

    fun setHomeNote(text: String, author: String, hours: Int) {
        val note = HomeNote.create(text, author, hours, System.currentTimeMillis()) ?: return
        update { it.copy(homeNote = note) }
        toast(if (note.author.isBlank()) str(R.string.note_received) else str(R.string.note_received_from, note.author))
    }

    fun clearHomeNote() {
        update { it.copy(homeNote = null) }
        toast(str(R.string.note_cleared))
    }

    // ---- Proposition d'accueil depuis le téléphone (v0.5) -------------------------------

    /** Proposition reçue du téléphone (aussi appelée par les tests d'écran). Une seule à la fois : la précédente est refusée. */
    internal fun receiveProposal(proposal: PhoneProposal) {
        _proposal.value?.let { proposalStatuses[it.id] = ProposalStatus.REFUSED }
        proposalStatuses[proposal.id] = ProposalStatus.PENDING
        _proposal.value = proposal
    }

    /** Applique la proposition ; en mode enfants avec code, le code parental est demandé. */
    fun acceptProposal() {
        val proposal = _proposal.value ?: return
        val apply = {
            val installed = _apps.value.map { it.packageName }.toSet()
            updateLayout { proposal.applyTo(it, newId("row"), installed) }
            proposalStatuses[proposal.id] = ProposalStatus.ACCEPTED
            _proposal.value = null
            toast(str(R.string.proposal_applied))
        }
        val s = settings.value
        if (s.kidsMode && s.kidsPin.isNotBlank()) askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { apply() } else apply()
    }

    fun refuseProposal() {
        val proposal = _proposal.value ?: return
        proposalStatuses[proposal.id] = ProposalStatus.REFUSED
        _proposal.value = null
    }

    // ---- Partage Android et vidéos (v0.5) -------------------------------------------------

    /** Image ou vidéo partagée par une app de la TV (déjà copiée par ShareReceiverActivity). */
    fun openShared(path: String, video: Boolean) {
        val file = File(path)
        val dir = if (video) wallpaperRepo.videosDir else wallpaperRepo.uploadsDir
        if (!file.isFile || file.parentFile?.canonicalPath != dir.canonicalPath) return
        goHome()
        if (video) _videosVersion.value++ else _uploadedVersion.value++
        _shared.value = SharedMedia(file.absolutePath, video)
    }

    fun useSharedAsWallpaper() {
        val media = _shared.value ?: return
        _shared.value = null
        setWallpaper(WallpaperChoice.Uploaded(media.path))
        toast(str(R.string.share_wallpaper_done))
    }

    /** Image partagée → image de la tuile d'une entrée déjà assignée. */
    fun useSharedForTile(inputId: String) {
        val media = _shared.value ?: return
        val assignment = settings.value.assignments[inputId] ?: return
        _shared.value = null
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { wallpaperRepo.copyToTileImages(media.path) }
            if (path == null) {
                toast(str(R.string.toast_image_unreadable))
            } else {
                _tileImagesVersion.value++
                assign(inputId, assignment.copy(imagePath = path))
                toast(str(R.string.share_tile_done))
            }
        }
    }

    fun keepShared() {
        val media = _shared.value ?: return
        _shared.value = null
        toast(str(if (media.video) R.string.share_kept_video else R.string.share_kept_photo))
    }

    fun playShared() {
        val media = _shared.value ?: return
        _shared.value = null
        navigate(Screen.Video(media.path))
    }

    fun videos(): List<File> = wallpaperRepo.videos()

    fun playVideo(file: File) = navigate(Screen.Video(file.absolutePath))

    fun deleteVideo(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (wallpaperRepo.deleteVideo(file)) {
                _videosVersion.value++
                toast(str(R.string.toast_video_deleted))
            }
        }
    }

    // ---- Apparence, looks et scénarios (v0.6) ---------------------------------------------

    fun setAppearance(block: (Appearance) -> Appearance) = update { it.copy(appearance = block(it.appearance)) }

    fun installedIconPacks(): List<IconPackInfo> = iconPacks.installedPacks()

    /** Enregistre l'apparence actuelle sous un nom (fenêtre de saisie). */
    fun saveLook() {
        val s = settings.value
        val suggested = str(R.string.look_default_name, s.savedLooks.size + 1)
        _rename.value = RenameRequest(str(R.string.look_save_title), suggested, allowReset = false) { name ->
            val clean = name?.trim().orEmpty()
            if (clean.isNotEmpty()) {
                update { st ->
                    val look = SavedLook(newId("look"), clean.take(PhoneProposal.MAX_TITLE), st.appearance)
                    st.copy(savedLooks = (st.savedLooks + look).takeLast(SavedLook.MAX_LOOKS))
                }
                toast(str(R.string.look_saved, clean))
            }
        }
    }

    fun applyLook(id: String) {
        val look = settings.value.savedLooks.firstOrNull { it.id == id } ?: return
        update { it.copy(appearance = look.appearance) }
        toast(str(R.string.look_applied, look.name))
    }

    fun renameLook(id: String) {
        val look = settings.value.savedLooks.firstOrNull { it.id == id } ?: return
        _rename.value = RenameRequest(str(R.string.look_rename_title), look.name, allowReset = false) { name ->
            val clean = name?.trim().orEmpty()
            if (clean.isNotEmpty()) update { st -> st.copy(savedLooks = st.savedLooks.map { if (it.id == id) it.copy(name = clean) else it }) }
        }
    }

    fun deleteLook(id: String) = update { st -> st.copy(savedLooks = st.savedLooks.filterNot { it.id == id }) }

    /** Applique un scénario d'accueil (en mode enfants avec code : code parental). */
    fun applyScenario(scenario: HomeScenario) {
        val apply = {
            update { st ->
                st.copy(
                    homeLayout = st.homeLayout.withScenario(scenario, ::newId),
                    dimPercent = scenario.suggestedDim(st.dimPercent),
                )
            }
            toast(str(R.string.scenario_applied, str(scenario.labelRes)))
        }
        val s = settings.value
        if (s.kidsMode && s.kidsPin.isNotBlank()) askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { apply() } else apply()
    }

    // ---- Recherche (v0.5) -------------------------------------------------------------------

    fun setSearchQuery(query: String) {
        _searchQuery.value = query.take(MAX_QUERY)
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val MAX_QUERY = 100
        const val CONTENT_DEBOUNCE_MS = 800L
        const val NOTE_CHECK_MS = 30_000L
        const val LEARN_TIMEOUT_MS = 15_000L
        const val PIN_LENGTH = 4
        const val IDLE_DIM_MS = 2 * 60 * 1000L
        const val REST_MS = 30 * 1000L
        const val WEATHER_REFRESH_MS = 30 * 60 * 1000L
        const val SERVER_SOCKET_TIMEOUT_MS = 30_000
    }
}
