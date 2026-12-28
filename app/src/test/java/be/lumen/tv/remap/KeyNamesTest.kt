package be.lumen.tv.remap

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles de sécurité du remappeur : flèches, OK et Retour ne doivent jamais être remappables. */
class KeyNamesTest {

    @Test
    fun navigationKeys_areReserved() {
        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
        ).forEach { assertTrue("touche $it réservée", KeyNames.isReserved(it)) }
    }

    @Test
    fun remappableKeys_areNotReserved() {
        listOf(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_PROG_RED,
            KeyEvent.KEYCODE_TV_INPUT,
            KeyEvent.KEYCODE_1,
            KeyEvent.KEYCODE_UNKNOWN,
        ).forEach { assertFalse("touche $it remappable", KeyNames.isReserved(it)) }
    }

    @Test
    fun defaultBehaviour_isReproducibleOnlyForHomeVolumeAndMedia() {
        assertTrue(KeyNames.canReproduceDefault(KeyEvent.KEYCODE_HOME))
        assertTrue(KeyNames.canReproduceDefault(KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(KeyNames.canReproduceDefault(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertFalse(KeyNames.canReproduceDefault(KeyEvent.KEYCODE_PROG_RED))
        assertFalse(KeyNames.canReproduceDefault(KeyEvent.KEYCODE_TV_INPUT))
    }

    @Test
    fun minuteur_fini_bloque_les_touches_qui_ouvrent_autre_chose() {
        listOf(KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_MEDIA_PLAY)
            .forEach { assertTrue("touche $it bloquée", KeyNames.blockedWhenTimerDone(it)) }
        listOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_9,
            KeyEvent.KEYCODE_NUMPAD_5, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_POWER, KeyEvent.KEYCODE_SLEEP,
        ).forEach { assertFalse("touche $it libre", KeyNames.blockedWhenTimerDone(it)) }
    }
}
