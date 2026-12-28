package be.lumen.tv.support

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import be.lumen.tv.MainActivity
import be.lumen.tv.MainViewModel
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.TvApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue

/**
 * Pilote l'app réelle (MainActivity + Hilt) rendue par Robolectric : remise dans un état connu,
 * appuis sur les boutons d'un écran ou d'une fenêtre, saisie de texte.
 */
class LumenScreenDriver(
    private val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    private val settingsRepo: () -> SettingsRepository,
) {
    val vm: MainViewModel get() = ViewModelProvider(compose.activity)[MainViewModel::class.java]

    private var resets = 0

    fun app(packageName: String): TvApp = vm.apps.value.first { it.packageName == packageName }

    fun string(id: Int, vararg args: Any): String = compose.activity.getString(id, *args)

    /** Accueil, sans fenêtre ouverte, avec exactement ces réglages. */
    fun reset(state: AppSettings) {
        vm.stopLearning()
        vm.goHome()
        val base = "reset-${++resets}"
        // Surtout pas de runBlocking ici : DataStore exécute la transformation d'un appel en cours sur le
        // dispatcher de son appelant ; si le ViewModel vient d'écrire depuis le thread principal et que ce thread
        // attend, les deux écritures s'attendent l'une l'autre. waitUntil fait tourner le thread principal.
        // Le dernier bouton essayé a pu lancer une écriture qui arrive après la nôtre : on relit, et on réécrit
        // tant que l'app ne montre pas exactement l'état demandé.
        repeat(MAX_WRITES) { attempt ->
            val marker = "$base-$attempt"
            var written: AppSettings? = null
            val write = CoroutineScope(Dispatchers.IO).launch {
                settingsRepo().update { state.copy(rotationLastDay = marker) }
                written = settingsRepo().settings.first()
            }
            compose.waitUntil(TIMEOUT) { write.isCompleted && vm.settings.value.rotationLastDay == marker }
            compose.waitForIdle()
            RealTime.sleep(SETTLE_MS)
            compose.waitForIdle()
            if (vm.settings.value == written) return
        }
        throw AssertionError("Réglages jamais stables après $MAX_WRITES écritures")
    }

    fun waitFor(condition: () -> Boolean) {
        compose.waitUntil(TIMEOUT, condition)
        compose.waitForIdle()
    }

    /** Appuie (OK) sur le premier élément qui affiche ce texte. */
    fun press(text: String, substring: Boolean = false) {
        compose.onAllNodesWithText(text, substring = substring)[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    fun longPress(text: String) {
        compose.onAllNodesWithText(text)[0].performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
    }

    fun shows(text: String, substring: Boolean = false): Boolean =
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    /**
     * Appuie une à une sur toutes les touches de [scope] (testTag d'un écran ou d'une fenêtre). Avant chaque appui,
     * l'app repart de [state] et [open] amène l'écran voulu : chaque bouton est essayé depuis le même point de départ.
     * Renvoie le nombre de boutons essayés.
     */
    fun pressEverything(scope: String, state: AppSettings, long: Boolean = false, open: () -> Unit): Int {
        val matcher: SemanticsMatcher = (if (long) SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) else hasClickAction()) and hasAnyAncestor(hasTestTag(scope))
        val action = if (long) SemanticsActions.OnLongClick else SemanticsActions.OnClick
        var index = 0
        while (index < MAX_BUTTONS) {
            reset(state)
            open()
            compose.waitForIdle()
            val nodes = compose.onAllNodes(matcher)
            if (index >= nodes.fetchSemanticsNodes().size) break
            nodes[index].performSemanticsAction(action)
            compose.waitForIdle()
            index++
        }
        assertTrue("Aucun bouton trouvé dans $scope", index > 0)
        return index
    }

    /** Remplit chaque champ de texte de [scope] et valide avec la touche « OK » du clavier quand il y en a une. */
    fun typeEverywhere(scope: String, state: AppSettings, text: String, open: () -> Unit): Int {
        val matcher = hasSetTextAction() and hasAnyAncestor(hasTestTag(scope))
        var index = 0
        while (index < MAX_BUTTONS) {
            reset(state)
            open()
            compose.waitForIdle()
            val nodes = compose.onAllNodes(matcher)
            if (index >= nodes.fetchSemanticsNodes().size) break
            nodes[index].performTextReplacement(text)
            compose.waitForIdle()
            try {
                nodes[index].performImeAction()
            } catch (_: AssertionError) {
                // Champ sans action clavier : la saisie suffit.
            }
            compose.waitForIdle()
            index++
        }
        return index
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val MAX_BUTTONS = 150
        const val MAX_WRITES = 4
        const val SETTLE_MS = 30L
    }
}
