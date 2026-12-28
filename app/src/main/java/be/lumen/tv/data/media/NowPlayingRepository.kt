package be.lumen.tv.data.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import android.provider.Settings
import be.lumen.tv.media.LumenNotificationListener
import be.lumen.tv.model.NowPlaying
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * « Lecture en cours » : la session média de l'app qui joue (titre, pochette, commandes).
 * Android ne donne les sessions des autres apps qu'à un écouteur de notifications autorisé
 * ([LumenNotificationListener], accès accordé dans les réglages ou par ADB).
 */
@Singleton
class NowPlayingRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state

    private val _access = MutableStateFlow(false)
    val access: StateFlow<Boolean> = _access

    private val handler = Handler(Looper.getMainLooper())
    private val component = ComponentName(context, LumenNotificationListener::class.java)
    private var controllers: List<MediaController> = emptyList()
    private var registered = false

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = publish()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> bind(list.orEmpty()) }

    /**
     * L'écouteur de Lumen est-il autorisé ? Lu directement dans le réglage système (NotificationManagerCompat garde
     * une copie statique qui ne voit pas le retrait de l'accès quand le réglage devient vide).
     */
    fun hasAccess(): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, ENABLED_LISTENERS).orEmpty()
        return flat.split(':').mapNotNull { ComponentName.unflattenFromString(it) }.any { it.packageName == context.packageName }
    }

    /** À appeler au retour sur Lumen et quand l'écouteur se connecte : relit l'accès et les sessions. */
    fun refresh() {
        val granted = hasAccess()
        _access.value = granted
        if (!granted) {
            bind(emptyList())
            return
        }
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return
        try {
            if (!registered) {
                // Rappels sur le thread appelant (principal : refresh() vient de l'UI ou de l'écouteur).
                manager.addOnActiveSessionsChangedListener(sessionsListener, component)
                registered = true
            }
            bind(manager.getActiveSessions(component))
        } catch (e: SecurityException) {
            Log.i(TAG, "Sessions média non accessibles", e)
            bind(emptyList())
        }
    }

    private fun bind(list: List<MediaController>) {
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = list.filter { it.packageName != context.packageName }
        controllers.forEach { it.registerCallback(callback, handler) }
        publish()
    }

    /** La session qui joue, sinon la première en pause ou en chargement. */
    private fun current(): MediaController? {
        fun stateOf(c: MediaController) = c.playbackState?.state ?: PlaybackState.STATE_NONE
        return controllers.firstOrNull { stateOf(it) == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { stateOf(it) in ACTIVE_STATES }
    }

    private fun publish() {
        _state.value = current()?.let { from(it.packageName, it.metadata, it.playbackState) }
    }

    /** Tests : impose ce qu'affiche le mini-lecteur (les sessions média ne s'émulent pas sous Robolectric). */
    @VisibleForTesting
    internal fun showForTest(value: NowPlaying?) {
        _state.value = value
    }

    fun togglePlay() {
        val c = current() ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() {
        current()?.transportControls?.skipToNext()
    }

    fun previous() {
        current()?.transportControls?.skipToPrevious()
    }

    /** Ouvre l'app qui joue (sa page de lecture si elle en donne une). */
    fun open(): Boolean {
        val c = current() ?: return false
        val activity = c.sessionActivity
        if (activity != null && runCatching { activity.send() }.isSuccess) return true
        val launch = context.packageManager.getLeanbackLaunchIntentForPackage(c.packageName)
            ?: context.packageManager.getLaunchIntentForPackage(c.packageName)
            ?: return false
        return runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    companion object {
        private const val TAG = "NowPlaying"
        private const val ENABLED_LISTENERS = "enabled_notification_listeners"
        private val ACTIVE_STATES = setOf(
            PlaybackState.STATE_PAUSED,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
        )

        /** Commande ADB qui accorde l'accès aux notifications quand la TV n'a pas le réglage. */
        const val ADB_ALLOW = "adb shell cmd notification allow_listener be.lumen.tv/be.lumen.tv.media.LumenNotificationListener"

        /** Ce que l'accueil affiche d'une session ; null s'il n'y a rien de lisible. */
        fun from(packageName: String, metadata: MediaMetadata?, state: PlaybackState?): NowPlaying? {
            val title = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty()
                .ifBlank { metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty() }
            if (title.isBlank()) return null
            val subtitle = listOf(
                metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
                    .ifBlank { metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty() },
                metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            ).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            val actions = state?.actions ?: 0L
            return NowPlaying(
                packageName = packageName,
                title = title,
                subtitle = subtitle,
                playing = state?.state == PlaybackState.STATE_PLAYING,
                positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
                updatedAt = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
                speed = state?.playbackSpeed ?: 1f,
                canPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
                canNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
                art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            )
        }
    }
}
