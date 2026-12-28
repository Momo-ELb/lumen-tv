package be.lumen.tv.dream

import android.service.dreams.DreamService
import android.view.View
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.data.gallery.GalleryRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.Weather
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.ui.screensaver.ScreensaverContent
import be.lumen.tv.ui.theme.LumenTvTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ce que l'écran de veille affiche (lu une fois au démarrage de la veille). */
data class DreamState(
    val source: BackdropSource = BackdropSource.Empty,
    val settings: AppSettings = AppSettings(),
    val weather: Weather? = null,
)

/**
 * Écran de veille Android TV (Paramètres → Écran de veille → Lumen TV) : même contenu que la veille de
 * Lumen ([ScreensaverContent]) — fond, album, photos du téléphone ou vidéo, mode Art, horloge, météo animée,
 * pixel shift. Un DreamService n'est pas un LifecycleOwner : il en fournit un à Compose lui-même.
 */
@AndroidEntryPoint
class LumenDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var galleryRepository: GalleryRepository

    @Inject lateinit var weatherRepository: WeatherRepository

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(DreamState())
    internal val state: StateFlow<DreamState> = _state

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        setContentView(buildContent())
    }

    /** Vue Compose de la veille et chargement de son contenu ; séparé pour être testé sans fenêtre. */
    internal fun buildContent(): View {
        load()
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@LumenDreamService)
            setViewTreeSavedStateRegistryOwner(this@LumenDreamService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val current by state.collectAsState()
                val saver = current.settings.screensaver
                LumenTvTheme {
                    ScreensaverContent(
                        source = current.source,
                        art = current.settings.art.takeIf { it.onScreensaver },
                        showClock = saver.clock,
                        weather = current.weather,
                        animatedWeather = saver.weather,
                    )
                }
            }
        }
    }

    internal fun load() {
        scope.launch {
            val settings = settingsRepository.settings.first()
            val needsAlbum = settings.screensaver.source == ScreensaverSource.ALBUM ||
                (settings.screensaver.source == ScreensaverSource.WALLPAPER && settings.wallpaper == WallpaperChoice.Album)
            val album = if (needsAlbum) galleryRepository.albumImages(settings.album, settings.servers) else emptyList()
            _state.value = DreamState(galleryRepository.screensaverSource(settings, album), settings)
            if (settings.screensaver.clock && settings.weatherCity.isNotBlank()) {
                val weather = runCatching {
                    val lat = settings.weatherLat
                    val lon = settings.weatherLon
                    val place = if (lat != null && lon != null) {
                        WeatherRepository.Place(lat, lon, settings.weatherLabel.ifBlank { settings.weatherCity })
                    } else {
                        weatherRepository.geocode(settings.weatherCity)
                    }
                    place?.let { weatherRepository.current(it) }
                }.getOrNull()
                _state.value = _state.value.copy(weather = weather)
            }
        }
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        scope.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        scope.cancel()
        super.onDestroy()
    }
}
