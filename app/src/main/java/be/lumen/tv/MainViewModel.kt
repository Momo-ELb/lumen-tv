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
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.data.upload.PhotoUploadServer
import be.lumen.tv.model.AppSettings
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
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

/** État de l'envoi de photos depuis le téléphone (serveur local). */
sealed class UploadState {
    object Stopped : UploadState()
    data class Ready(val url: String, val received: Int) : UploadState()
    data class Error(val message: String) : UploadState()
}

/** Ce que deviennent les photos envoyées depuis le téléphone. */
enum class UploadTarget {
    /** Fonds d'écran (Décoration → Depuis mon téléphone). */
    WALLPAPER,

    /** Image d'une tuile de console (Assigner une entrée → Image de la tuile). */
    TILE,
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
) : AndroidViewModel(app) {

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
    private var uploadServer: PhotoUploadServer? = null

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

    private val _appMenu = MutableStateFlow<TvApp?>(null)
    val appMenu: StateFlow<TvApp?> = _appMenu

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
            settings.map { it.showNonLeanback }.distinctUntilChanged().collect { refreshApps() }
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
            askPin("Code parental", PinMode.VERIFY) { _screen.value = screen }
        } else {
            _screen.value = screen
        }
    }

    fun back(): Boolean {
        if (_learning.value != null) {
            stopLearning()
            return true
        }
        if (_pin.value != null) {
            cancelPin()
            return true
        }
        if (_appMenu.value != null) {
            closeAppMenu()
            return true
        }
        if (_screen.value == Screen.Home) return false
        _screen.value = Screen.Home
        return true
    }

    val isHome: Boolean get() = _screen.value == Screen.Home
    val hasOverlay: Boolean get() = _pin.value != null || _appMenu.value != null || _learning.value != null

    /** Retour à l'accueil (bouton Home), en fermant les fenêtres superposées. */
    fun goHome() {
        if (_learning.value != null) return
        _pin.value = null
        _appMenu.value = null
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
        }
    }

    // ---- Interaction / OLED -------------------------------------------------------------

    fun onUserInteraction() {
        lastInteraction = SystemClock.elapsedRealtime()
        if (_idle.value) _idle.value = false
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
    }

    fun switchTo(input: HdmiInput) {
        if (!inputsRepo.switchTo(input)) {
            toast(if (input.isDemo) "Mode démo : aucune entrée HDMI réelle détectée" else "Impossible de basculer sur ${input.portLabel}")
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
            // Les images de tuile qui ne servent plus à aucune entrée sont supprimées.
            val keep = settingsRepo.settings.first().assignments.values
                .map { it.imagePath }
                .filter { it.isNotBlank() }
                .toSet()
            withContext(Dispatchers.IO) { wallpaperRepo.cleanupTileImages(keep) }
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
            if (path == null) toast("Image illisible") else _tileImagesVersion.value++
            onDone(path)
        }
    }

    // ---- Apps --------------------------------------------------------------------------

    fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _apps.value = appsRepo.load(settings.value.showNonLeanback)
        }
    }

    fun launchApp(app: TvApp) {
        if (!appsRepo.launch(app)) toast("Impossible d'ouvrir ${app.label}")
    }

    fun openAppMenu(app: TvApp) {
        _appMenu.value = app
    }

    fun closeAppMenu() {
        _appMenu.value = null
    }

    fun isFavorite(app: TvApp): Boolean = app.packageName in settings.value.favorites

    fun toggleFavorite(packageName: String) {
        update { s ->
            val list = s.favorites.toMutableList()
            if (!list.remove(packageName)) list += packageName
            s.copy(favorites = list)
        }
    }

    /** Déplace un favori vers la gauche (-1) ou la droite (+1). Un non-favori est d'abord ajouté. */
    fun moveFavorite(packageName: String, delta: Int) {
        update { s ->
            val list = s.favorites.toMutableList()
            if (packageName !in list) list += packageName
            val from = list.indexOf(packageName)
            val to = (from + delta).coerceIn(0, list.lastIndex)
            if (from != to) {
                list.removeAt(from)
                list.add(to, packageName)
            }
            s.copy(favorites = list)
        }
    }

    fun openAppInfo(app: TvApp) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { toast("Infos de l'app indisponibles") }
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
                askPin("Choisis un code à 4 chiffres", PinMode.CREATE) { update { it.copy(kidsMode = true) } }
            } else {
                update { it.copy(kidsMode = true) }
            }
        } else {
            if (s.kidsPin.isBlank()) {
                update { it.copy(kidsMode = false) }
            } else {
                askPin("Code parental", PinMode.VERIFY) { update { it.copy(kidsMode = false) } }
            }
        }
    }

    fun changePin() {
        if (settings.value.kidsPin.isBlank()) {
            askPin("Choisis un code à 4 chiffres", PinMode.CREATE) {}
        } else {
            askPin("Code actuel", PinMode.VERIFY) {
                askPin("Nouveau code à 4 chiffres", PinMode.CREATE) {}
            }
        }
    }

    fun removePin() {
        askPin("Code actuel", PinMode.VERIFY) { update { it.copy(kidsPin = "", kidsMode = false) } }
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
            PinMode.CREATE -> _pin.value = req.copy(mode = PinMode.CONFIRM, title = "Confirme le code", firstEntry = input, input = "", error = null)
            PinMode.CONFIRM -> if (input == req.firstEntry) {
                _pin.value = null
                update { it.copy(kidsPin = input) }
                req.onSuccess()
            } else {
                _pin.value = req.copy(mode = PinMode.CREATE, title = "Choisis un code à 4 chiffres", firstEntry = "", input = "", error = "Les deux codes ne correspondent pas")
            }
            PinMode.VERIFY -> if (input == settings.value.kidsPin) {
                _pin.value = null
                req.onSuccess()
            } else {
                _pin.value = req.copy(input = "", error = "Code incorrect")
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
        if (!_remapServiceEnabled.value) toast("Active le service « Lumen TV – touches » pour que ce soit pris en compte")
    }

    fun startLearning() {
        if (!KeyRemapBridge.connected.value) {
            toast("Active d'abord le service « Lumen TV – touches » dans Accessibilité")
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
            KeyNames.isReserved(code) -> _learning.value = LearningState("Les flèches et OK servent à naviguer : appuie sur une autre touche")
            else -> {
                stopLearning()
                val mapping = KeyMapping(code, event.scanCode)
                if (settings.value.keyMappings.none { it.id == mapping.id }) upsertMapping(mapping)
                _remapSelected.value = mapping.id
                toast("${KeyNames.label(code, event.scanCode)} : choisis maintenant son action")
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

    // ---- Photos envoyées depuis le téléphone -------------------------------------------

    /** Démarre le serveur local (onglet « Depuis mon téléphone » ouvert). */
    /**
     * Démarre le serveur local d'envoi depuis le téléphone (onglet ou sélecteur ouvert).
     * [target] décide où vont les photos : fonds d'écran ou images de tuile.
     */
    fun startUploadServer(target: UploadTarget = UploadTarget.WALLPAPER) {
        if (uploadServer != null && uploadTarget == target) return
        stopUploadServer()
        uploadTarget = target
        val ip = PhotoUploadServer.localIpv4()
        if (ip == null) {
            _upload.value = UploadState.Error("La TV n'est pas connectée au réseau de la maison")
            return
        }
        var received = 0
        val app = getApplication<Application>()
        val dir = when (target) {
            UploadTarget.WALLPAPER -> wallpaperRepo.uploadsDir
            UploadTarget.TILE -> wallpaperRepo.tileImagesDir
        }
        for (port in PhotoUploadServer.DEFAULT_PORT until PhotoUploadServer.DEFAULT_PORT + 5) {
            val page = { app.assets.open("upload.html").bufferedReader().use { it.readText() } }
            val server = PhotoUploadServer(port, page, dir) { file ->
                // Appelé sur un thread du serveur : on repasse sur le thread principal.
                viewModelScope.launch {
                    received++
                    (_upload.value as? UploadState.Ready)?.let { _upload.value = it.copy(received = received) }
                    when (target) {
                        UploadTarget.WALLPAPER -> {
                            _uploadedVersion.value++
                            // La première photo reçue devient le fond d'écran.
                            if (received == 1) setWallpaper(WallpaperChoice.Uploaded(file.absolutePath))
                        }
                        UploadTarget.TILE -> {
                            _tileImagesVersion.value++
                            _receivedTileImage.value = file.absolutePath
                        }
                    }
                }
            }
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
        _upload.value = UploadState.Error("Impossible d'ouvrir l'envoi : réessaie dans un instant")
    }

    fun stopUploadServer() {
        uploadServer?.stop()
        uploadServer = null
        if (_upload.value is UploadState.Ready) _upload.value = UploadState.Stopped
    }

    fun deleteUploaded(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!wallpaperRepo.deleteUploaded(file)) return@launch
            if (settings.value.wallpaper == WallpaperChoice.Uploaded(file.absolutePath)) {
                settingsRepo.update { it.copy(wallpaper = AppSettings().wallpaper) }
            }
            _uploadedVersion.value++
            toast("Photo supprimée")
        }
    }

    private companion object {
        const val LEARN_TIMEOUT_MS = 15_000L
        const val PIN_LENGTH = 4
        const val IDLE_DIM_MS = 2 * 60 * 1000L
        const val WEATHER_REFRESH_MS = 30 * 60 * 1000L
        const val SERVER_SOCKET_TIMEOUT_MS = 30_000
    }
}
