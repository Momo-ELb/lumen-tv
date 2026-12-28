package be.lumen.tv.ui.phone

import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.theme.LumenColors

private const val SEEK_MS = 10_000

/** Le VideoView créé par AndroidView (gardé hors de l'état Compose : pas d'écriture pendant la composition). */
private class PlayerHolder {
    var view: VideoView? = null
}

/**
 * Lecture plein écran d'une vidéo reçue (téléphone ou partage) avec le lecteur d'Android.
 * OK = lecture / pause, gauche / droite = 10 s en arrière / en avant, Retour = quitter.
 */
@Composable
fun VideoPlayerScreen(path: String, onDone: () -> Unit) {
    val player = remember { PlayerHolder() }
    var paused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val description = stringResource(R.string.video_player_label)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.VIDEO)
            .background(Color.Black)
            .semantics { contentDescription = description }
            .onKeyEvent { event ->
                val view = player.view ?: return@onKeyEvent false
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.MediaPlayPause, Key.Spacebar -> {
                        if (view.isPlaying) view.pause() else view.start()
                        paused = !view.isPlaying
                        true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        view.seekTo((view.currentPosition - SEEK_MS).coerceAtLeast(0))
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        view.seekTo(view.currentPosition + SEEK_MS)
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(focus)
            .focusable(),
    ) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    setOnPreparedListener { start() }
                    setOnCompletionListener { onDone() }
                    setOnErrorListener { _, _, _ ->
                        onDone()
                        true
                    }
                    setVideoPath(path)
                    player.view = this
                }
            },
            onRelease = {
                it.stopPlayback()
                player.view = null
            },
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center),
        )
        if (paused) {
            Text(
                stringResource(R.string.video_player_hint),
                fontSize = 11.sp,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .background(LumenColors.Card.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}
