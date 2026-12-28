package be.lumen.tv.remap

import be.lumen.tv.R
import android.content.res.Resources
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Lien entre le service d'accessibilité et l'UI (même processus) :
 * état de connexion du service et mode « apprentissage » d'une nouvelle touche.
 */
object KeyRemapBridge {

    /** Vrai quand le service d'accessibilité tourne. */
    val connected = MutableStateFlow(false)

    /** Quand non nul, le service capture la prochaine touche relâchée et la passe ici au lieu de l'exécuter. */
    @Volatile
    var learner: ((KeyEvent) -> Unit)? = null

    const val ADB_ENABLE =
        "adb shell settings put secure enabled_accessibility_services be.lumen.tv/.remap.KeyRemapService && " +
            "adb shell settings put secure accessibility_enabled 1"

    fun isServiceEnabled(context: Context): Boolean {
        if (connected.value) return true
        val expected = ComponentName(context, KeyRemapService::class.java)
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }
}

/** Noms lisibles des touches de la télécommande et touches réservées à la navigation. */
object KeyNames {

    private val reserved = setOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BACK,
    )

    private val media = setOf(
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
    )

    /** Flèches, OK et Retour : jamais remappés, pour ne jamais se retrouver bloqué. */
    fun isReserved(keyCode: Int): Boolean = keyCode in reserved

    fun isMedia(keyCode: Int): Boolean = keyCode in media

    /** Touches qui restent libres pendant « C'est fini ! » : navigation, chiffres du code, volume, marche / arrêt. */
    private val freeWhenTimerDone = setOf(
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_DEL,
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_TV_POWER,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP,
    )

    /** Minuteur enfant fini : Home, Entrée, Netflix… ramènent sur Lumen au lieu d'ouvrir autre chose. */
    fun blockedWhenTimerDone(keyCode: Int): Boolean = !isReserved(keyCode) && keyCode !in freeWhenTimerDone &&
        keyCode !in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 && keyCode !in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9

    /** Touches dont Lumen TV sait reproduire le comportement normal après les avoir interceptées. */
    fun canReproduceDefault(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_HOME ||
        keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
        keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
        keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
        keyCode in media

    /** Nom de la touche dans la langue de la TV. */
    fun label(res: Resources, keyCode: Int, scanCode: Int): String {
        val named = names[keyCode]
        return when {
            named != null -> res.getString(named)
            keyCode == KeyEvent.KEYCODE_UNKNOWN -> res.getString(R.string.key_special, scanCode)
            keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> res.getString(R.string.key_digit, keyCode - KeyEvent.KEYCODE_0)
            else -> KeyEvent.keyCodeToString(keyCode)
                .removePrefix("KEYCODE_")
                .replace('_', ' ')
                .lowercase()
                .replaceFirstChar { it.uppercase() }
        }
    }

    private val names: Map<Int, Int> = mapOf(
        KeyEvent.KEYCODE_HOME to R.string.key_home,
        KeyEvent.KEYCODE_TV_INPUT to R.string.key_input,
        KeyEvent.KEYCODE_PROG_RED to R.string.key_red,
        KeyEvent.KEYCODE_PROG_GREEN to R.string.key_green,
        KeyEvent.KEYCODE_PROG_YELLOW to R.string.key_yellow,
        KeyEvent.KEYCODE_PROG_BLUE to R.string.key_blue,
        KeyEvent.KEYCODE_GUIDE to R.string.key_guide,
        KeyEvent.KEYCODE_INFO to R.string.key_info,
        KeyEvent.KEYCODE_SETTINGS to R.string.key_settings,
        KeyEvent.KEYCODE_TV to R.string.key_tv,
        KeyEvent.KEYCODE_MENU to R.string.key_menu,
        KeyEvent.KEYCODE_CAPTIONS to R.string.key_captions,
        KeyEvent.KEYCODE_SEARCH to R.string.key_assistant,
        KeyEvent.KEYCODE_ASSIST to R.string.key_assistant,
        KeyEvent.KEYCODE_VOICE_ASSIST to R.string.key_assistant,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to R.string.key_play_pause,
        KeyEvent.KEYCODE_MEDIA_PLAY to R.string.key_play,
        KeyEvent.KEYCODE_MEDIA_PAUSE to R.string.key_pause,
        KeyEvent.KEYCODE_MEDIA_STOP to R.string.key_stop,
        KeyEvent.KEYCODE_MEDIA_REWIND to R.string.key_rewind,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to R.string.key_fast_forward,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS to R.string.key_previous,
        KeyEvent.KEYCODE_MEDIA_NEXT to R.string.key_next,
        KeyEvent.KEYCODE_CHANNEL_UP to R.string.key_channel_up,
        KeyEvent.KEYCODE_CHANNEL_DOWN to R.string.key_channel_down,
        KeyEvent.KEYCODE_VOLUME_UP to R.string.key_volume_up,
        KeyEvent.KEYCODE_VOLUME_DOWN to R.string.key_volume_down,
        KeyEvent.KEYCODE_VOLUME_MUTE to R.string.key_mute,
    )
}
