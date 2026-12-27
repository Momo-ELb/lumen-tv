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
        val target = intent?.getStringExtra(EXTRA_OPEN)
            ?: if (intent?.hasCategory(Intent.CATEGORY_HOME) == true) OPEN_HOME else null
        viewModel.openFromIntent(target)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onUserInteraction()
        viewModel.refreshAll()
    }

    /** Toute touche de la télécommande relance le délai d'atténuation OLED. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) viewModel.onUserInteraction()
        return super.dispatchKeyEvent(event)
    }

    /** Chiffres de la télécommande : code PIN si affiché, sinon 1–4 = HDMI 1–4 depuis l'accueil. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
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
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val EXTRA_OPEN = "be.lumen.tv.OPEN"
        const val OPEN_HOME = "home"
        const val OPEN_SETTINGS = "settings"
        const val OPEN_DECORATION = "decoration"
        const val OPEN_APPS = "apps"
        const val OPEN_REMAP = "remap"
    }
}
