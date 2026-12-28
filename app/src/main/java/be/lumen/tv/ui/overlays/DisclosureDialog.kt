package be.lumen.tv.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.ui.Disclosure
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.theme.LumenColors

/**
 * Déclaration visible avant un réglage Android sensible : séparée de toute autre information, affichée pendant
 * l'utilisation normale, avec ce que Lumen voit et garde, et un accord explicite (Accepter) ou un refus.
 */
@Composable
fun DisclosureDialog(kind: Disclosure, onAccept: () -> Unit, onRefuse: () -> Unit) {
    val accept = remember { FocusRequester() }
    LaunchedEffect(kind) { runCatching { accept.requestFocus() } }
    OverlayScrim(Modifier.testTag(TestTags.DISCLOSURE)) {
        Column(
            Modifier
                .width(520.dp)
                .background(LumenColors.Card, RoundedCornerShape(14.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionLabel(stringResource(R.string.disclosure_label))
            Text(stringResource(kind.title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(kind.why), fontSize = 11.sp, color = LumenColors.Light)
            Paragraph(stringResource(R.string.disclosure_sees), stringResource(kind.sees))
            Paragraph(stringResource(R.string.disclosure_keeps), stringResource(kind.keeps))
            Text(stringResource(kind.revoke), fontSize = 9.sp, color = LumenColors.Muted)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(stringResource(R.string.disclosure_accept), primary = true, modifier = Modifier.focusRequester(accept), onClick = onAccept)
                PillButton(stringResource(R.string.disclosure_refuse), onClick = onRefuse)
            }
        }
    }
}

@Composable
private fun Paragraph(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(text, fontSize = 10.sp, color = LumenColors.Light)
    }
}
