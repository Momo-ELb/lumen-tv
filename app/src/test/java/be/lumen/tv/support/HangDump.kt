package be.lumen.tv.support

import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import kotlin.concurrent.thread

/**
 * Si un test dure plus de [afterMs], écrit la pile de chaque thread dans build/hang-dump.txt (Gradle ne montre la
 * sortie d'un test qu'à sa fin) : la CI affiche ce fichier même quand elle arrête un test bloqué.
 */
class HangDump(private val afterMs: Long = 60_000) : TestWatcher() {

    private var watchdog: Thread? = null

    override fun starting(description: Description) {
        watchdog = thread(isDaemon = true, name = "hang-dump") {
            try {
                Thread.sleep(afterMs)
            } catch (_: InterruptedException) {
                return@thread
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
            File("build/hang-dump.txt").appendText(dump)
        }
    }

    override fun finished(description: Description) {
        watchdog?.interrupt()
    }
}
