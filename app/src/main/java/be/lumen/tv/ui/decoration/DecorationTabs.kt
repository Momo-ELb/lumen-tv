package be.lumen.tv.ui.decoration

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.data.LocalFolder
import be.lumen.tv.data.gallery.PexelsError
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.ArtFrame
import be.lumen.tv.model.FrameStyle
import be.lumen.tv.model.MatColor
import be.lumen.tv.model.ScreensaverSettings
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.ui.PexelsKind
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.home.GlyphIcon
import be.lumen.tv.ui.home.MediaGlyph
import be.lumen.tv.ui.theme.LumenColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ---- v0.7 : Pexels, vidéos du téléphone, album tournant, encadrement, veille ----------------

/** Thèmes proposés : libellé traduit, recherche envoyée en anglais (meilleurs résultats chez Pexels). */
private enum class PexelsTheme(@StringRes val labelRes: Int, val query: String) {
    NATURE(R.string.pexels_theme_nature, "nature"),
    SEA(R.string.pexels_theme_sea, "ocean"),
    MOUNTAINS(R.string.pexels_theme_mountains, "mountains"),
    CITY(R.string.pexels_theme_city, "city night"),
    ANIMALS(R.string.pexels_theme_animals, "animals"),
    SPACE(R.string.pexels_theme_space, "space"),
    FLOWERS(R.string.pexels_theme_flowers, "flowers"),
    WINTER(R.string.pexels_theme_winter, "winter"),
    ABSTRACT(R.string.pexels_theme_abstract, "abstract"),
}

/** Filtre de couleur de Pexels (valeur de l'API, pastille, nom lu par TalkBack). */
private enum class PexelsColor(val value: String, val color: Color, @StringRes val labelRes: Int) {
    GREEN("green", Color(0xFF16A34A), R.string.pexels_color_green),
    BLUE("blue", Color(0xFF2563EB), R.string.pexels_color_blue),
    TURQUOISE("turquoise", Color(0xFF14B8A6), R.string.pexels_color_turquoise),
    ORANGE("orange", Color(0xFFF59E0B), R.string.pexels_color_orange),
    RED("red", Color(0xFFDC2626), R.string.pexels_color_red),
    PINK("pink", Color(0xFFEC4899), R.string.pexels_color_pink),
    VIOLET("violet", Color(0xFF8B5CF6), R.string.pexels_color_violet),
    WHITE("white", Color(0xFFE5E7EB), R.string.pexels_color_white),
    BLACK("black", Color(0xFF111827), R.string.pexels_color_black),
}

@Composable
internal fun PexelsTab(vm: MainViewModel, settings: AppSettings) {
    val state by vm.pexels.collectAsState()
    val key = settings.pexelsKey
    LaunchedEffect(key) {
        if (key.isNotBlank() && state.page == 0 && !state.loading && state.error == null) vm.pexelsSearch()
    }
    if (key.isBlank()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(LumenColors.Card, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.pexels_key_title), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(stringResource(R.string.pexels_key_explain), fontSize = 10.sp, color = LumenColors.Light)
            PillButton(text = stringResource(R.string.pexels_key_enter), primary = true, onClick = vm::editPexelsKey)
            Text(stringResource(R.string.pexels_terms), fontSize = 9.sp, color = LumenColors.Muted)
        }
        return
    }
    val current = settings.wallpaper
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingRow(
                title = state.query.ifBlank { stringResource(R.string.pexels_search_placeholder) },
                subtitle = null,
                onClick = vm::editPexelsQuery,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted) }
            PillButton(
                text = stringResource(R.string.pexels_photos),
                selected = state.kind == PexelsKind.PHOTOS,
                onClick = { vm.pexelsSearch(kind = PexelsKind.PHOTOS) },
            )
            PillButton(
                text = stringResource(R.string.pexels_videos),
                selected = state.kind == PexelsKind.VIDEOS,
                onClick = { vm.pexelsSearch(kind = PexelsKind.VIDEOS) },
            )
            PillButton(text = stringResource(R.string.pexels_key_short), onClick = vm::editPexelsKey)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PexelsTheme.entries.forEach { theme ->
                PillButton(
                    text = stringResource(theme.labelRes),
                    selected = state.query == theme.query,
                    onClick = { vm.pexelsSearch(query = theme.query) },
                )
            }
            // Pexels ne filtre que les photos par couleur.
            if (state.kind == PexelsKind.PHOTOS) {
                PexelsColor.entries.forEach { c ->
                    ColorDot(
                        color = c.color,
                        label = stringResource(c.labelRes),
                        selected = state.color == c.value,
                        onClick = { vm.pexelsSearch(color = if (state.color == c.value) null else c.value) },
                    )
                }
            }
        }
        val empty = if (state.kind == PexelsKind.PHOTOS) state.photos.isEmpty() else state.videos.isEmpty()
        when {
            state.error != null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(pexelsErrorText(state.error)), fontSize = 10.sp, color = LumenColors.Standby)
                PillButton(text = stringResource(R.string.common_retry), onClick = { vm.pexelsSearch() })
            }
            state.loading && empty -> Text(stringResource(R.string.pexels_loading), fontSize = 10.sp, color = LumenColors.Muted)
            empty && state.page > 0 -> Text(stringResource(R.string.pexels_no_result), fontSize = 10.sp, color = LumenColors.Muted)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .testTag(TestTags.PEXELS_GRID),
        ) {
            if (state.kind == PexelsKind.PHOTOS) {
                items(state.photos, key = { "p${it.id}" }) { photo ->
                    PhotoTile(
                        model = photo.thumb,
                        label = photo.photographer,
                        selected = (current as? WallpaperChoice.Web)?.url == photo.full,
                        onClick = { vm.setPexelsPhoto(photo) },
                    )
                }
            } else {
                items(state.videos, key = { "v${it.id}" }) { video ->
                    PhotoTile(
                        model = video.thumb,
                        label = video.author,
                        selected = (current as? WallpaperChoice.Video)?.page == video.page,
                        onClick = { vm.setPexelsVideo(video) },
                    )
                }
            }
            if (state.hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PillButton(text = stringResource(if (state.loading) R.string.pexels_loading else R.string.pexels_more), onClick = vm::pexelsMore)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.pexels_attribution), fontSize = 9.sp, color = LumenColors.Muted)
            state.remaining?.let { Text(stringResource(R.string.pexels_remaining, it), fontSize = 9.sp, color = LumenColors.Muted) }
            state.downloading?.let {
                Text(stringResource(R.string.pexels_downloading, (it * 100).toInt()), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.On)
            }
        }
    }
}

@StringRes
private fun pexelsErrorText(error: PexelsError?): Int = when (error) {
    PexelsError.BAD_KEY -> R.string.pexels_error_key
    PexelsError.RATE_LIMIT -> R.string.pexels_error_rate
    else -> R.string.pexels_error_network
}

@Composable
private fun ColorDot(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .size(22.dp)
            .semantics { contentDescription = label },
        shape = CircleShape,
        container = color,
        scale = 1.15f,
        borderInset = 2.dp,
    ) {
        if (selected) Box(Modifier.fillMaxSize().border(2.dp, Color.White, CircleShape))
    }
}

/** Vidéos reçues du téléphone : OK = fond d'écran animé, appui long = supprimer. */
@Composable
internal fun PhoneVideos(vm: MainViewModel, videos: List<File>, current: WallpaperChoice) {
    if (videos.isEmpty()) return
    SectionLabel(stringResource(R.string.deco_received_videos))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(videos, key = { it.absolutePath }) { file ->
            VideoTile(
                name = file.name,
                selected = (current as? WallpaperChoice.Video)?.uri == file.absolutePath,
                onClick = { vm.setVideoWallpaper(file) },
                onLongClick = { vm.deleteVideo(file) },
            )
        }
    }
}

@Composable
private fun VideoTile(name: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val description = stringResource(R.string.deco_video_item, name)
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
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(MediaGlyph.PLAY, Color.White, Modifier.size(12.dp))
            Text(name, fontSize = 8.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
        }
        if (selected) Box(Modifier.fillMaxSize().border(2.dp, Color.White, RoundedCornerShape(8.dp)))
    }
}

/** Album tournant : source (téléphone, dossier de la TV, Immich, WebDAV), intervalle, ordre. */
@Composable
internal fun AlbumTab(vm: MainViewModel, settings: AppSettings, hasPermission: Boolean, onRequestPermission: () -> Unit) {
    val album = settings.album
    val images by vm.albumImages.collectAsState()
    val browse by vm.serverBrowse.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel(stringResource(R.string.album_source))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AlbumSource.entries.forEach { source ->
                PillButton(
                    text = stringResource(source.labelRes),
                    selected = album.source == source,
                    onClick = { if (album.source != source) vm.setAlbum(album.copy(source = source, folder = "", folderLabel = "")) },
                )
            }
        }
        when (album.source) {
            AlbumSource.PHONE_PHOTOS -> Text(stringResource(R.string.album_phone_hint), fontSize = 10.sp, color = LumenColors.Light)
            AlbumSource.TV_FOLDER -> TvFolders(vm, album, hasPermission, onRequestPermission)
            AlbumSource.IMMICH -> ImmichSection(vm, settings, browse)
            AlbumSource.WEBDAV -> DavSection(vm, settings, browse)
        }

        SectionLabel(stringResource(R.string.album_interval))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AlbumSettings.INTERVALS.forEach { minutes ->
                PillButton(
                    text = stringResource(R.string.common_minutes, minutes),
                    selected = album.intervalMinutes == minutes,
                    onClick = { vm.setAlbum(album.copy(intervalMinutes = minutes)) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton(text = stringResource(R.string.album_in_order), selected = !album.shuffle, onClick = { vm.setAlbum(album.copy(shuffle = false)) })
            PillButton(text = stringResource(R.string.album_shuffle), selected = album.shuffle, onClick = { vm.setAlbum(album.copy(shuffle = true)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val active = settings.wallpaper == WallpaperChoice.Album
            PillButton(
                text = stringResource(if (active) R.string.album_active else R.string.album_use),
                primary = !active,
                onClick = vm::useAlbumAsWallpaper,
            )
            Text(pluralStringResource(R.plurals.album_count, images.size, images.size), fontSize = 10.sp, color = LumenColors.Muted)
        }
    }
}

@Composable
private fun TvFolders(vm: MainViewModel, album: AlbumSettings, hasPermission: Boolean, onRequestPermission: () -> Unit) {
    if (!hasPermission) {
        Text(stringResource(R.string.deco_local_permission), fontSize = 9.sp, color = LumenColors.Muted)
        PillButton(text = stringResource(R.string.common_allow_images), primary = true, onClick = onRequestPermission)
        return
    }
    var folders by remember { mutableStateOf<List<LocalFolder>>(emptyList()) }
    LaunchedEffect(Unit) { folders = withContext(Dispatchers.IO) { vm.localFolders() } }
    if (folders.isEmpty()) {
        Text(stringResource(R.string.deco_local_empty), fontSize = 10.sp, color = LumenColors.Muted)
        return
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        folders.forEach { folder ->
            PillButton(
                text = stringResource(R.string.album_folder_count, folder.name, folder.count),
                selected = album.folder == folder.id,
                onClick = { vm.chooseTvFolder(folder) },
            )
        }
    }
}

@Composable
private fun ImmichSection(vm: MainViewModel, settings: AppSettings, browse: be.lumen.tv.ui.ServerBrowseState) {
    val immich = settings.servers.immich
    val notSet = stringResource(R.string.server_not_set)
    LinkRow(stringResource(R.string.immich_url), immich.url.ifBlank { notSet }, vm::editImmichUrl)
    LinkRow(stringResource(R.string.immich_key), if (immich.apiKey.isBlank()) notSet else MASK, vm::editImmichKey)
    if (!immich.configured) return
    PillButton(text = stringResource(R.string.immich_load_albums), onClick = { vm.loadImmichAlbums() })
    ServerStatus(browse)
    if (browse.immichAlbums.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            browse.immichAlbums.forEach { a ->
                PillButton(
                    text = stringResource(R.string.album_folder_count, a.name, a.count),
                    selected = settings.album.folder == a.id,
                    onClick = { vm.chooseImmichAlbum(a) },
                )
            }
        }
    } else if (settings.album.folderLabel.isNotBlank()) {
        Text(stringResource(R.string.album_current, settings.album.folderLabel), fontSize = 10.sp, color = LumenColors.Light)
    }
}

@Composable
private fun DavSection(vm: MainViewModel, settings: AppSettings, browse: be.lumen.tv.ui.ServerBrowseState) {
    val dav = settings.servers.webdav
    val notSet = stringResource(R.string.server_not_set)
    LinkRow(stringResource(R.string.dav_url), dav.url.ifBlank { notSet }, vm::editDavUrl)
    LinkRow(stringResource(R.string.dav_user), dav.user.ifBlank { notSet }, vm::editDavUser)
    LinkRow(stringResource(R.string.dav_password), if (dav.password.isBlank()) notSet else MASK, vm::editDavPassword)
    if (!dav.configured) return
    PillButton(text = stringResource(R.string.dav_browse), onClick = { vm.davOpen(settings.album.folder) })
    ServerStatus(browse)
    val listing = browse.dav
    if (listing != null) {
        Text(stringResource(R.string.dav_current, "/" + listing.path), fontSize = 10.sp, color = LumenColors.Light)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (listing.path.isNotEmpty()) {
                PillButton(text = stringResource(R.string.dav_up), onClick = { vm.davOpen(listing.path.substringBeforeLast('/', "")) })
            }
            listing.folders.forEach { f -> PillButton(text = f.name, onClick = { vm.davOpen(f.path) }) }
        }
        PillButton(
            text = pluralStringResource(R.plurals.dav_use_folder, listing.images.size, listing.images.size),
            primary = settings.album.source == AlbumSource.WEBDAV && settings.album.folder == listing.path,
            onClick = { vm.chooseDavFolder(listing.path) },
        )
    } else if (settings.album.folderLabel.isNotBlank()) {
        Text(stringResource(R.string.album_current, settings.album.folderLabel), fontSize = 10.sp, color = LumenColors.Light)
    }
}

@Composable
private fun ServerStatus(browse: be.lumen.tv.ui.ServerBrowseState) {
    when {
        browse.loading -> Text(stringResource(R.string.pexels_loading), fontSize = 10.sp, color = LumenColors.Muted)
        browse.error != null -> Text(
            stringResource(
                when (browse.error) {
                    ServerError.AUTH -> R.string.server_error_auth
                    ServerError.NOT_FOUND -> R.string.server_error_not_found
                    else -> R.string.server_error_network
                },
            ),
            fontSize = 10.sp,
            color = LumenColors.Standby,
        )
    }
}

@Composable
private fun LinkRow(title: String, value: String, onClick: () -> Unit) {
    SettingRow(title = title, subtitle = value, onClick = onClick) {
        Text(stringResource(R.string.pexels_search_edit), fontSize = 9.sp, color = LumenColors.Muted)
    }
}

/** Atelier d'encadrement (mode Art) : cadre, passe-partout, plaque ; sur le fond et / ou en veille. */
@Composable
internal fun FrameTab(vm: MainViewModel, art: ArtFrame) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel(stringResource(R.string.frame_title))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FrameStyle.entries.forEach { style ->
                PillButton(text = stringResource(style.labelRes), selected = art.style == style, onClick = { vm.setArt(art.copy(style = style)) })
            }
        }
        SectionLabel(stringResource(R.string.mat_title))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ArtFrame.MAT_STEPS.forEach { pct ->
                PillButton(
                    text = stringResource(R.string.common_percent, pct),
                    selected = art.matPercent == pct,
                    onClick = { vm.setArt(art.copy(matPercent = pct)) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MatColor.entries.forEach { mat ->
                PillButton(text = stringResource(mat.labelRes), selected = art.mat == mat, onClick = { vm.setArt(art.copy(mat = mat)) })
            }
        }
        ToggleRow(
            title = stringResource(R.string.frame_plaque),
            subtitle = stringResource(R.string.frame_plaque_desc),
            checked = art.plaque,
            onToggle = { vm.setArt(art.copy(plaque = it)) },
        )
        ToggleRow(
            title = stringResource(R.string.frame_on_wallpaper),
            subtitle = null,
            checked = art.onWallpaper,
            onToggle = { vm.setArt(art.copy(onWallpaper = it)) },
        )
        ToggleRow(
            title = stringResource(R.string.frame_on_screensaver),
            subtitle = null,
            checked = art.onScreensaver,
            onToggle = { vm.setArt(art.copy(onScreensaver = it)) },
        )
        Text(stringResource(R.string.frame_note), fontSize = 9.sp, color = LumenColors.Muted)
    }
}

/** Écran de veille : source, horloge, météo animée, horloge au repos, veille auto, aperçu. */
@Composable
internal fun ScreensaverTab(vm: MainViewModel, saver: ScreensaverSettings, videos: List<File>) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel(stringResource(R.string.saver_source))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreensaverSource.entries.forEach { source ->
                PillButton(text = stringResource(source.labelRes), selected = saver.source == source, onClick = { vm.setScreensaver(saver.copy(source = source)) })
            }
        }
        if (saver.source == ScreensaverSource.VIDEO) {
            if (videos.isEmpty()) {
                Text(stringResource(R.string.saver_no_video), fontSize = 10.sp, color = LumenColors.Muted)
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillButton(text = stringResource(R.string.saver_latest_video), selected = saver.video.isBlank(), onClick = { vm.setScreensaver(saver.copy(video = "")) })
                    videos.forEach { f ->
                        PillButton(text = f.name, selected = saver.video == f.absolutePath, onClick = { vm.setScreensaver(saver.copy(video = f.absolutePath)) })
                    }
                }
            }
        }
        ToggleRow(stringResource(R.string.saver_clock), null, saver.clock, onToggle = { vm.setScreensaver(saver.copy(clock = it)) })
        ToggleRow(
            stringResource(R.string.saver_weather),
            stringResource(R.string.saver_weather_desc),
            saver.weather,
            onToggle = { vm.setScreensaver(saver.copy(weather = it)) },
        )
        ToggleRow(
            stringResource(R.string.saver_idle_clock),
            stringResource(R.string.saver_idle_clock_desc),
            saver.idleClock,
            onToggle = { vm.setScreensaver(saver.copy(idleClock = it)) },
        )
        SectionLabel(stringResource(R.string.saver_auto))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreensaverSettings.AUTO_STEPS.forEach { minutes ->
                PillButton(
                    text = if (minutes == 0) stringResource(R.string.saver_auto_never) else stringResource(R.string.common_minutes, minutes),
                    selected = saver.autoMinutes == minutes,
                    onClick = { vm.setScreensaver(saver.copy(autoMinutes = minutes)) },
                )
            }
        }
        Text(stringResource(R.string.saver_auto_desc), fontSize = 9.sp, color = LumenColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(text = stringResource(R.string.saver_preview), primary = true, onClick = vm::startScreensaver)
            PillButton(text = stringResource(R.string.saver_android), onClick = vm::openDreamSettings)
        }
    }
}

private const val MASK = "••••••"
