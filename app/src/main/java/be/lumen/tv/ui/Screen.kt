package be.lumen.tv.ui

/** Écrans du launcher (navigation volontairement simple, sans Navigation Compose). */
sealed class Screen {
    object Home : Screen()
    object AllApps : Screen()
    data class Assign(val inputId: String?) : Screen()
    object Decoration : Screen()
    object Settings : Screen()
    object Remap : Screen()
    object EditHome : Screen()
}
