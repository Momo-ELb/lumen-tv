package be.lumen.tv.remap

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

    /** Touches dont Lumen TV sait reproduire le comportement normal après les avoir interceptées. */
    fun canReproduceDefault(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_HOME ||
        keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
        keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
        keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
        keyCode in media

    fun label(keyCode: Int, scanCode: Int): String = when (keyCode) {
        KeyEvent.KEYCODE_HOME -> "Accueil (Home)"
        KeyEvent.KEYCODE_TV_INPUT -> "Entrée (Input)"
        KeyEvent.KEYCODE_PROG_RED -> "Bouton rouge"
        KeyEvent.KEYCODE_PROG_GREEN -> "Bouton vert"
        KeyEvent.KEYCODE_PROG_YELLOW -> "Bouton jaune"
        KeyEvent.KEYCODE_PROG_BLUE -> "Bouton bleu"
        KeyEvent.KEYCODE_GUIDE -> "Guide"
        KeyEvent.KEYCODE_INFO -> "Info"
        KeyEvent.KEYCODE_SETTINGS -> "Paramètres"
        KeyEvent.KEYCODE_TV -> "TV"
        KeyEvent.KEYCODE_MENU -> "Menu"
        KeyEvent.KEYCODE_CAPTIONS -> "Sous-titres"
        KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_VOICE_ASSIST -> "Assistant / micro"
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "Lecture / pause"
        KeyEvent.KEYCODE_MEDIA_PLAY -> "Lecture"
        KeyEvent.KEYCODE_MEDIA_PAUSE -> "Pause"
        KeyEvent.KEYCODE_MEDIA_STOP -> "Stop"
        KeyEvent.KEYCODE_MEDIA_REWIND -> "Retour rapide"
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "Avance rapide"
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "Précédent"
        KeyEvent.KEYCODE_MEDIA_NEXT -> "Suivant"
        KeyEvent.KEYCODE_CHANNEL_UP -> "Chaîne +"
        KeyEvent.KEYCODE_CHANNEL_DOWN -> "Chaîne −"
        KeyEvent.KEYCODE_VOLUME_UP -> "Volume +"
        KeyEvent.KEYCODE_VOLUME_DOWN -> "Volume −"
        KeyEvent.KEYCODE_VOLUME_MUTE -> "Muet"
        KeyEvent.KEYCODE_UNKNOWN -> "Touche spéciale (code $scanCode)"
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> "Chiffre ${keyCode - KeyEvent.KEYCODE_0}"
        else -> KeyEvent.keyCodeToString(keyCode)
            .removePrefix("KEYCODE_")
            .replace('_', ' ')
            .lowercase()
            .replaceFirstChar { it.uppercase() }
    }
}
