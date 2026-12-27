package be.lumen.tv.support

import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Si un test dure plus de [afterMs], écrit la pile de chaque thread dans build/hang-dump.txt (Gradle ne montre la
 * sortie d'un test qu'à sa fin) : la CI affiche ce fichier même quand elle arrête un test bloqué.
 */
class HangDump(private val afterMs: Long = 60_000) : TestWatcher() {

    private var stop = CountDownLatch(1)

    override fun starting(description: Description) {
        stop = CountDownLatch(1)
        val stop = stop
        thread(isDaemon = true, name = "hang-dump") {
            // Pas de Thread.sleep : Robolectric le relie à son horloge simulée, qui n'avance plus si le test est bloqué.
            var waited = 0L
            while (waited < afterMs) {
                if (stop.await(STEP_MS, TimeUnit.MILLISECONDS)) return@thread
                waited += STEP_MS
                System.err.println("[veille] ${description.methodName} : ${waited / 1000} s")
            }
            val dump = buildString {
                appendLine("=== ${description.displayName} bloqué depuis ${afterMs / 1000} s ===")
                Thread.getAllStackTraces().forEach { (t, stack) ->
                    if (stack.isNotEmpty() && t.name != "hang-dump") {
                        appendLine("Thread « ${t.name} » (${t.state})")
                        stack.take(60).forEach { appendLine("    at $it") }
                    }
                }
            }
            System.err.println(dump)
            File(System.getProperty("lumen.hangDump", "build/hang-dump.txt")).appendText(dump)
        }
    }

    override fun finished(description: Description) {
        stop.countDown()
    }

    private companion object {
        const val STEP_MS = 20_000L
    }
}
