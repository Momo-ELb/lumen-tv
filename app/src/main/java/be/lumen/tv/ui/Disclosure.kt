package be.lumen.tv.ui

import androidx.annotation.StringRes
import be.lumen.tv.R

/**
 * Explications affichées avant d'envoyer vers un réglage Android sensible (règle Google Play « déclaration visible
 * et consentement ») : pourquoi, ce que Lumen voit, ce qui est gardé, puis Accepter ou Refuser.
 */
enum class Disclosure(
    @StringRes val title: Int,
    @StringRes val why: Int,
    @StringRes val sees: Int,
    @StringRes val keeps: Int,
    @StringRes val revoke: Int,
) {
    /** Service d'accessibilité du remappeur (touches de la télécommande). */
    ACCESSIBILITY(
        R.string.disclosure_a11y_title,
        R.string.disclosure_a11y_why,
        R.string.disclosure_a11y_sees,
        R.string.disclosure_a11y_keeps,
        R.string.disclosure_a11y_revoke,
    ),

    /** Accès aux notifications, condition d'Android pour lire la session média (Lecture en cours). */
    NOTIFICATIONS(
        R.string.disclosure_notif_title,
        R.string.disclosure_notif_why,
        R.string.disclosure_notif_sees,
        R.string.disclosure_notif_keeps,
        R.string.disclosure_notif_revoke,
    ),
}
