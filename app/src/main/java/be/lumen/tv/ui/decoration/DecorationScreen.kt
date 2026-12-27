package be.lumen.tv.ui.decoration

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.tv.material3.Text
import androidx.lifecycle.compose.LifecycleResumeEffect
import be.lumen.tv.MainViewModel
import be.lumen.tv.UploadState
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WallpaperRotation
import be.lumen.tv.ui.components.Backdrop
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.util.rememberClock
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class DecoTab(val label: String) {
    SELECTION("Sélection · 10 photos"),
    PHONE("Depuis mon téléphone"),
    LOCAL("Sur la TV / USB"),
    NONE("Aucun fond · noir OLED"),
}

/** Écran Décoration : fond d'écran (catalogue, photos du téléphone, images locales) et options. */
@Composable
fun DecorationScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val upload by vm.upload.collectAsState()
    val uploadedVersion by vm.uploadedVersion.collectAsState()
    val context = LocalContext.current
    var tab by remember { mutableStateOf(DecoTab.SELECTION) }

    // Photos du téléphone : le serveur local ne tourne que pendant que l'onglet est affiché
    // (et s'arrête si Lumen TV passe en arrière-plan).
    if (tab == DecoTab.PHONE) {
        LifecycleResumeEffect(Unit) {
            vm.startUploadServer()
            onPauseOrDispose { vm.stopUploadServer() }
        }
    }
    var uploadedPhotos by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(uploadedVersion, tab) {
        if (tab == DecoTab.PHONE) uploadedPhotos = withContext(Dispatchers.IO) { vm.uploadedPhotos() }
    }

    // Images locales : permission de lecture puis MediaStore.
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    var localImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    LaunchedEffect(hasPermission, tab) {
        if (hasPermission && tab == DecoTab.LOCAL) localImages = withContext(Dispatchers.IO) { vm.localImages() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.DECORATION)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = "Décoration",
            subtitle = "Choisis le fond de l'accueil. L'image est assombrie pour garder les tuiles lisibles et s'atténue sur OLED.",
            onBack = onBack,
            trailing = { PillButton(text = "Appliquer", primary = true, onClick = onBack) },
        )

        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecoTab.values().forEach { t ->
                PillButton(text = t.label, selected = tab == t, onClick = { tab = t })
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // ---- Gauche : contenu de l'onglet ----
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    DecoTab.SELECTION -> SelectionTab(vm, settings.wallpaper)
                    DecoTab.PHONE -> PhoneTab(
                        vm = vm,
                        state = upload,
                        photos = uploadedPhotos,
                        current = settings.wallpaper,
                    )
                    DecoTab.LOCAL -> LocalTab(
                        vm = vm,
                        hasPermission = hasPermission,
                        images = localImages,
                        current = settings.wallpaper,
                        onRequestPermission = { permissionLauncher.launch(permission) },
                    )
                    DecoTab.NONE -> NoneTab(vm, settings.wallpaper)
                }
            }

            // ---- Droite : aperçu + options ----
            Column(
                Modifier
                    .width(232.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel("Aperçu de l'accueil")
                HomePreview(vm, settings.dimPercent, settings.blur)

                DimRow(value = settings.dimPercent, onChange = { vm.setDim(it) })

                ToggleRow(
                    title = "Flou léger",
                    subtitle = if (Build.VERSION.SDK_INT >= 31) null else "Disponible à partir d'Android 12",
                    checked = settings.blur,
                    onToggle = { vm.setBlur(it) },
                )

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(LumenColors.Card, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Changer d'image", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WallpaperRotation.values().forEach { r ->
                            PillButton(text = r.label, selected = settings.rotation == r, onClick = { vm.setRotation(r) })
                        }
                    }
                }

                ToggleRow(
                    title = "Protection OLED",
                    subtitle = "Atténuation et pixel shift après 2 min sans télécommande",
                    checked = settings.oledProtection,
                    onToggle = { vm.setOledProtection(it) },
                )

                SettingRowLink(
                    title = "Utiliser aussi en écran de veille",
                    subtitle = "Ouvre le réglage Android TV : choisis « Lumen TV »",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HintBar("OK" to "Choisir", "Retour" to "Revenir à l'accueil")
    }
}

// ---------------------------------------------------------------------------------------------
// Onglets
// ---------------------------------------------------------------------------------------------

@Composable
private fun SelectionTab(vm: MainViewModel, current: WallpaperChoice) {
    Column(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(vm.builtInWallpapers, key = { it.id }) { w ->
                PhotoTile(
                    model = w.url,
                    label = w.title,
                    selected = current == WallpaperChoice.BuiltIn(w.id),
                    onClick = { vm.setWallpaper(WallpaperChoice.BuiltIn(w.id)) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "10 photos libres de droits (Pexels) téléchargées à la première utilisation puis gardées en cache.",
            fontSize = 9.sp,
            color = LumenColors.Muted,
        )
    }
}

/** Envoi depuis le téléphone : QR code vers la page servie par la TV, puis photos reçues. */
@Composable
private fun PhoneTab(
    vm: MainViewModel,
    state: UploadState,
    photos: List<File>,
    current: WallpaperChoice,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(LumenColors.Card, RoundedCornerShape(8.dp))
                .padding(12.dp),
        ) {
            when (state) {
                is UploadState.Ready -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    QrImage(text = state.url, modifier = Modifier.size(118.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("1. Connecte ton téléphone au même Wi-Fi que la TV", fontSize = 11.sp, color = Color.White)
                        Text("2. Scanne ce code et choisis tes photos (Google Photos compris)", fontSize = 11.sp, color = Color.White)
                        Text("3. Elles apparaissent ici dès qu'elles arrivent", fontSize = 11.sp, color = Color.White)
                        Text(state.url, fontSize = 8.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (state.received > 0) {
                            Text(
                                if (state.received == 1) "1 photo reçue" else "${state.received} photos reçues",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LumenColors.On,
                            )
                        }
                    }
                }
                is UploadState.Error -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.message, fontSize = 11.sp, color = LumenColors.Standby)
                    PillButton(text = "Réessayer", onClick = { vm.stopUploadServer(); vm.startUploadServer() })
                }
                UploadState.Stopped -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Envoi depuis le téléphone en pause", fontSize = 11.sp, color = Color.White)
                    PillButton(text = "Relancer", primary = true, onClick = { vm.startUploadServer() })
                }
            }
        }

        if (photos.isNotEmpty()) {
            SectionLabel("Photos reçues · maintenir OK pour supprimer")
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(photos, key = { it.absolutePath }) { file ->
                    PhotoTile(
                        model = file,
                        label = null,
                        selected = current == WallpaperChoice.Uploaded(file.absolutePath),
                        onClick = { vm.setWallpaper(WallpaperChoice.Uploaded(file.absolutePath)) },
                        onLongClick = { vm.deleteUploaded(file) },
                    )
                }
            }
        } else {
            Text(
                "Le téléphone et la TV communiquent directement par ton Wi-Fi : aucun compte, rien ne passe par internet. L'envoi s'arrête dès que tu quittes cet onglet.",
                fontSize = 9.sp,
                color = LumenColors.Muted,
            )
        }
    }
}

@Composable
private fun LocalTab(
    vm: MainViewModel,
    hasPermission: Boolean,
    images: List<Uri>,
    current: WallpaperChoice,
    onRequestPermission: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!hasPermission) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(LumenColors.Card, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Images stockées dans la TV ou sur une clé USB", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Lumen TV a besoin de la permission de lecture des images pour les afficher ici.", fontSize = 9.sp, color = LumenColors.Muted)
                PillButton(text = "Autoriser l'accès aux images", primary = true, onClick = onRequestPermission)
            }
        } else if (images.isEmpty()) {
            Text("Aucune image trouvée dans la TV. Copie des photos dans le dossier Pictures ou branche une clé USB.", fontSize = 10.sp, color = LumenColors.Muted)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(images, key = { it.toString() }) { uri ->
                    PhotoTile(
                        model = uri,
                        label = null,
                        selected = current == WallpaperChoice.Local(uri.toString()),
                        onClick = { vm.setWallpaper(WallpaperChoice.Local(uri.toString())) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoneTab(vm: MainViewModel, current: WallpaperChoice) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Noir pur, le plus sûr pour une dalle OLED", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text("Aucune image de fond : seules les tuiles et l'horloge sont affichées.", fontSize = 9.sp, color = LumenColors.Muted)
        PillButton(
            text = if (current == WallpaperChoice.None) "Fond noir actif" else "Utiliser le fond noir",
            primary = current != WallpaperChoice.None,
            onClick = { vm.setWallpaper(WallpaperChoice.None) },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Éléments
// ---------------------------------------------------------------------------------------------

/** Vignette 16:9 d'une image (URL, Uri ou File) avec bord blanc si sélectionnée. */
@Composable
private fun PhotoTile(
    model: Any,
    label: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
        scale = 1.04f,
        borderInset = 2.dp,
    ) {
        AsyncImage(
            model = model,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp)),
        )
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, Color.White, RoundedCornerShape(8.dp)),
            )
        }
        if (label != null) {
            Text(
                text = if (selected) "$label · choisie" else label,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

/** Mini accueil : fond actuel + horloge + 4 tuiles. */
@Composable
private fun HomePreview(vm: MainViewModel, dim: Int, blur: Boolean) {
    val settings by vm.settings.collectAsState()
    val clock = rememberClock()
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, LumenColors.CardAlt, RoundedCornerShape(8.dp)),
    ) {
        Backdrop(model = vm.wallpaperModel(settings), dimPercent = dim, blur = blur)
        Text(clock.time, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(10.dp))
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            listOf("PS5" to LumenColors.Accent, "XSX" to Color(0xFF107C10), "SW2" to Color(0xFFE60012), "ATV" to Color(0xFF2C2C2E)).forEachIndexed { i, (txt, c) ->
                Box(
                    Modifier
                        .width(44.dp)
                        .height(25.dp)
                        .background(c, RoundedCornerShape(4.dp))
                        .then(if (i == 0) Modifier.border(1.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(txt, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SettingRowLink(title: String, subtitle: String, onClick: () -> Unit) {
    SettingRow(title = title, subtitle = subtitle, onClick = onClick) {
        Text("›", fontSize = 16.sp, color = LumenColors.Muted)
    }
}

/** Réglage de l'assombrissement par pas de 5 %. */
@Composable
private fun DimRow(value: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Assombrir l'image", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text("$value %", fontSize = 9.sp, color = LumenColors.Muted)
        }
        PillButton(text = "−", onClick = { onChange(value - 5) })
        Spacer(Modifier.width(6.dp))
        PillButton(text = "+", onClick = { onChange(value + 5) })
    }
}
