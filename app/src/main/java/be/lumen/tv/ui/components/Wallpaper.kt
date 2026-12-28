package be.lumen.tv.ui.components

import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Text
import be.lumen.tv.model.AlbumPlaylist
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.SurfaceStyle
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.ui.TestTags
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import java.io.File

/**
 * Fond d'écran v0.7 : image, vidéo muette en boucle ou diaporama, éventuellement encadré (mode Art),
 * assombri de [dimPercent] et flouté si [blur].
 */
@Composable
fun WallpaperBackdrop(
    source: BackdropSource,
    dimPercent: Int,
    blur: Boolean,
    art: ArtFrame? = null,
    modifier: Modifier = Modifier,
) {
    val frame = art?.takeIf { it.active }
    // Surfaces en verre : fond légèrement flouté (RenderEffect, Android 12+ ; sans effet sur la AG9).
    val glass = LumenColors.surfaces == SurfaceStyle.GLASS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val radius = when {
        blur -> 10.dp
        glass -> 6.dp
        else -> 0.dp
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        val caption = when (source) {
            is BackdropSource.Image -> source.image.caption
            is BackdropSource.Video -> source.caption
            else -> ""
        }
        val content: @Composable () -> Unit = {
            when (source) {
                BackdropSource.Empty -> Unit
                is BackdropSource.Image -> GalleryPicture(source.image, radius)
                is BackdropSource.Video -> VideoBackdrop(source.uri)
                is BackdropSource.Slideshow -> Slideshow(source, radius, frame)
            }
        }
        if (frame != null && source !is BackdropSource.Slideshow) ArtFramed(frame, caption, content) else content()
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = (dimPercent / 100f).coerceIn(0f, 1f))),
        )
    }
}

/** Ce que Coil charge : la donnée seule, ou une requête avec en-têtes (Immich, WebDAV). */
fun GalleryImage.model(context: Context): Any =
    if (headers.isEmpty()) {
        data
    } else {
        ImageRequest.Builder(context).data(data).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
    }

@Composable
private fun GalleryPicture(image: GalleryImage, blur: Dp) {
    val context = LocalContext.current
    AsyncImage(
        model = remember(image) { image.model(context) },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .then(if (blur > 0.dp) Modifier.blur(blur) else Modifier),
    )
}

/** Diaporama : change d'image toutes les [BackdropSource.Slideshow.intervalMs], en fondu. */
@Composable
private fun Slideshow(source: BackdropSource.Slideshow, blur: Dp, frame: ArtFrame?) {
    val current = rememberSlideshowImage(source.images, source.intervalMs, source.shuffle)
    Crossfade(targetState = current, animationSpec = tween(SLIDE_FADE_MS), label = "slideshow") { image ->
        if (image != null) {
            if (frame != null) ArtFramed(frame, image.caption) { GalleryPicture(image, blur) } else GalleryPicture(image, blur)
        }
    }
}

@Composable
fun rememberSlideshowImage(images: List<GalleryImage>, intervalMs: Long, shuffle: Boolean): GalleryImage? {
    val playlist = remember(images, shuffle) { AlbumPlaylist(images.size, shuffle) }
    var index by remember(playlist) { mutableIntStateOf(playlist.current) }
    LaunchedEffect(playlist, intervalMs) {
        while (true) {
            delay(intervalMs.coerceAtLeast(MIN_INTERVAL_MS))
            index = playlist.next()
        }
    }
    return images.getOrNull(index)
}

/**
 * Mode Art : passe-partout (pourcentage de la hauteur), baguette de couleur et plaque sous l'image.
 * Aucun visuel embarqué : tout est dessiné en couleurs unies.
 */
@Composable
fun ArtFramed(frame: ArtFrame, caption: String, content: @Composable () -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.ART_FRAME)
            .background(if (frame.matPercent > 0) frame.mat.color else Color.Black),
    ) {
        val matPad = maxHeight * (frame.matPercent / 100f)
        val border = if (frame.style == FrameStyle.NONE) 0.dp else maxHeight * FRAME_RATIO
        val showPlaque = frame.plaque && caption.isNotBlank()
        Column(
            Modifier
                .fillMaxSize()
                .padding(matPad),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (border > 0.dp) {
                            Modifier
                                .background(frame.style.color)
                                .border(1.dp, frame.style.edge)
                                .padding(border)
                                .border(1.dp, frame.style.edge)
                        } else {
                            Modifier
                        },
                    )
                    .clipToBounds(),
            ) { content() }
            if (showPlaque) {
                Spacer(Modifier.height(8.dp))
                Text(
                    caption,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                    color = Color(0xFFE8E2D6),
                    maxLines = 1,
                    modifier = Modifier
                        .background(Color(0xFF1F1F1F), RoundedCornerShape(2.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** Vidéo muette en boucle (Media3 ExoPlayer, piste audio désactivée), recadrée pour couvrir l'écran. */
@Composable
fun VideoBackdrop(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var videoSize by remember(uri) { mutableStateOf(IntSize.Zero) }
    val player = remember(uri) { createLoopPlayer(context, uri) { videoSize = it } }
    DisposableEffect(player) { onDispose { player.release() } }
    // En arrière-plan (entrée HDMI ouverte, app lancée) : pause, pour ne rien décoder pour rien.
    LifecycleResumeEffect(player) {
        player.play()
        onPauseOrDispose { player.pause() }
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag(TestTags.VIDEO_BACKDROP),
        contentAlignment = Alignment.Center,
    ) {
        val ratio = if (videoSize.width > 0 && videoSize.height > 0) videoSize.width.toFloat() / videoSize.height else 16f / 9f
        val screen = maxWidth / maxHeight
        val (w, h) = if (ratio > screen) (maxHeight * ratio) to maxHeight else maxWidth to (maxWidth / ratio)
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
            modifier = Modifier.requiredSize(w, h),
        )
    }
}

private fun createLoopPlayer(context: Context, uri: String, onSize: (IntSize) -> Unit): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ALL
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        addListener(
            object : Player.Listener {
                override fun onVideoSizeChanged(size: VideoSize) {
                    if (size.width > 0 && size.height > 0) onSize(IntSize(size.width, size.height))
                }

                override fun onPlayerError(error: PlaybackException) {
                    // Fichier illisible ou réseau absent : le fond reste noir, rien ne plante.
                }
            },
        )
        val media = if (uri.startsWith("/")) Uri.fromFile(File(uri)) else Uri.parse(uri)
        setMediaItem(MediaItem.fromUri(media))
        prepare()
        playWhenReady = true
    }

private const val SLIDE_FADE_MS = 1200
private const val MIN_INTERVAL_MS = 5_000L
private const val FRAME_RATIO = 0.022f
