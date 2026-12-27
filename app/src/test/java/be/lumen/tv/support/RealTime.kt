package be.lumen.tv.support

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Attente en temps réel. Sous Robolectric, Thread.sleep et System.currentTimeMillis suivent l'horloge simulée :
 * une boucle « sleep + délai » finit tout de suite sans laisser au DataStore ou au serveur le temps de répondre.
 */
object RealTime {
    fun sleep(ms: Long) {
        CountDownLatch(1).await(ms, TimeUnit.MILLISECONDS)
    }

    /** Fait tourner la boucle principale jusqu'à [condition], au plus [timeoutMs] millisecondes réelles. */
    fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        repeat((timeoutMs / STEP_MS).toInt()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            sleep(STEP_MS)
        }
        shadowOf(Looper.getMainLooper()).idle()
        check(condition()) { "condition non remplie après $timeoutMs ms" }
    }

    private const val STEP_MS = 20L
}
