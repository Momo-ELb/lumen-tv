package be.lumen.tv.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.PhoneProposal
import be.lumen.tv.model.SharedMedia
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.home.displayName
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage
import java.io.File

/** Nom affiché d'un élément du Dock (app ou dossier). */
@Composable
private fun itemLabel(key: String, settings: AppSettings, apps: Map<String, TvApp>): String? =
    when (val item = HomeItem.parse(key)) {
        is HomeItem.App -> apps[item.packageName]?.displayName(settings.custom(item.packageName))
        is HomeItem.Folder -> settings.homeLayout.folder(item.id)?.name?.ifBlank { stringResource(R.string.folder_default_name) }
        else -> null
    }

/** « Modifier l'accueil comme ceci ? » : proposition du téléphone, rien n'est changé sans Accepter. */
@Composable
fun ProposalDialog(
    proposal: PhoneProposal,
    settings: AppSettings,
    apps: List<TvApp>,
    onAccept: () -> Unit,
    onRefuse: () -> Unit,
) {
    val byPackage = remember(apps) { apps.associateBy { it.packageName } }
    val accept = remember { FocusRequester() }
    LaunchedEffect(proposal.id) { runCatching { accept.requestFocus() } }
    val before = settings.homeLayout.dock.items.mapNotNull { itemLabel(it.serialize(), settings, byPackage) }
    val after = settings.homeLayout.reorderDock(proposal.dockOrder).dock.items.mapNotNull { itemLabel(it.serialize(), settings, byPackage) }
    val rowApps = proposal.newRowApps.mapNotNull { pkg -> byPackage[pkg]?.displayName(settings.custom(pkg)) }

    OverlayScrim(Modifier.testTag(TestTags.PROPOSAL)) {
        Column(
            Modifier
                .width(420.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.proposal_kicker).uppercase(), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Muted)
            Text(stringResource(R.string.proposal_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (proposal.changesDock) {
                Text(stringResource(R.string.proposal_dock), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(before.joinToString(" · "), fontSize = 10.sp, color = LumenColors.Muted, textDecoration = TextDecoration.LineThrough)
                Text(after.joinToString(" · "), fontSize = 10.sp, color = Color.White)
            }
            if (proposal.addsRow && rowApps.isNotEmpty()) {
                Text(stringResource(R.string.proposal_new_row, proposal.newRowTitle), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(stringResource(R.string.proposal_new_row_apps, rowApps.joinToString(", ")), fontSize = 10.sp, color = LumenColors.Light)
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(stringResource(R.string.proposal_accept), onClick = onAccept, primary = true, modifier = Modifier.focusRequester(accept))
                PillButton(stringResource(R.string.proposal_refuse), onClick = onRefuse)
            }
            if (settings.kidsMode && settings.kidsPin.isNotBlank()) {
                Text(stringResource(R.string.proposal_kids_pin), fontSize = 9.sp, color = LumenColors.Muted)
            }
        }
    }
}

/** « Utiliser dans Lumen TV » : image → fond, tuile ou garder ; vidéo → lire ou garder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedDialog(
    media: SharedMedia,
    settings: AppSettings,
    inputs: List<HdmiInput>,
    onWallpaper: () -> Unit,
    onTile: (String) -> Unit,
    onPlay: () -> Unit,
    onKeep: () -> Unit,
) {
    val first = remember { FocusRequester() }
    var choosingTile by rememberSaveable(media.path) { mutableStateOf(false) }
    LaunchedEffect(media.path, choosingTile) { runCatching { first.requestFocus() } }
    val res = LocalContext.current.resources
    val assigned = inputs.filter { settings.assignments.containsKey(it.inputId) }

    OverlayScrim(Modifier.testTag(TestTags.SHARED)) {
        Column(
            Modifier
                .width(360.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.share_kicker).uppercase(), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = LumenColors.Muted)
            Text(stringResource(R.string.share_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (!media.video) {
                AsyncImage(
                    model = File(media.path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .background(LumenColors.CardAlt, RoundedCornerShape(10.dp)),
                )
            }
            when {
                media.video -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(stringResource(R.string.share_play), onClick = onPlay, primary = true, modifier = Modifier.focusRequester(first))
                    PillButton(stringResource(R.string.share_keep_video), onClick = onKeep)
                }
                choosingTile -> {
                    Text(stringResource(R.string.share_choose_tile), fontSize = 11.sp, color = LumenColors.Light)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        assigned.forEachIndexed { index, input ->
                            val name = settings.assignments[input.inputId]?.displayName(res).orEmpty()
                            PillButton(
                                stringResource(R.string.capsule_input, input.portLabel, name),
                                onClick = { onTile(input.inputId) },
                                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            )
                        }
                    }
                }
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(stringResource(R.string.share_wallpaper), onClick = onWallpaper, primary = true, modifier = Modifier.focusRequester(first))
                    if (assigned.isNotEmpty()) PillButton(stringResource(R.string.share_tile), onClick = { choosingTile = true })
                    PillButton(stringResource(R.string.share_keep_photo), onClick = onKeep)
                }
            }
        }
    }
}
