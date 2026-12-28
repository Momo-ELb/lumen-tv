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
import be.lumen.tv.data.widgets.WidgetsRepository
import be.lumen.tv.model.GuestWifi
import be.lumen.tv.model.NamedUrl
import be.lumen.tv.model.WidgetSettings
import be.lumen.tv.model.WidgetSource
import be.lumen.tv.model.WidgetsState
import be.lumen.tv.model.sources
import be.lumen.tv.model.widgetKinds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import be.lumen.tv.data.LocalFolder
import be.lumen.tv.data.gallery.GalleryRepository
import be.lumen.tv.data.gallery.ImmichAlbum
import be.lumen.tv.data.gallery.PexelsException
import be.lumen.tv.data.gallery.PexelsPhoto
import be.lumen.tv.data.gallery.PexelsRepository
import be.lumen.tv.data.gallery.PexelsVideo
import be.lumen.tv.data.gallery.PhotoServerRepository
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.gallery.ServerException
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.ImmichConfig
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.WebDavConfig
import be.lumen.tv.ui.FieldRequest
import be.lumen.tv.ui.PexelsKind
import be.lumen.tv.ui.PexelsUiState
import be.lumen.tv.ui.ServerBrowseState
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
import be.lumen.tv.data.device.BraviaCommand
import be.lumen.tv.data.device.TvDevicesRepository
import be.lumen.tv.data.house.HouseRepository
import be.lumen.tv.family.KidsTimerAlarm
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.HaAction
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.WebhookButton
import be.lumen.tv.model.WebhookMethod
import be.lumen.tv.ui.BraviaStatus
import be.lumen.tv.ui.Disclosure
import be.lumen.tv.util.CrashReporting
import be.lumen.tv.ui.DevicesUiState
import be.lumen.tv.ui.HouseUiState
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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

    /** Saisie d'un champ (clé Pexels, serveur photo) : texte tapé sur le téléphone. */
    FIELD,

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
    private val gallery: GalleryRepository,
    private val pexelsRepo: PexelsRepository,
    private val photoServers: PhotoServerRepository,
    private val widgetsRepo: WidgetsRepository,
    private val houseRepo: HouseRepository,
    private val devicesRepo: TvDevicesRepository,
    private val timerAlarm: KidsTimerAlarm,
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

    // ---- v0.7 : fonds (Pexels, vidéo, album, mode Art) et écran de veille -----------------

    private val _albumImages = MutableStateFlow<List<GalleryImage>>(emptyList())

    /** Photos de l'album tournant (fond d'écran « Album » et écran de veille). */
    val albumImages: StateFlow<List<GalleryImage>> = _albumImages
    private var albumJob: Job? = null

    private val _screensaver = MutableStateFlow(false)

    /** Veille de Lumen affichée par-dessus l'accueil (délai, ou aperçu depuis Décoration). */
    val screensaver: StateFlow<Boolean> = _screensaver

    private val _pexels = MutableStateFlow(PexelsUiState())
    val pexels: StateFlow<PexelsUiState> = _pexels
    private var pexelsJob: Job? = null

    private val _serverBrowse = MutableStateFlow(ServerBrowseState())
    val serverBrowse: StateFlow<ServerBrowseState> = _serverBrowse
    private var serverJob: Job? = null

    // ---- v0.8 : widgets ---------------------------------------------------------------------

    private val _widgets = MutableStateFlow(WidgetsState())

    /** Météo des villes, agenda, actualités, taux et cryptos des widgets. */
    val widgets: StateFlow<WidgetsState> = _widgets
    private var widgetsJob: Job? = null

    private val _widgetDetail = MutableStateFlow<WidgetKind?>(null)

    /** Widget ouvert en grand (titres, agenda, taux, QR du Wi-Fi). */
    val widgetDetail: StateFlow<WidgetKind?> = _widgetDetail

    /** Internet joignable, pour le widget Réseau. */
    val internet: StateFlow<Boolean> = deviceStatus.internet

    private val _field = MutableStateFlow<FieldRequest?>(null)
    val field: StateFlow<FieldRequest?> = _field

    /** Dernier texte reçu du téléphone pour le champ en cours de saisie. */
    private val _fieldPhoneText = MutableStateFlow<String?>(null)
    val fieldPhoneText: StateFlow<String?> = _fieldPhoneText

    // ---- v0.9 : maison, appareils, famille ----------------------------------------------------

    private val _house = MutableStateFlow(HouseUiState())

    /** Entités Home Assistant (écran Maison, widget Maison). */
    val house: StateFlow<HouseUiState> = _house
    private var houseJob: Job? = null

    private val _devices = MutableStateFlow(DevicesUiState())

    /** Bluetooth, sorties audio, recopie d'écran et contrôle IP de la TV. */
    val devices: StateFlow<DevicesUiState> = _devices

    /** Lumen est au premier plan (éclairage d'ambiance) ; null tant que l'activité n'a pas encore été affichée. */
    private val foreground = MutableStateFlow<Boolean?>(null)
    private var timerJob: Job? = null

    private val _disclosure = MutableStateFlow<Disclosure?>(null)

    /** v1.0 : explication avant un réglage Android sensible (accessibilité, notifications). */
    val disclosure: StateFlow<Disclosure?> = _disclosure

    /** « C'est fini ! » : le minuteur enfant est arrivé à zéro. */
    val timerFinished: Boolean get() = settings.value.kidsTimer.finished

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
        // Widgets : relus quand leurs réglages ou les widgets de l'accueil changent, puis toutes les 30 minutes.
        viewModelScope.launch {
            settings.map { it.widgets to it.homeLayout.widgetKinds() }.distinctUntilChanged().collect {
                delay(WIDGETS_DEBOUNCE_MS)
                refreshWidgets(force = true)
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(WIDGETS_REFRESH_MS)
                refreshWidgets(force = false)
            }
        }
        // Album tournant : relu quand sa source ou l'accès aux serveurs changent.
        viewModelScope.launch {
            settings.map { it.album to it.servers }.distinctUntilChanged().collect { reloadAlbum() }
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
                val auto = settings.value.screensaver.autoMinutes
                if (auto > 0 && idleFor > auto * MINUTE_MS && isHome && !hasOverlay) _screensaver.value = true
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
        // Rapports de plantage : suivent l'option de « À propos et confidentialité ».
        viewModelScope.launch {
            settings.map { it.crashReports }.distinctUntilChanged().collect { CrashReporting.setEnabled(it) }
        }
        // Minuteur enfant : une attente jusqu'à la fin, relancée à chaque changement (et au démarrage).
        viewModelScope.launch {
            settings.map { it.kidsTimer }.distinctUntilChanged().collect { watchTimer(it) }
        }
        // Éclairage d'ambiance : couleur du fond quand Lumen est à l'écran, éteint (ou rendu) sinon.
        viewModelScope.launch {
            combine(settings.map { it.wallpaper to it.ambient }.distinctUntilChanged(), foreground) { a, fg -> Triple(a.first, a.second, fg) }
                .collect { (wallpaper, ambient, fg) -> if (fg != null) driveAmbient(wallpaper, ambient, fg) }
        }
        // Maison : relue quand le serveur change, puis toutes les 5 minutes si le widget Maison est sur l'accueil.
        viewModelScope.launch {
            settings.map { it.house.homeAssistant }.distinctUntilChanged().collect { config ->
                if (config.configured) {
                    refreshHouse()
                } else {
                    _house.value = HouseUiState()
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(HOUSE_REFRESH_MS)
                if (WidgetKind.HOUSE in settings.value.homeLayout.widgetKinds() || _screen.value == Screen.House) refreshHouse(quiet = true)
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
        if (s.kidsTimer.finished && screen != Screen.Home) return
        if (screen != Screen.Home && s.kidsMode && s.kidsPin.isNotBlank()) {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { _screen.value = screen }
        } else {
            _screen.value = screen
        }
    }

    fun back(): Boolean {
        if (_disclosure.value != null) {
            refuseDisclosure()
            return true
        }
        if (_pin.value == null && timerFinished) return true
        if (_field.value != null) {
            closeField()
            return true
        }
        if (_widgetDetail.value != null) {
            closeWidget()
            return true
        }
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
            _proposal.value != null || _shared.value != null || _field.value != null || _widgetDetail.value != null ||
            timerFinished || _disclosure.value != null

    /** Retour à l'accueil (bouton Home), en fermant les fenêtres superposées. */
    fun goHome() {
        _disclosure.value = null
        if (_learning.value != null) return
        _pin.value = null
        _appMenu.value = null
        _folder.value = null
        _picker.value = null
        _rename.value = null
        _appearance.value = null
        _shared.value = null
        if (_field.value != null) closeField()
        _widgetDetail.value = null
        if (_proposal.value != null) refuseProposal()
        _screensaver.value = false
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
            MainActivity.OPEN_TIMER_DONE -> {
                goHome()
                val t = settings.value.kidsTimer
                if (t.running && t.remainingMs(System.currentTimeMillis()) <= TIMER_GRACE_MS) finishTimer()
            }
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
        reloadAlbum()
    }

    /** Bascule sur une entrée HDMI ; une entrée verrouillée demande le code parental. */
    fun switchTo(input: HdmiInput) {
        val s = settings.value
        if (blockedByTimer()) return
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
        if (blockedByTimer()) return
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
        updateLayout { it.addRow(HomeRow(id, RowKind.WIDGETS, items = WidgetKind.DEFAULT_ROW.map { k -> HomeItem.Widget(k) })) }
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
            UploadTarget.SEARCH, UploadTarget.FIELD -> setOf(PhoneFeature.TEXT)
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
                        if (settings.value.album.source == AlbumSource.PHONE_PHOTOS) reloadAlbum()
                    }
                }
            }
        }

        override fun onText(text: String) {
            viewModelScope.launch {
                if (target == UploadTarget.FIELD) _fieldPhoneText.value = text else _searchQuery.value = text
            }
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
        if (blockedByTimer()) return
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

    // ---- Explications avant les réglages sensibles (v1.0, règles Google Play) ---------------

    /** Remappeur : explication, puis réglage Accessibilité d'Android si l'utilisateur accepte. */
    fun askAccessibility() {
        _disclosure.value = Disclosure.ACCESSIBILITY
    }

    /** Lecture en cours : explication, puis réglage de l'accès aux notifications. */
    fun askNotificationAccess() {
        _disclosure.value = Disclosure.NOTIFICATIONS
    }

    fun acceptDisclosure() {
        val kind = _disclosure.value ?: return
        _disclosure.value = null
        when (kind) {
            Disclosure.ACCESSIBILITY -> openAccessibilitySettings()
            Disclosure.NOTIFICATIONS -> openNotificationAccess()
        }
    }

    /** Refus respecté : rien n'est ouvert, le reste de Lumen marche sans. */
    fun refuseDisclosure() {
        if (_disclosure.value == null) return
        _disclosure.value = null
        toast(str(R.string.disclosure_refused))
    }

    private fun openAccessibilitySettings() {
        val opened = runCatching {
            getApplication<Application>().startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) toast(str(R.string.toast_settings_unavailable))
    }

    fun setCrashReports(enabled: Boolean) = update { it.copy(crashReports = enabled) }

    /** Ouvre le réglage Android de l'accès aux notifications ; s'il n'existe pas sur la TV, donne la commande ADB. */
    private fun openNotificationAccess() {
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
                if (settings.value.wallpaper == WallpaperChoice.Video(file.absolutePath)) {
                    settingsRepo.update { it.copy(wallpaper = AppSettings().wallpaper) }
                }
                _videosVersion.value++
                toast(str(R.string.toast_video_deleted))
            }
        }
    }

    // ---- Fonds v0.7 : source affichée, album, Pexels, serveurs, mode Art, veille ---------

    /** Ce que l'accueil et l'aperçu affichent en fond. */
    fun backdropSource(s: AppSettings, album: List<GalleryImage>): BackdropSource = gallery.wallpaperSource(s, album)

    /** Ce que montre la veille de Lumen (et le DreamService). */
    fun screensaverSource(s: AppSettings, album: List<GalleryImage>): BackdropSource = gallery.screensaverSource(s, album)

    fun reloadAlbum() {
        albumJob?.cancel()
        albumJob = viewModelScope.launch {
            val s = settings.value
            _albumImages.value = gallery.albumImages(s.album, s.servers)
        }
    }

    fun setAlbum(album: AlbumSettings) = update { it.copy(album = album) }

    fun useAlbumAsWallpaper() {
        setWallpaper(WallpaperChoice.Album)
        if (_albumImages.value.isEmpty()) toast(str(R.string.toast_album_empty))
    }

    fun localFolders(): List<LocalFolder> = wallpaperRepo.localFolders()

    fun setVideoWallpaper(file: File) = setWallpaper(WallpaperChoice.Video(file.absolutePath))

    fun setArt(art: ArtFrame) = update { it.copy(art = art) }

    fun setScreensaver(saver: ScreensaverSettings) = update { it.copy(screensaver = saver) }

    fun startScreensaver() {
        _screensaver.value = true
    }

    /**
     * Une touche pendant la veille : elle se ferme au relâchement ; l'appui et le relâchement sont avalés
     * (LumenTvApp.onPreviewKeyEvent, ou MainActivity si rien n'a le focus) et n'agissent pas sur l'accueil.
     */
    fun dismissScreensaver() {
        lastInteraction = SystemClock.elapsedRealtime()
        _screensaver.value = false
        _idle.value = false
    }

    fun openDreamSettings() {
        val intent = Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { toast(str(R.string.toast_dream_settings_unavailable)) }
    }

    // Saisie d'un champ (télécommande ou téléphone)

    fun editField(title: String, value: String, secret: Boolean = false, hint: String = "", onSave: (String) -> Unit) {
        _fieldPhoneText.value = null
        _field.value = FieldRequest(title, value, secret, hint, onSave)
    }

    fun saveField(value: String) {
        val request = _field.value ?: return
        closeField()
        request.onSave(value.trim())
    }

    fun closeField() {
        _field.value = null
        _fieldPhoneText.value = null
        if (uploadTarget == UploadTarget.FIELD) stopUploadServer()
    }

    // Pexels

    fun setPexelsKey(key: String) {
        update { it.copy(pexelsKey = key.trim()) }
        viewModelScope.launch {
            // L'état du ViewModel (lu par loadPexels), pas seulement le DataStore : sinon l'ancienne clé peut partir.
            settings.first { it.pexelsKey == key.trim() }
            if (key.isNotBlank()) pexelsSearch()
        }
    }

    fun editPexelsKey() = editField(
        title = str(R.string.pexels_key_title),
        value = settings.value.pexelsKey,
        secret = true,
        hint = str(R.string.pexels_key_hint),
        onSave = ::setPexelsKey,
    )

    /** Nouvelle recherche (réinitialise les résultats) ; sans clé, rien n'est demandé à Pexels. */
    fun pexelsSearch(
        query: String = _pexels.value.query,
        color: String? = _pexels.value.color,
        kind: PexelsKind = _pexels.value.kind,
    ) {
        pexelsJob?.cancel()
        _pexels.value = _pexels.value.copy(
            query = query.take(MAX_QUERY),
            color = color,
            kind = kind,
            photos = emptyList(),
            videos = emptyList(),
            page = 0,
            hasMore = false,
            loading = false,
            error = null,
        )
        if (settings.value.pexelsKey.isNotBlank()) loadPexels(1)
    }

    fun editPexelsQuery() = editField(
        title = str(R.string.pexels_search_title),
        value = _pexels.value.query,
        onSave = { pexelsSearch(query = it) },
    )

    fun pexelsMore() {
        val st = _pexels.value
        if (st.loading || !st.hasMore) return
        loadPexels(st.page + 1)
    }

    private fun loadPexels(page: Int) {
        val key = settings.value.pexelsKey
        val st = _pexels.value
        _pexels.value = st.copy(loading = true, error = null)
        pexelsJob = viewModelScope.launch {
            try {
                if (st.kind == PexelsKind.PHOTOS) {
                    val result = pexelsRepo.photos(key, st.query, st.color, page)
                    val now = _pexels.value
                    _pexels.value = now.copy(
                        photos = if (page == 1) result.items else now.photos + result.items,
                        page = page,
                        hasMore = result.hasMore,
                        remaining = result.remaining ?: now.remaining,
                        loading = false,
                    )
                } else {
                    val result = pexelsRepo.videos(key, st.query, page)
                    val now = _pexels.value
                    _pexels.value = now.copy(
                        videos = if (page == 1) result.items else now.videos + result.items,
                        page = page,
                        hasMore = result.hasMore,
                        remaining = result.remaining ?: now.remaining,
                        loading = false,
                    )
                }
            } catch (e: PexelsException) {
                _pexels.value = _pexels.value.copy(loading = false, error = e.error)
            }
        }
    }

    fun setPexelsPhoto(photo: PexelsPhoto) =
        setWallpaper(WallpaperChoice.Web(photo.full, pexelsCredit(photo.photographer), photo.page))

    /** Une vidéo Pexels devient le fond : téléchargée d'abord (lecture hors-ligne, pas de flux répété). */
    fun setPexelsVideo(video: PexelsVideo) {
        if (_pexels.value.downloading != null) return
        _pexels.value = _pexels.value.copy(downloading = 0f)
        viewModelScope.launch {
            try {
                val file = pexelsRepo.downloadVideo(video, wallpaperRepo.webVideosDir) { p ->
                    _pexels.value = _pexels.value.copy(downloading = p)
                }
                setWallpaper(WallpaperChoice.Video(file.absolutePath, pexelsCredit(video.author), video.page))
                withContext(Dispatchers.IO) { wallpaperRepo.cleanupWebVideos(file.absolutePath) }
                toast(str(R.string.toast_video_wallpaper))
            } catch (e: PexelsException) {
                Log.w(TAG, "Pexels video download failed", e)
                toast(str(R.string.toast_pexels_download_failed))
            } finally {
                _pexels.value = _pexels.value.copy(downloading = null)
            }
        }
    }

    private fun pexelsCredit(name: String) = if (name.isBlank()) PEXELS else "$name · $PEXELS"

    // Serveurs photo (Immich, WebDAV)

    fun setImmich(config: ImmichConfig) {
        update { it.copy(servers = it.servers.copy(immich = config)) }
        if (config.configured) loadImmichAlbums(config)
    }

    fun setWebDav(config: WebDavConfig) {
        update { it.copy(servers = it.servers.copy(webdav = config)) }
        if (config.configured) davOpen("", config)
    }

    fun editImmichUrl() = editField(str(R.string.immich_url), settings.value.servers.immich.url, hint = str(R.string.immich_url_hint)) {
        setImmich(settings.value.servers.immich.copy(url = it))
    }

    fun editImmichKey() = editField(str(R.string.immich_key), settings.value.servers.immich.apiKey, secret = true, hint = str(R.string.immich_key_hint)) {
        setImmich(settings.value.servers.immich.copy(apiKey = it))
    }

    fun editDavUrl() = editField(str(R.string.dav_url), settings.value.servers.webdav.url, hint = str(R.string.dav_url_hint)) {
        setWebDav(settings.value.servers.webdav.copy(url = it))
    }

    fun editDavUser() = editField(str(R.string.dav_user), settings.value.servers.webdav.user) {
        setWebDav(settings.value.servers.webdav.copy(user = it))
    }

    fun editDavPassword() = editField(str(R.string.dav_password), settings.value.servers.webdav.password, secret = true) {
        setWebDav(settings.value.servers.webdav.copy(password = it))
    }

    fun loadImmichAlbums(config: ImmichConfig = settings.value.servers.immich) {
        browse { _serverBrowse.value.copy(immichAlbums = photoServers.immichAlbums(config), dav = null) }
    }

    fun davOpen(path: String, config: WebDavConfig = settings.value.servers.webdav) {
        browse { _serverBrowse.value.copy(dav = photoServers.davList(config, path), immichAlbums = emptyList()) }
    }

    private fun browse(block: suspend () -> ServerBrowseState) {
        serverJob?.cancel()
        _serverBrowse.value = _serverBrowse.value.copy(loading = true, error = null)
        serverJob = viewModelScope.launch {
            _serverBrowse.value = try {
                block().copy(loading = false, error = null)
            } catch (e: ServerException) {
                _serverBrowse.value.copy(loading = false, error = e.error)
            }
        }
    }

    fun chooseImmichAlbum(album: ImmichAlbum) =
        setAlbum(settings.value.album.copy(source = AlbumSource.IMMICH, folder = album.id, folderLabel = album.name))

    fun chooseDavFolder(path: String) =
        setAlbum(settings.value.album.copy(source = AlbumSource.WEBDAV, folder = path, folderLabel = path.substringAfterLast('/')))

    fun chooseTvFolder(folder: LocalFolder) =
        setAlbum(settings.value.album.copy(source = AlbumSource.TV_FOLDER, folder = folder.id, folderLabel = folder.name))

    // ---- Widgets v0.8 : données, réglages, fenêtre de détail ----------------------------------

    /**
     * Relit les sources des widgets présents sur l'accueil (ou toutes, écran Widgets ouvert). Sans [force], rien
     * n'est relu avant 25 minutes. Chaque source échoue seule : les autres gardent leurs données.
     */
    fun refreshWidgets(force: Boolean = false) {
        val s = settings.value
        val kinds = s.homeLayout.widgetKinds()
        val wanted = if (_screen.value == Screen.Widgets) WidgetSource.entries.toSet() else kinds.flatMap { it.sources() }.toSet()
        if (wanted.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - _widgets.value.updatedAt < WIDGETS_MIN_AGE_MS) return
        widgetsJob?.cancel()
        _widgets.value = _widgets.value.copy(loading = true)
        widgetsJob = viewModelScope.launch {
            val w = s.widgets
            val failed: MutableSet<WidgetSource> = ConcurrentHashMap.newKeySet()
            suspend fun <T> read(source: WidgetSource, block: suspend () -> T): T? =
                if (source !in wanted) null else runCatching { block() }.onFailure { failed += source }.getOrNull()
            coroutineScope {
                val cities = async { read(WidgetSource.CITIES) { cityWeather(w.cities) } }
                val events = async { read(WidgetSource.AGENDA) { widgetsRepo.agenda(w.calendars, LocalDate.now().atStartOfDay()) } }
                val news = async { read(WidgetSource.NEWS) { widgetsRepo.news(w.feeds) } }
                val rates = async { read(WidgetSource.RATES) { widgetsRepo.rates(w.currencies) } }
                val cryptos = async { read(WidgetSource.CRYPTO) { widgetsRepo.cryptos(w.cryptos) } }
                val old = _widgets.value
                _widgets.value = WidgetsState(
                    cities = cities.await() ?: old.cities.takeIf { WidgetSource.CITIES in failed }.orEmpty(),
                    events = events.await() ?: old.events.takeIf { WidgetSource.AGENDA in failed }.orEmpty(),
                    news = news.await() ?: old.news.takeIf { WidgetSource.NEWS in failed }.orEmpty(),
                    rates = rates.await()?.second ?: old.rates.takeIf { WidgetSource.RATES in failed }.orEmpty(),
                    ratesDate = rates.await()?.first ?: old.ratesDate,
                    cryptos = cryptos.await() ?: old.cryptos.takeIf { WidgetSource.CRYPTO in failed }.orEmpty(),
                    failed = failed.toSet(),
                    loading = false,
                    updatedAt = System.currentTimeMillis(),
                )
            }
        }
    }

    /** Météo de chaque ville (une ville introuvable est sautée). */
    private suspend fun cityWeather(cities: List<String>): List<Weather> = withContext(Dispatchers.IO) {
        cities.filter { it.isNotBlank() }.mapNotNull { city ->
            runCatching { weatherRepo.geocode(city)?.let { weatherRepo.current(it) } }.getOrNull()
        }
    }

    /** Ouvre un article dans le navigateur de la TV, s'il y en a un. */
    fun openLink(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { toast(str(R.string.toast_no_browser)) }
    }

    fun openWidget(kind: WidgetKind) {
        when (kind) {
            WidgetKind.TIMER -> navigate(Screen.Timer)
            WidgetKind.HOUSE -> {
                _widgetDetail.value = kind
                refreshHouse(quiet = true)
            }
            else -> _widgetDetail.value = kind
        }
    }

    fun closeWidget() {
        _widgetDetail.value = null
    }

    private fun updateWidgets(block: (WidgetSettings) -> WidgetSettings) = update { it.copy(widgets = block(it.widgets)) }

    fun editCity(index: Int) {
        val cities = settings.value.widgets.cities
        editField(str(R.string.widgets_city_n, index + 1), cities.getOrNull(index).orEmpty(), hint = str(R.string.widgets_city_hint)) { name ->
            updateWidgets { w ->
                val list = w.cities.toMutableList()
                when {
                    name.isBlank() && index < list.size -> list.removeAt(index)
                    name.isBlank() -> Unit
                    index < list.size -> list[index] = name
                    else -> list += name
                }
                w.copy(cities = list.take(WidgetSettings.MAX_CITIES))
            }
        }
    }

    fun addCalendar() = editField(str(R.string.widgets_calendar_add), "", hint = str(R.string.widgets_calendar_hint)) { url ->
        if (url.isNotBlank()) {
            updateWidgets { w ->
                if (w.calendars.any { it.url == url }) w else w.copy(calendars = (w.calendars + NamedUrl("", url)).take(WidgetSettings.MAX_CALENDARS))
            }
        }
    }

    fun removeCalendar(url: String) = updateWidgets { w -> w.copy(calendars = w.calendars.filterNot { it.url == url }) }

    fun toggleFeed(feed: NamedUrl) = updateWidgets { w ->
        when {
            w.feeds.any { it.url == feed.url } -> w.copy(feeds = w.feeds.filterNot { it.url == feed.url })
            w.feeds.size >= WidgetSettings.MAX_FEEDS -> w
            else -> w.copy(feeds = w.feeds + feed)
        }
    }

    fun addFeed() = editField(str(R.string.widgets_feed_add), "", hint = str(R.string.widgets_feed_hint)) { url ->
        if (url.isBlank()) return@editField
        if (settings.value.widgets.feeds.size >= WidgetSettings.MAX_FEEDS) {
            toast(str(R.string.toast_feeds_full, WidgetSettings.MAX_FEEDS))
            return@editField
        }
        toggleFeed(NamedUrl(WidgetsRepository.hostOf(url), url))
    }

    fun toggleCurrency(code: String) = updateWidgets { w ->
        w.copy(currencies = if (code in w.currencies) w.currencies - code else w.currencies + code)
    }

    fun toggleCrypto(id: String) = updateWidgets { w ->
        w.copy(cryptos = if (id in w.cryptos) w.cryptos - id else w.cryptos + id)
    }

    fun setWifi(wifi: GuestWifi) = updateWidgets { it.copy(wifi = wifi) }

    fun editWifiSsid() = editField(str(R.string.wifi_ssid), settings.value.widgets.wifi.ssid) { ssid ->
        setWifi(settings.value.widgets.wifi.copy(ssid = ssid))
    }

    fun editWifiPassword() = editField(str(R.string.wifi_password), settings.value.widgets.wifi.password, secret = true) { pass ->
        setWifi(settings.value.widgets.wifi.copy(password = pass))
    }

    // ---- Code parental pour les actions protégées (v0.9) -----------------------------------

    /** Code parental puis [action] ; sans code défini, il faut d'abord en créer un. */
    private fun withParentalPin(action: () -> Unit) {
        if (settings.value.kidsPin.isBlank()) {
            askPin(str(R.string.pin_title_create), PinMode.CREATE) { action() }
        } else {
            askPin(str(R.string.pin_title_parental), PinMode.VERIFY) { action() }
        }
    }

    // ---- Maison : Home Assistant et webhooks (v0.9) ----------------------------------------

    private fun updateHouse(block: (HouseSettings) -> HouseSettings) = update { it.copy(house = block(it.house)) }

    /** Relit les entités ; [quiet] garde la liste affichée pendant la lecture (rafraîchissement de fond). */
    fun refreshHouse(quiet: Boolean = false) {
        val config = settings.value.house.homeAssistant
        if (!config.configured) {
            _house.value = HouseUiState()
            return
        }
        houseJob?.cancel()
        if (!quiet) _house.value = _house.value.copy(loading = true, error = null)
        houseJob = viewModelScope.launch {
            _house.value = try {
                HouseUiState(entities = houseRepo.entities(config), loadedAt = System.currentTimeMillis())
            } catch (e: ServerException) {
                _house.value.copy(loading = false, error = e.error)
            }
        }
    }

    /** OK sur une entité : son action (allumer / éteindre, lancer, ouvrir…) ; code parental si elle est à risque. */
    fun runEntity(entity: HaEntity) {
        if (entity.action == HaAction.NONE) {
            toast(str(R.string.house_read_only, entity.name))
            return
        }
        val s = settings.value
        if (entity.risky || (s.kidsMode && s.kidsPin.isNotBlank())) withParentalPin { doRunEntity(entity) } else doRunEntity(entity)
    }

    private fun doRunEntity(entity: HaEntity) {
        val config = settings.value.house.homeAssistant
        _house.value = _house.value.copy(busy = entity.id)
        viewModelScope.launch {
            try {
                houseRepo.run(config, entity)
                // Les capteurs mettent un instant à changer : on relit l'état juste après.
                delay(HOUSE_RECHECK_MS)
                _house.value = _house.value.copy(busy = null)
                refreshHouse(quiet = true)
            } catch (e: ServerException) {
                _house.value = _house.value.copy(busy = null)
                toast(str(R.string.house_command_failed, entity.name))
            }
        }
    }

    fun toggleHouseFavorite(entity: HaEntity) {
        val favorites = settings.value.house.favorites
        if (entity.id !in favorites && favorites.size >= HouseSettings.MAX_FAVORITES) {
            toast(str(R.string.house_favorites_full, HouseSettings.MAX_FAVORITES))
            return
        }
        updateHouse { h -> h.copy(favorites = if (entity.id in h.favorites) h.favorites - entity.id else (h.favorites + entity.id).take(HouseSettings.MAX_FAVORITES)) }
    }

    fun editHaUrl() = editField(str(R.string.house_ha_url), settings.value.house.homeAssistant.url, hint = str(R.string.house_ha_url_hint)) { url ->
        updateHouse { it.copy(homeAssistant = it.homeAssistant.copy(url = url.trim())) }
    }

    fun editHaToken() = editField(str(R.string.house_ha_token), settings.value.house.homeAssistant.token, secret = true, hint = str(R.string.house_ha_token_hint)) { token ->
        updateHouse { it.copy(homeAssistant = it.homeAssistant.copy(token = token.trim())) }
    }

    fun addWebhook() = editField(str(R.string.webhook_add), "", hint = str(R.string.webhook_url_hint)) { url ->
        val clean = url.trim()
        if (clean.isBlank()) return@editField
        if (settings.value.house.webhooks.size >= HouseSettings.MAX_WEBHOOKS) {
            toast(str(R.string.webhook_full, HouseSettings.MAX_WEBHOOKS))
            return@editField
        }
        val name = HouseRepository.httpUrl(clean).substringAfter("://").substringBefore('/').substringBefore(':')
        updateHouse { h -> h.copy(webhooks = (h.webhooks + WebhookButton(newId("hook"), name, clean)).take(HouseSettings.MAX_WEBHOOKS)) }
    }

    private fun updateWebhook(id: String, block: (WebhookButton) -> WebhookButton) =
        updateHouse { h -> h.copy(webhooks = h.webhooks.map { if (it.id == id) block(it) else it }) }

    fun renameWebhook(id: String) {
        val hook = settings.value.house.webhooks.firstOrNull { it.id == id } ?: return
        editField(str(R.string.webhook_name), hook.name) { name -> if (name.isNotBlank()) updateWebhook(id) { it.copy(name = name.trim()) } }
    }

    fun editWebhookUrl(id: String) {
        val hook = settings.value.house.webhooks.firstOrNull { it.id == id } ?: return
        editField(str(R.string.webhook_url), hook.url, hint = str(R.string.webhook_url_hint)) { url -> if (url.isNotBlank()) updateWebhook(id) { it.copy(url = url.trim()) } }
    }

    fun editWebhookBody(id: String) {
        val hook = settings.value.house.webhooks.firstOrNull { it.id == id } ?: return
        editField(str(R.string.webhook_body), hook.body, hint = str(R.string.webhook_body_hint)) { body -> updateWebhook(id) { it.copy(body = body.trim()) } }
    }

    fun toggleWebhookMethod(id: String) = updateWebhook(id) {
        it.copy(method = if (it.method == WebhookMethod.POST) WebhookMethod.GET else WebhookMethod.POST)
    }

    /** Retirer la protection d'un webhook demande le code parental (sinon un enfant pourrait l'enlever). */
    fun toggleWebhookProtected(id: String) {
        val hook = settings.value.house.webhooks.firstOrNull { it.id == id } ?: return
        if (hook.protected) withParentalPin { updateWebhook(id) { it.copy(protected = false) } } else updateWebhook(id) { it.copy(protected = true) }
    }

    fun removeWebhook(id: String) = updateHouse { h -> h.copy(webhooks = h.webhooks.filterNot { it.id == id }) }

    fun fireWebhook(id: String) {
        val hook = settings.value.house.webhooks.firstOrNull { it.id == id } ?: return
        val s = settings.value
        val run = {
            viewModelScope.launch {
                try {
                    houseRepo.fire(hook)
                    toast(str(R.string.webhook_sent, hook.name))
                } catch (e: ServerException) {
                    toast(str(R.string.webhook_failed, hook.name))
                }
            }
            Unit
        }
        if (hook.protected || (s.kidsMode && s.kidsPin.isNotBlank())) withParentalPin(run) else run()
    }

    // ---- Éclairage d'ambiance : WLED / Hyperion (v0.9) -------------------------------------

    private fun updateAmbient(block: (AmbientSettings) -> AmbientSettings) = update { it.copy(ambient = block(it.ambient)) }

    /** Appelé par MainActivity (onResume / onPause). */
    fun setForeground(visible: Boolean) {
        foreground.value = visible
    }

    private suspend fun driveAmbient(wallpaper: WallpaperChoice, ambient: AmbientSettings, visible: Boolean) {
        if (!ambient.active) return
        runCatching {
            when {
                visible -> houseRepo.ambientColor(ambient, ambientColorOf(wallpaper))
                ambient.offWhenLeaving -> houseRepo.ambientOff(ambient)
            }
        }.onFailure { Log.w(TAG, "Éclairage d'ambiance injoignable", it) }
    }

    /** Couleur vive du fond (palette) ; lumière chaude si le fond n'est pas une image (vidéo, album, aucun). */
    private suspend fun ambientColorOf(wallpaper: WallpaperChoice): Int {
        val model = wallpaperRepo.modelFor(wallpaper) ?: return DEFAULT_AMBIENT
        val accent = runCatching { colorsRepo.colorsOf(model)?.accent }.getOrNull() ?: return DEFAULT_AMBIENT
        return accent and 0xFFFFFF
    }

    fun setAmbientProvider(provider: AmbientProvider) = updateAmbient { it.copy(provider = provider) }

    fun editAmbientUrl() = editField(str(R.string.ambient_url), settings.value.ambient.url, hint = str(R.string.ambient_url_hint)) { url ->
        updateAmbient { it.copy(url = url.trim()) }
    }

    fun editAmbientToken() = editField(str(R.string.ambient_token), settings.value.ambient.token, secret = true) { token ->
        updateAmbient { it.copy(token = token.trim()) }
    }

    fun setAmbientBrightness(percent: Int) = updateAmbient { it.copy(brightness = percent.coerceIn(10, 100)) }

    fun setAmbientOffWhenLeaving(enabled: Boolean) = updateAmbient { it.copy(offWhenLeaving = enabled) }

    /** Envoie tout de suite la couleur du fond, pour vérifier l'adresse. */
    fun testAmbient() {
        val s = settings.value
        if (!s.ambient.active) {
            toast(str(R.string.ambient_not_set))
            return
        }
        viewModelScope.launch {
            try {
                houseRepo.ambientColor(s.ambient, ambientColorOf(s.wallpaper))
                toast(str(R.string.ambient_test_ok))
            } catch (e: ServerException) {
                toast(str(if (e.error == ServerError.AUTH) R.string.ambient_test_auth else R.string.ambient_test_failed))
            }
        }
    }

    // ---- TV et appareils (v0.9) --------------------------------------------------------------

    fun refreshDevices() {
        viewModelScope.launch {
            val apps = _apps.value
            val self = getApplication<Application>().packageName
            val bluetooth = withContext(Dispatchers.IO) { runCatching { devicesRepo.bluetoothDevices() }.getOrDefault(emptyList()) }
            val outputs = withContext(Dispatchers.IO) { runCatching { devicesRepo.audioOutputs() }.getOrDefault(emptyList()) }
            val current = withContext(Dispatchers.IO) { runCatching { devicesRepo.currentAudioOutput() }.getOrNull() }
            // update : le test de la TV peut finir pendant la lecture, son résultat ne doit pas être écrasé.
            _devices.update {
                it.copy(
                    bluetooth = bluetooth,
                    bluetoothAllowed = devicesRepo.bluetoothAllowed(),
                    outputs = outputs,
                    currentOutput = current,
                    mirroring = TvDevicesRepository.mirroringApps(apps, self),
                )
            }
        }
    }

    fun editBraviaPsk() = editField(str(R.string.bravia_psk), settings.value.braviaPsk, secret = true, hint = str(R.string.bravia_psk_hint)) { psk ->
        val key = psk.trim()
        update { it.copy(braviaPsk = key) }
        _devices.update { it.copy(bravia = BraviaStatus.UNKNOWN, braviaModel = "") }
        if (key.isNotBlank()) testBravia(key)
    }

    fun testBravia(psk: String = settings.value.braviaPsk) {
        if (psk.isBlank()) {
            toast(str(R.string.bravia_not_set))
            return
        }
        _devices.update { it.copy(bravia = BraviaStatus.TESTING) }
        viewModelScope.launch {
            val (status, model) = try {
                BraviaStatus.OK to TvDevicesRepository.modelOf(devicesRepo.bravia(psk, BraviaCommand.SYSTEM_INFO))
            } catch (e: ServerException) {
                (if (e.error == ServerError.AUTH) BraviaStatus.AUTH else BraviaStatus.UNREACHABLE) to ""
            }
            _devices.update { it.copy(bravia = status, braviaModel = model) }
        }
    }

    /** Veille de la TV (et des appareils HDMI-CEC avec Bravia Sync), ou écran éteint en gardant le son. */
    fun tvCommand(command: BraviaCommand) {
        val psk = settings.value.braviaPsk
        if (psk.isBlank()) {
            toast(str(R.string.bravia_not_set))
            return
        }
        viewModelScope.launch {
            try {
                devicesRepo.bravia(psk, command)
            } catch (e: ServerException) {
                toast(str(if (e.error == ServerError.AUTH) R.string.bravia_auth_failed else R.string.bravia_unreachable))
            }
        }
    }

    fun openBluetoothSettings() = openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun openSoundSettings() = openSystemSettings(Settings.ACTION_SOUND_SETTINGS)

    private fun openSystemSettings(action: String) {
        if (settings.value.kidsMode) {
            toast(str(R.string.toast_kids_blocked))
            return
        }
        val opened = listOf(action, Settings.ACTION_SETTINGS).any { a ->
            runCatching { getApplication<Application>().startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if (!opened) toast(str(R.string.toast_settings_unavailable))
    }

    // ---- Minuteur enfant (v0.9) -------------------------------------------------------------

    private fun setTimer(timer: KidsTimer) = update { it.copy(kidsTimer = timer) }

    /** Démarre le minuteur ([minutes]) ; le code parental est demandé (ou créé) d'abord. */
    fun startTimer(minutes: Int) = withParentalPin {
        val endsAt = System.currentTimeMillis() + minutes * MINUTE_MS
        setTimer(KidsTimer(endsAt = endsAt, minutes = minutes))
        timerAlarm.schedule(endsAt)
        toast(str(R.string.timer_started, minutes))
    }

    /** Arrête le minuteur (en cours ou « C'est fini ! ») avec le code parental. */
    fun stopTimer() = withParentalPin {
        timerAlarm.cancel()
        setTimer(KidsTimer(minutes = settings.value.kidsTimer.minutes))
    }

    /** Temps en plus avec le code parental : relance depuis maintenant (fini) ou prolonge (en cours). */
    fun extendTimer(minutes: Int) = withParentalPin {
        val t = settings.value.kidsTimer
        val now = System.currentTimeMillis()
        val endsAt = (if (t.running) maxOf(t.endsAt, now) else now) + minutes * MINUTE_MS
        setTimer(t.copy(endsAt = endsAt, finished = false))
        timerAlarm.schedule(endsAt)
        toast(str(R.string.timer_extended, minutes))
    }

    /** Écran « C'est fini ! » : retour à l'accueil, fenêtres fermées, apps et entrées bloquées jusqu'au code. */
    private fun finishTimer() {
        timerAlarm.cancel()
        val t = settings.value.kidsTimer
        if (!t.running) return
        goHome()
        setTimer(t.copy(finished = true))
    }

    private fun watchTimer(timer: KidsTimer) {
        timerJob?.cancel()
        if (!timer.running) return
        timerJob = viewModelScope.launch {
            // Attente par petites étapes : l'horloge murale peut changer (mise à l'heure) pendant l'attente.
            while (settings.value.kidsTimer.remainingMs(System.currentTimeMillis()) > 0) {
                delay(minOf(settings.value.kidsTimer.remainingMs(System.currentTimeMillis()), TIMER_SECOND_MS * 30))
            }
            finishTimer()
        }
    }

    /** Apps, entrées et contenus fermés pendant « C'est fini ! ». */
    private fun blockedByTimer(): Boolean {
        if (!settings.value.kidsTimer.finished) return false
        toast(str(R.string.timer_blocked))
        return true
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
        const val MINUTE_MS = 60_000L
        const val WIDGETS_REFRESH_MS = 30 * 60 * 1000L
        const val WIDGETS_MIN_AGE_MS = 25 * 60 * 1000L
        const val WIDGETS_DEBOUNCE_MS = 600L
        const val PEXELS = "Pexels"
        const val HOUSE_REFRESH_MS = 5 * 60 * 1000L
        const val HOUSE_RECHECK_MS = 900L
        const val TIMER_GRACE_MS = 2_000L
        const val TIMER_SECOND_MS = 1_000L
        const val DEFAULT_AMBIENT = 0xFFB46E
    }
}
