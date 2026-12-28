package be.lumen.tv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import be.lumen.tv.ui.LumenTvApp
import be.lumen.tv.ui.theme.LumenTvTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LumenTvTheme {
                LumenTvApp(viewModel)
            }
        }
        if (savedInstanceState == null) handleIntent(intent)
    }

    /** Bouton Home (launcher par défaut) ou touche remappée alors que Lumen TV tourne déjà. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_SHARED_PATH)?.let { path ->
            // Une seule fois : un retour sur Lumen ne doit pas rouvrir la fenêtre de partage.
            intent.removeExtra(EXTRA_SHARED_PATH)
            viewModel.openShared(path, intent.getBooleanExtra(EXTRA_SHARED_VIDEO, false))
            return
        }
        val target = intent?.getStringExtra(EXTRA_OPEN)
            ?: if (intent?.hasCategory(Intent.CATEGORY_HOME) == true) OPEN_HOME else null
        viewModel.openFromIntent(target)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onUserInteraction()
        viewModel.dismissScreensaver()
        viewModel.refreshAll()
        viewModel.setForeground(true)
    }

    /** Lumen passe derrière (app, entrée HDMI, veille) : l'éclairage d'ambiance s'éteint ou rend la main. */
    override fun onPause() {
        viewModel.setForeground(false)
        super.onPause()
    }

    /** Toute touche de la télécommande relance le délai d'atténuation OLED. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel.onUserInteraction()
    }

    /** Chiffres de la télécommande : code PIN si affiché, sinon 1–4 = HDMI 1–4 depuis l'accueil. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Veille de Lumen sans élément Compose qui a le focus : la touche est avalée ici (fermeture au relâchement).
        if (viewModel.screensaver.value) return true
        val digit = when (keyCode) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
            else -> -1
        }
        if (viewModel.pin.value != null) {
            if (digit >= 0) {
                viewModel.pinDigit(digit)
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                viewModel.pinBackspace()
                return true
            }
        } else if (digit in 1..4 && viewModel.isHome && !viewModel.hasOverlay) {
            viewModel.switchToPort(digit)
            return true
        } else if (keyCode == KeyEvent.KEYCODE_SEARCH && !viewModel.hasOverlay) {
            viewModel.openFromIntent(OPEN_SEARCH)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (viewModel.screensaver.value) {
            viewModel.dismissScreensaver()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    companion object {
        const val EXTRA_OPEN = "be.lumen.tv.OPEN"
        const val OPEN_HOME = "home"
        const val OPEN_SETTINGS = "settings"
        const val OPEN_DECORATION = "decoration"
        const val OPEN_APPS = "apps"
        const val OPEN_REMAP = "remap"
        const val OPEN_SEARCH = "search"
        const val OPEN_PHONE = "phone"
        const val OPEN_TIMER_DONE = "timer_done"
        const val EXTRA_SHARED_PATH = "be.lumen.tv.SHARED_PATH"
        const val EXTRA_SHARED_VIDEO = "be.lumen.tv.SHARED_VIDEO"
    }
}
