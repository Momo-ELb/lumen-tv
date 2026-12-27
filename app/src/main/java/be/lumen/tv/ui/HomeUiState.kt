package be.lumen.tv.ui

import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.TvApp

/** Pages du menu d'app (appui long). */
enum class AppMenuPage { MAIN, PICK_ROW, PICK_FOLDER }

/** Menu d'app ouvert : l'app, et l'endroit d'où il a été ouvert (null = Toutes les apps). */
data class AppMenuState(
    val app: TvApp,
    val container: HomeContainer? = null,
    /** Catégorie perso affichée dans Toutes les apps, pour « Retirer de cette catégorie ». */
    val categoryId: String? = null,
    val page: AppMenuPage = AppMenuPage.MAIN,
)

/** Ce que le sélecteur d'apps remplit : le Dock, une rangée, un dossier ou une catégorie perso. */
sealed class AppPickerTarget {
    data class Container(val container: HomeContainer) : AppPickerTarget()
    data class Category(val id: String) : AppPickerTarget()
}

/** Demande de saisie d'un nom. [onDone] reçoit le texte saisi, ou null pour revenir au nom d'origine. */
data class RenameRequest(
    val title: String,
    val initial: String,
    val allowReset: Boolean,
    val onDone: (String?) -> Unit,
)
