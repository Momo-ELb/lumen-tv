package be.lumen.tv.remap

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.KeyMapping
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Remappeur de touches : service d'accessibilité avec filtre de touches (flagRequestFilterKeyEvents).
 * Il voit les touches de la télécommande avant les apps — y compris Home — et peut les consommer.
 *
 * - Appui court : action exécutée au relâchement.
 * - Appui long (≥ 600 ms) : action longue, l'appui court n'est alors pas exécuté.
 * - Flèches, OK et Retour ne sont jamais interceptés (sauf pendant l'apprentissage).
 * - Mode apprentissage (KeyRemapBridge.learner) : la touche relâchée est transmise à l'UI.
 */
@AndroidEntryPoint
class KeyRemapService : AccessibilityService() {

    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var inputsRepository: InputsRepository

    @Inject lateinit var appsRepository: AppsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var settings = AppSettings()

    @Volatile
    private var mappings: Map<String, KeyMapping> = emptyMap()

    private var runner: KeyActionRunner? = null

    private var held: KeyMapping? = null
    private var longFired = false

    private val longPress = Runnable {
        val mapping = held ?: return@Runnable
        val action = mapping.long ?: return@Runnable
        longFired = true
        runner?.run(action, mapping.keyCode, settings)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        runner = KeyActionRunner(this, inputsRepository, appsRepository, this)
        scope.launch {
            settingsRepository.settings.collect { s ->
                settings = s
                mappings = s.keyMappings
                    .filter { it.isActive && !KeyNames.isReserved(it.keyCode) }
                    .associateBy { it.id }
            }
        }
        KeyRemapBridge.connected.value = true
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Apprentissage : on capture tout, la touche relâchée part vers l'écran de remappage.
        KeyRemapBridge.learner?.let { learn ->
            if (event.action == KeyEvent.ACTION_UP) learn(event)
            return true
        }

        val currentRunner = runner ?: return false

        // Minuteur enfant fini : les touches qui ouvriraient autre chose ramènent sur « C'est fini ! ».
        if (settings.kidsTimer.finished && KeyNames.blockedWhenTimerDone(event.keyCode)) {
            handler.removeCallbacks(longPress)
            held = null
            if (event.action == KeyEvent.ACTION_UP) currentRunner.openHome()
            return true
        }

        if (!settings.remapEnabled) return false

        // Home renvoyé par nous-mêmes (comportement normal) : on le laisse passer.
        if (event.keyCode == KeyEvent.KEYCODE_HOME && SystemClock.uptimeMillis() - currentRunner.lastSelfHomeAt < SELF_HOME_GRACE_MS) {
            return false
        }

        val mapping = mappings[KeyMapping.idFor(event.keyCode, event.scanCode)] ?: return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                handler.removeCallbacks(longPress)
                held = mapping
                longFired = false
                if (mapping.long != null) handler.postDelayed(longPress, LONG_PRESS_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                val wasHeld = held
                held = null
                if (wasHeld != null && !longFired) currentRunner.run(mapping.short, mapping.keyCode, settings)
                longFired = false
            }
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(longPress)
        KeyRemapBridge.connected.value = false
        KeyRemapBridge.learner = null
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val LONG_PRESS_MS = 600L
        const val SELF_HOME_GRACE_MS = 800L
    }
}
