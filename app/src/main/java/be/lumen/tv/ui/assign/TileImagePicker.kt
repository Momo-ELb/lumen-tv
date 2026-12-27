package be.lumen.tv.ui.assign

import be.lumen.tv.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class PickerTab(@StringRes val labelRes: Int) {
    PHONE(R.string.common_from_phone),
    TV(R.string.common_on_tv),
}

/**
 * Choix de l'image d'une tuile : envoyée depuis le téléphone (QR code, serveur local en mode tuile)
 * ou prise dans les images de la TV / d'une clé USB. Retour ferme la fenêtre (BackHandler de l'écran).
 */
@Composable
fun TileImagePicker(vm: MainViewModel, onPick: (String) -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(PickerTab.PHONE) }
    val upload by vm.upload.collectAsState()
    val received by vm.receivedTileImage.collectAsState()
    val version by vm.tileImagesVersion.collectAsState()

    // Une image arrive du téléphone : elle est choisie directement.
    LaunchedEffect(received) {
        received?.let {
            vm.consumeReceivedTileImage()
            onPick(it)
        }
    }

    if (tab == PickerTab.PHONE) {
        LifecycleResumeEffect(Unit) {
            vm.startUploadServer(UploadTarget.TILE)
            onPauseOrDispose { vm.stopUploadServer() }
        }
    }

    var tileImages by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(version) { tileImages = withContext(Dispatchers.IO) { vm.tileImages() } }

    // Images de la TV : permission de lecture puis MediaStore.
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    var localImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    LaunchedEffect(hasPermission, tab) {
        if (hasPermission && tab == PickerTab.TV) localImages = withContext(Dispatchers.IO) { vm.localImages() }
    }

    val firstTab = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstTab.requestFocus() } }

    OverlayScrim(Modifier.testTag(TestTags.TILE_PICKER)) {
        Column(
            Modifier
                .width(780.dp)
                .height(450.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.tile_image), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.tile_picker_hint), fontSize = 9.sp, color = LumenColors.Muted)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerTab.values().forEachIndexed { index, t ->
                    PillButton(
                        text = stringResource(t.labelRes),
                        selected = tab == t,
                        onClick = { tab = t },
                        modifier = if (index == 0) Modifier.focusRequester(firstTab) else Modifier,
                    )
                }
            }

            when (tab) {
                PickerTab.PHONE -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(LumenColors.CardAlt, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (val state = upload) {
                            is UploadState.Ready -> {
                                QrImage(text = state.url, modifier = Modifier.size(104.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(stringResource(R.string.tile_step1), fontSize = 11.sp, color = Color.White)
                                    Text(stringResource(R.string.tile_step2), fontSize = 11.sp, color = Color.White)
                                    Text(stringResource(R.string.tile_step3), fontSize = 11.sp, color = Color.White)
                                    Text(state.url, fontSize = 8.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            is UploadState.Error -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.message, fontSize = 11.sp, color = LumenColors.Standby)
                                PillButton(text = stringResource(R.string.common_retry), onClick = { vm.startUploadServer(UploadTarget.TILE) })
                            }
                            UploadState.Stopped -> PillButton(
                                text = stringResource(R.string.tile_restart),
                                primary = true,
                                onClick = { vm.startUploadServer(UploadTarget.TILE) },
                            )
                        }
                    }
                    if (tileImages.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.tile_already_sent))
                        ImageGrid(models = tileImages, onPick = { model -> onPick((model as File).absolutePath) })
                    }
                }
                PickerTab.TV -> {
                    if (!hasPermission) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.tile_permission), fontSize = 10.sp, color = LumenColors.Muted)
                            PillButton(text = stringResource(R.string.common_allow_images), primary = true, onClick = { permissionLauncher.launch(permission) })
                        }
                    } else if (localImages.isEmpty()) {
                        Text(stringResource(R.string.tile_empty), fontSize = 10.sp, color = LumenColors.Muted)
                    } else {
                        ImageGrid(
                            models = localImages,
                            onPick = { model -> vm.importTileImage(model as Uri) { path -> path?.let(onPick) } },
                        )
                    }
                }
            }
        }
    }
}

/** Grille de vignettes 16:9 (File ou Uri), 5 colonnes. */
@Composable
private fun ImageGrid(models: List<Any>, onPick: (Any) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(models, key = { it.toString() }) { model ->
            FocusSurface(
                onClick = { onPick(model) },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                shape = RoundedCornerShape(8.dp),
                container = LumenColors.CardAlt,
                scale = 1.05f,
                borderInset = 2.dp,
            ) {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
    }
}
