package be.lumen.tv.remap

import be.lumen.tv.R
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.MainActivity
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.KeyAction

/** Exécute l'action associée à une touche. Utilisé par le service d'accessibilité. */
class KeyActionRunner(
    private val context: Context,
    private val inputs: InputsRepository,
    private val apps: AppsRepository,
    private val service: AccessibilityService?,
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Moment où Lumen TV a lui-même renvoyé « Home » au système (pour ne pas le réintercepter en boucle). */
    @Volatile
    var lastSelfHomeAt: Long = 0L
        private set

    fun run(action: KeyAction, keyCode: Int, settings: AppSettings) {
        when (action) {
            KeyAction.Default -> runDefault(keyCode)
            KeyAction.LumenHome -> openLumen(MainActivity.OPEN_HOME)
            KeyAction.QuickSettings -> openLumen(MainActivity.OPEN_SETTINGS)
            KeyAction.Decoration -> openLumen(MainActivity.OPEN_DECORATION)
            KeyAction.AllApps -> openLumen(MainActivity.OPEN_APPS)
            KeyAction.Search -> openLumen(MainActivity.OPEN_SEARCH)
            KeyAction.NextInput -> nextInput(settings)
            KeyAction.Mute -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            KeyAction.AndroidSettings -> if (settings.kidsMode) {
                toast(str(R.string.toast_kids_blocked))
            } else {
                start(Intent(Settings.ACTION_SETTINGS))
            }
            KeyAction.Block -> Unit
            is KeyAction.Hdmi -> {
                val input = inputs.inputs.value.firstOrNull { it.portNumber == action.port }
                if (input == null) toast(str(R.string.toast_input_missing, "HDMI ${action.port}")) else switchTo(input, settings)
            }
            is KeyAction.OpenApp -> when {
                settings.kidsMode && action.packageName !in settings.kidsAllowedApps -> toast(str(R.string.toast_kids_blocked))
                !apps.launchPackage(action.packageName) -> toast(str(R.string.toast_not_installed, action.appLabel))
            }
        }
    }

    /** Reproduit le comportement normal d'une touche interceptée, quand c'est possible. */
    private fun runDefault(keyCode: Int) {
        when (keyCode) {
            KeyEvent.KEYCODE_HOME -> {
                lastSelfHomeAt = SystemClock.uptimeMillis()
                service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }
            KeyEvent.KEYCODE_VOLUME_UP -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            KeyEvent.KEYCODE_VOLUME_DOWN -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            KeyEvent.KEYCODE_VOLUME_MUTE -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            else -> if (KeyNames.isMedia(keyCode)) {
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }
        }
    }

    /** Ramène Lumen à l'écran (accueil, ou « C'est fini ! » si le minuteur enfant est arrivé à zéro). */
    fun openHome() = openLumen(MainActivity.OPEN_HOME)

    private fun openLumen(target: String) {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN, target)
        start(intent)
    }

    /** Fait défiler les entrées : d'abord celles qui sont assignées, sinon toutes. */
    private fun nextInput(settings: AppSettings) {
        val visible = inputs.inputs.value.filter { input ->
            !(settings.kidsMode && settings.assignments[input.inputId]?.hideInKids == true)
        }
        val list = visible.filter { settings.assignments.containsKey(it.inputId) }.ifEmpty { visible }
        if (list.isEmpty()) {
            toast(str(R.string.toast_no_input))
            return
        }
        val index = list.indexOfFirst { it.portNumber == lastPort }
        val next = list[(index + 1) % list.size]
        switchTo(next, settings)
    }

    private fun switchTo(input: HdmiInput, settings: AppSettings) {
        val assignment = settings.assignments[input.inputId]
        if (settings.kidsMode && assignment?.hideInKids == true) {
            toast(str(R.string.toast_kids_blocked))
            return
        }
        lastPort = input.portNumber
        if (inputs.switchTo(input)) {
            toast(listOfNotNull(input.portLabel, assignment?.displayName(context.resources) ?: input.cecDeviceName).joinToString(" · "))
        } else {
            toast(if (input.isDemo) str(R.string.toast_demo_input) else str(R.string.toast_switch_failed, input.portLabel))
        }
    }

    private fun str(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun start(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        /** Dernière entrée choisie par « Entrée HDMI suivante » (partagée dans le processus). */
        @Volatile
        var lastPort: Int = 0
    }
}
