package be.lumen.tv.support

import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.concurrent.thread

/**
 * Si un test dure plus de [afterMs], écrit la pile de chaque thread dans le log : on voit où il est bloqué
 * (le test continue ; la CI l'arrête à son délai maximal).
 */
class HangDump(private val afterMs: Long = 90_000) : TestWatcher() {

    private var watchdog: Thread? = null

    override fun starting(description: Description) {
        watchdog = thread(isDaemon = true, name = "hang-dump") {
            try {
                Thread.sleep(afterMs)
            } catch (_: InterruptedException) {
                return@thread
            }
            println("=== ${description.displayName} bloqué depuis ${afterMs / 1000} s ===")
            Thread.getAllStackTraces().forEach { (t, stack) ->
                if (stack.isNotEmpty() && t.name != "hang-dump") {
                    println("Thread « ${t.name} » (${t.state})")
                    stack.take(45).forEach { println("    at $it") }
                }
            }
        }
    }

    override fun finished(description: Description) {
        watchdog?.interrupt()
    }
}
