package be.lumen.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.components.FocusSurface
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import java.io.File

/** Tuile d'une entrée HDMI : couleur de la marque, initiales, état, nom. 192×108 dp (16:9). */
@Composable
fun SourceTile(
    input: HdmiInput,
    assignment: InputAssignment?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 192.dp,
) {
    val type = assignment?.type ?: DeviceType.guessFromCec(input.cecDeviceName) ?: DeviceType.OTHER
    val name = assignment?.displayName ?: input.cecDeviceName ?: if (type == DeviceType.OTHER) "Non assignée" else type.label
    val color = if (assignment == null && type == DeviceType.OTHER) LumenColors.CardAlt else type.color
    val height = width * 9 / 16
    val image = assignment?.imagePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.width(width).height(height),
        container = color,
        glowColor = color,
    ) {
        if (image != null) {
            // Image choisie par l'utilisateur : elle remplit la tuile, seul un badge HDMI + état reste par-dessus.
            AsyncImage(
                model = image,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp)),
            )
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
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
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(input.portLabel, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White)
                    Spacer(Modifier.weight(1f))
                    StateDot(input)
                }
                Text(
                    text = type.initials,
                    fontSize = (width.value * 0.23f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(name, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Tuile "+" qui ouvre l'écran d'assignation. */
@Composable
fun AddSourceTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier
            .width(64.dp)
            .height(108.dp),
        container = Color.Black.copy(alpha = 0.25f),
        contentColor = LumenColors.Light,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .border(1.dp, LumenColors.BorderLight, RoundedCornerShape(10.dp))
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = LumenColors.Light, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(6.dp))
            Text("Assigner une entrée", fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Light, textAlign = TextAlign.Center)
        }
    }
}

/** Tuile d'application : bannière TV si disponible, sinon icône + nom. 101×57 dp. */
@Composable
fun AppTile(
    app: TvApp,
    showBanner: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 101.dp,
    isFavorite: Boolean = false,
) {
    val height = width * 9 / 16
    FocusSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.width(width).height(height),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.Card.copy(alpha = 0.85f),
        glowColor = Color.White.copy(alpha = 0.4f),
        borderInset = 2.dp,
    ) {
        if (showBanner && app.banner != null) {
            AsyncImage(
                model = app.banner,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = app.icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(app.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (isFavorite) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(6.dp)
                    .background(LumenColors.Standby, CircleShape),
            )
        }
    }
}

/** Tuile "Toutes les apps". */
@Composable
fun AllAppsTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier
            .width(101.dp)
            .height(57.dp),
        shape = RoundedCornerShape(8.dp),
        container = Color.Black.copy(alpha = 0.25f),
        contentColor = LumenColors.Light,
        borderInset = 2.dp,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .border(1.dp, LumenColors.BorderLight, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("Toutes les apps", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Light)
        }
    }
}
