package be.lumen.tv.share

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import be.lumen.tv.MainActivity
import be.lumen.tv.R
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.model.SharedMedia
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * « Utiliser dans Lumen TV » : une autre app de la TV (galerie, explorateur de fichiers…) partage
 * une image ou une vidéo. On la copie tout de suite (l'accès à l'Uri ne dure pas), puis Lumen
 * s'ouvre avec la fenêtre de choix (fond d'écran, tuile, lecture…).
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject
    lateinit var wallpapers: WallpaperRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = sharedUri(intent)
        if (uri == null) {
            done(null)
            return
        }
        lifecycleScope.launch {
            val media = withContext(Dispatchers.IO) { wallpapers.importShared(uri) }
            done(media)
        }
    }

    private fun done(media: SharedMedia?) {
        if (media == null) {
            Toast.makeText(this, R.string.share_unsupported, Toast.LENGTH_LONG).show()
        } else {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(MainActivity.EXTRA_SHARED_PATH, media.path)
                    .putExtra(MainActivity.EXTRA_SHARED_VIDEO, media.video),
            )
        }
        finish()
    }

    companion object {
        fun sharedUri(intent: Intent?): Uri? {
            if (intent?.action != Intent.ACTION_SEND) return null
            val stream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            return stream ?: intent.data
        }
    }
}
