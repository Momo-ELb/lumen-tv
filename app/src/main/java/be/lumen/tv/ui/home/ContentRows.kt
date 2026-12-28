package be.lumen.tv.ui.home

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.model.ContentCard
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.NowPlaying
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/** Sous-titre d'une carte : « S1 · E3 · Titre de l'épisode », sinon le nom de l'app. */
@Composable
fun contentSubtitle(card: ContentCard, appName: String): String {
    val parts = buildList {
        if (card.season.isNotBlank() && card.episode.isNotBlank()) {
            add(stringResource(R.string.content_season_episode, card.season, card.episode))
        } else if (card.episode.isNotBlank()) {
            add(stringResource(R.string.content_episode, card.episode))
        }
        if (card.episodeTitle.isNotBlank()) add(card.episodeTitle)
        if (appName.isNotBlank()) add(appName)
    }
    return parts.joinToString(" · ")
}

/** Initiales d'une app pour le badge des cartes (jamais de logo de marque). */
fun appInitials(name: String): String {
    val words = name.split(' ', '-', '.').filter { it.isNotBlank() }
    return when {
        words.size >= 2 -> (words[0].take(1) + words[1].take(1)).uppercase()
        words.size == 1 -> words[0].take(2).uppercase()
        else -> "?"
    }
}

/** Carte 16:9 d'un programme : image fournie par l'app, titre, sous-titre, avancement. */
@Composable
fun ContentTile(card: ContentCard, appName: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val subtitle = contentSubtitle(card, appName)
    val description = listOf(card.title, subtitle).filter { it.isNotBlank() }.joinToString(", ")
    FocusSurface(
        onClick = onClick,
        modifier = modifier
            .width(144.dp)
            .height(81.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
        glowColor = Color.White.copy(alpha = 0.25f),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (card.imageUri.isNotBlank()) {
                AsyncImage(model = card.imageUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
            )
            Text(
                appInitials(appName),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .padding(5.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 7.dp, end = 7.dp, bottom = if (card.progress != null) 9.dp else 6.dp),
            ) {
                Text(card.title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, fontSize = 9.sp, color = LumenColors.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            card.progress?.let { progress -> ProgressLine(progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 7.dp, vertical = 4.dp)) }
        }
    }
}

@Composable
private fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(1.dp)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(Color.White, RoundedCornerShape(1.dp)),
        )
    }
}

/** Rangée de cartes de contenu (Reprendre ou rangée d'une app). */
@Composable
fun ContentRow(
    title: String,
    chip: String?,
    cards: List<ContentCard>,
    appName: (String) -> String,
    onOpen: (ContentCard) -> Unit,
    modifier: Modifier = Modifier,
    empty: (@Composable () -> Unit)? = null,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(title, color = LumenColors.Light)
            if (chip != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    chip,
                    fontSize = 9.sp,
                    color = LumenColors.Light,
                    modifier = Modifier
                        .border(1.dp, LumenColors.Border, RoundedCornerShape(999.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (cards.isEmpty() && empty != null) {
            empty()
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            ) {
                items(cards, key = { it.key }) { card ->
                    ContentTile(card, appName(card.packageName), onClick = { onOpen(card) })
                }
            }
        }
    }
}

/** « Reprendre » sans la permission : explication, bouton Autoriser (fenêtre Android) et commande ADB. */
@Composable
fun ContentPermissionCard(onResult: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    Row(
        modifier
            .testTag(TestTags.CONTENT_PERMISSION)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .width(550.dp)
            .background(LumenColors.Card.copy(alpha = 0.86f), RoundedCornerShape(8.dp))
            .border(1.dp, LumenColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.content_permission_title), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.content_permission_body), fontSize = 9.sp, color = LumenColors.Light)
            Text(
                stringResource(R.string.content_permission_adb, TvContentRepository.ADB_GRANT),
                fontSize = 9.sp,
                color = LumenColors.Muted,
                fontFamily = FontFamily.Monospace,
            )
        }
        PillButton(
            text = stringResource(R.string.content_permission_allow),
            primary = true,
            onClick = { runCatching { launcher.launch(TvContentRepository.PERMISSION) }.onFailure { onResult(false) } },
        )
    }
}

/** Texte discret d'une rangée vide (« Rien à reprendre pour l'instant »). */
@Composable
fun EmptyRowText(text: String) {
    Text(text, fontSize = 10.sp, color = LumenColors.Muted, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
}

/** Mini-lecteur « Lecture en cours » : pochette, titre, avancement, précédent / lecture-pause / suivant. */
@Composable
fun MiniPlayer(
    media: NowPlaying,
    appName: String,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress by produceState(media.progressAt(SystemClock.elapsedRealtime()), media) {
        while (media.playing) {
            value = media.progressAt(SystemClock.elapsedRealtime())
            delay(1_000)
        }
        value = media.progressAt(SystemClock.elapsedRealtime())
    }
    Row(
        modifier
            .testTag(TestTags.NOW_PLAYING)
            .width(390.dp)
            .height(44.dp)
            .background(LumenColors.Card.copy(alpha = 0.82f), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(start = 5.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        FocusSurface(
            onClick = onOpen,
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(6.dp),
            container = LumenColors.Border,
        ) {
            val art = media.art
            if (art != null) {
                Image(art.asImageBitmap(), contentDescription = stringResource(R.string.now_playing_open), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(
                    appInitials(appName),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(media.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(appName, media.subtitle).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 9.sp,
                color = LumenColors.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            progress?.let { ProgressLine(it) }
        }
        if (media.canPrevious) MediaButton(MediaGlyph.PREVIOUS, stringResource(R.string.now_playing_previous), onPrevious)
        MediaButton(
            if (media.playing) MediaGlyph.PAUSE else MediaGlyph.PLAY,
            stringResource(if (media.playing) R.string.now_playing_pause else R.string.now_playing_play),
            onToggle,
            main = true,
        )
        if (media.canNext) MediaButton(MediaGlyph.NEXT, stringResource(R.string.now_playing_next), onNext)
    }
}

enum class MediaGlyph { PLAY, PAUSE, PREVIOUS, NEXT }

@Composable
private fun MediaButton(glyph: MediaGlyph, description: String, onClick: () -> Unit, main: Boolean = false) {
    val size = if (main) 30.dp else 26.dp
    FocusSurface(
        onClick = onClick,
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = description },
        shape = CircleShape,
        container = if (main) Color.White else LumenColors.CardAlt,
        scale = 1.1f,
        borderInset = 2.dp,
    ) {
        GlyphIcon(glyph, if (main) Color.Black else Color.White, Modifier.align(Alignment.Center).size(11.dp))
    }
}

/** Icônes de lecture dessinées (les icônes « core » de Compose n'ont pas pause / suivant). */
@Composable
fun GlyphIcon(glyph: MediaGlyph, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun triangle(left: Float, right: Float, pointRight: Boolean) {
            val path = Path().apply {
                if (pointRight) {
                    moveTo(left, 0f); lineTo(right, h / 2); lineTo(left, h)
                } else {
                    moveTo(right, 0f); lineTo(left, h / 2); lineTo(right, h)
                }
                close()
            }
            drawPath(path, color)
        }
        when (glyph) {
            MediaGlyph.PLAY -> triangle(w * 0.15f, w * 0.95f, pointRight = true)
            MediaGlyph.PAUSE -> {
                drawRect(color, topLeft = Offset(w * 0.15f, 0f), size = Size(w * 0.25f, h))
                drawRect(color, topLeft = Offset(w * 0.6f, 0f), size = Size(w * 0.25f, h))
            }
            MediaGlyph.NEXT -> {
                triangle(0f, w * 0.75f, pointRight = true)
                drawRect(color, topLeft = Offset(w * 0.8f, 0f), size = Size(w * 0.2f, h))
            }
            MediaGlyph.PREVIOUS -> {
                drawRect(color, topLeft = Offset(0f, 0f), size = Size(w * 0.2f, h))
                triangle(w * 0.25f, w, pointRight = false)
            }
        }
    }
}

/** Note envoyée depuis le téléphone ; appui long = effacer. */
@Composable
fun NoteCard(note: HomeNote, now: Long, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val minutes = ((note.expiresAt - now) / 60_000L).coerceAtLeast(1)
    val remaining = if (minutes >= 60) {
        stringResource(R.string.note_remaining_hours, ((minutes + 59) / 60).toInt())
    } else {
        stringResource(R.string.note_remaining_minutes, minutes.toInt())
    }
    val header = if (note.author.isBlank()) stringResource(R.string.note_header, remaining) else stringResource(R.string.note_header_from, note.author, remaining)
    val description = header + " : " + note.text + ". " + stringResource(R.string.note_clear_hint)
    FocusSurface(
        onClick = {},
        onLongClick = onClear,
        modifier = modifier
            .testTag(TestTags.NOTE)
            .width(280.dp)
            .height(44.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(10.dp),
        container = LumenColors.Card.copy(alpha = 0.82f),
        scale = 1.03f,
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(LumenColors.Standby),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(header.uppercase(), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFDE68A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(note.text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
