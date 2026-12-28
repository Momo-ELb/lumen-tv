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
    object Search : Screen()

    /** « Depuis mon téléphone » : QR code, photos et vidéos reçues. */
    object Phone : Screen()

    /** Apparence : thème, focus, police, surfaces, icônes, looks et scénarios (v0.6). */
    object Appearance : Screen()

    /** Réglages des widgets : villes, agendas, flux, devises, cryptos, Wi-Fi invités (v0.8). */
    object Widgets : Screen()

    /** Lecture plein écran d'une vidéo reçue ou partagée. */
    data class Video(val path: String) : Screen()
}
