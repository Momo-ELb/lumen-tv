package be.lumen.tv.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.home.GlyphIcon
import be.lumen.tv.ui.home.MediaGlyph
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import java.io.File

/**
 * « Depuis mon téléphone » : le serveur local tourne tant que l'écran est ouvert. Le téléphone envoie
 * des photos et des vidéos, une note pour l'accueil, ou propose un nouvel ordre du Dock / une rangée
 * (validation sur la TV).
 */
@Composable
fun PhoneScreen(vm: MainViewModel, onBack: () -> Unit) {
    val upload by vm.upload.collectAsState()
    val photosVersion by vm.uploadedVersion.collectAsState()
    val videosVersion by vm.videosVersion.collectAsState()
    val photos = remember(photosVersion) { vm.uploadedPhotos() }
    val videos = remember(videosVersion) { vm.videos() }
    val received = remember(photos, videos) {
        (photos.map { it to false } + videos.map { it to true }).sortedByDescending { it.first.lastModified() }
    }

    LifecycleResumeEffect(Unit) {
        vm.startUploadServer(UploadTarget.HUB)
        onPauseOrDispose { vm.stopUploadServer() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.PHONE)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.phone_title), subtitle = stringResource(R.string.phone_subtitle), onBack = onBack)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(150.dp)
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (val u = upload) {
                    is UploadState.Ready -> QrImage(u.url, Modifier.fillMaxSize())
                    is UploadState.Error -> Text(u.message, fontSize = 10.sp, color = Color.Black)
                    UploadState.Stopped -> Unit
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.phone_step_scan), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(stringResource(R.string.phone_step_tab), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(stringResource(R.string.phone_step_validate), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(stringResource(R.string.phone_same_network), fontSize = 10.sp, color = LumenColors.Muted)
                when (val u = upload) {
                    is UploadState.Ready -> {
                        Text(u.url.substringBefore("/?"), fontSize = 10.sp, color = LumenColors.Muted, fontFamily = FontFamily.Monospace)
                        if (u.received > 0) {
                            Text(pluralStringResource(R.plurals.phone_received, u.received, u.received), fontSize = 11.sp, color = LumenColors.On)
                        }
                    }
                    is UploadState.Error -> PillButton(stringResource(R.string.common_retry), onClick = { vm.stopUploadServer(); vm.startUploadServer(UploadTarget.HUB) })
                    UploadState.Stopped -> Unit
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel(stringResource(R.string.phone_received_title, received.size), color = LumenColors.Light)
        Spacer(Modifier.height(6.dp))
        if (received.isEmpty()) {
            Text(stringResource(R.string.phone_received_empty), fontSize = 11.sp, color = LumenColors.Muted)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                items(received, key = { it.first.absolutePath }) { (file, video) ->
                    ReceivedTile(
                        file = file,
                        video = video,
                        onClick = {
                            if (video) vm.playVideo(file) else vm.setWallpaper(WallpaperChoice.Uploaded(file.absolutePath))
                        },
                        onLongClick = { if (video) vm.deleteVideo(file) else vm.deleteUploaded(file) },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.phone_hint_ok),
            stringResource(R.string.hint_key_hold_ok) to stringResource(R.string.phone_hint_delete),
            stringResource(R.string.hint_back) to stringResource(R.string.common_close),
        )
    }
}

@Composable
private fun ReceivedTile(file: File, video: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val description = stringResource(if (video) R.string.phone_video_item else R.string.phone_photo_item)
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .width(128.dp)
            .height(72.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
    ) {
        if (video) {
            // Pas de vignette pour les vidéos (Coil sans module vidéo) : carte unie avec le symbole lecture.
            Box(
                Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                GlyphIcon(MediaGlyph.PLAY, Color.White, Modifier.size(12.dp))
            }
        } else {
            AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
