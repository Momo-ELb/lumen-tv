package be.lumen.tv.ui.home

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppFolder
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.InputState
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.components.tileShape
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import java.io.File

/** Largeur d'une tuile d'app normale (16:9) ; une grande tuile fait 1,6 fois cette largeur. */
val AppTileWidth: Dp = 120.dp
val BigAppTileWidth: Dp = 192.dp

/** Nom affiché d'une app : celui choisi par l'utilisateur, sinon celui de l'app. */
fun TvApp.displayName(custom: AppCustom): String = custom.name.ifBlank { label }

/** Tuile d'une entrée HDMI : couleur de la marque, initiales, état, nom. 16:9. */
@Composable
fun SourceTile(
    input: HdmiInput,
    assignment: InputAssignment?,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 142.dp,
) {
    val type = assignment?.type ?: DeviceType.guessFromCec(input.cecDeviceName) ?: DeviceType.OTHER
    val unassigned = stringResource(R.string.input_unassigned)
    val res = LocalContext.current.resources
    val name = assignment?.displayName(res) ?: input.cecDeviceName ?: if (type == DeviceType.OTHER) unassigned else res.getString(type.labelRes)
    val color = if (assignment == null && type == DeviceType.OTHER) LumenColors.CardAlt else type.color
    val image = assignment?.imagePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    val description = "${input.portLabel} · $name" +
        if (locked) " · " + stringResource(R.string.menu_status_locked) else ""

    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .width(width)
            .height(width * 9 / 16)
            .semantics { contentDescription = description },
        container = color,
        glowColor = color,
    ) {
        if (image != null) {
            // Image choisie par l'utilisateur : elle remplit la tuile, seul un badge HDMI + état reste par-dessus.
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp)),
            )
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(input.portLabel, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                StateDot(input)
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(input.portLabel, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White)
                    Spacer(Modifier.weight(1f))
                    if (!locked) StateDot(input)
                }
                Text(
                    text = type.initials,
                    fontSize = (width.value * 0.23f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(name, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (locked) LockBadge(Modifier.align(Alignment.TopEnd))
    }
}

/** Petit point d'état : allumée / veille / débranchée. */
@Composable
fun StateDot(input: HdmiInput) {
    val (color, label) = when (input.state) {
        InputState.ON -> LumenColors.On to stringResource(R.string.input_state_on)
        InputState.STANDBY -> LumenColors.Standby to stringResource(R.string.input_state_standby)
        InputState.DISCONNECTED -> LumenColors.Off to stringResource(R.string.input_state_off)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

/** Cadenas en coin de tuile : l'app ou l'entrée demande le code parental. */
@Composable
fun LockBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(5.dp)
            .size(16.dp)
            .background(Color.Black.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(9.dp))
    }
}

/** Tuile en pointillés avec un « + » : assigner une entrée, ajouter une app, un widget… */
@Composable
fun AddTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    height: Dp = 80.dp,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier
            .width(width)
            .height(height),
        container = Color.Black.copy(alpha = 0.25f),
        contentColor = LumenColors.Light,
        borderInset = 2.dp,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .border(1.dp, LumenColors.BorderLight, RoundedCornerShape(10.dp))
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = LumenColors.Light, modifier = Modifier.size(14.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Light, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Tuile d'application : image perso, sinon bannière TV, sinon icône + nom. Forme, nom et couleur du nom
 * suivent la personnalisation de l'utilisateur ; un cadenas signale une app verrouillée.
 */
@Composable
fun AppTile(
    app: TvApp,
    custom: AppCustom,
    showBanner: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    width: Dp = AppTileWidth,
) {
    val shape = tileShape(custom.shape)
    val name = app.displayName(custom)
    val image = custom.imagePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    val lockedLabel = stringResource(R.string.locked_content_desc, name)
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .width(width)
            .height(width * 9 / 16)
            .semantics { contentDescription = if (locked) lockedLabel else name },
        shape = shape,
        container = LumenColors.Card.copy(alpha = 0.85f),
        glowColor = Color.White.copy(alpha = 0.4f),
        borderInset = 2.dp,
    ) {
        AppTileContent(app, custom, name, image, showBanner, width)
        if (locked) LockBadge(Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun BoxScope.AppTileContent(app: TvApp, custom: AppCustom, name: String, image: File?, showBanner: Boolean, width: Dp) {
    val labelColor = custom.labelColor?.let { Color(it) } ?: Color.White
    val model: Any? = image ?: app.banner.takeIf { showBanner }
    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (image != null && !custom.hideLabel) {
            Text(
                name,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (custom.hideLabel) Arrangement.Center else Arrangement.Start,
        ) {
            AsyncImage(model = app.icon, contentDescription = null, modifier = Modifier.size(width * 0.2f))
            if (!custom.hideLabel) {
                Spacer(Modifier.width(8.dp))
                Text(name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Tuile de dossier : aperçu 2×2 des icônes et nom du dossier. */
@Composable
fun FolderTile(
    folder: AppFolder,
    apps: List<TvApp>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    width: Dp = AppTileWidth,
) {
    val description = stringResource(R.string.folder_content_desc, folder.name)
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .width(width)
            .height(width * 9 / 16)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.Card.copy(alpha = 0.85f),
        glowColor = Color.White.copy(alpha = 0.4f),
        borderInset = 2.dp,
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                apps.take(4).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        pair.forEach { app ->
                            Box(
                                Modifier
                                    .size(width * 0.13f)
                                    .background(LumenColors.CardAlt, RoundedCornerShape(3.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(model = app.icon, contentDescription = null, modifier = Modifier.size(width * 0.1f))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(folder.name, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
