package be.lumen.tv.ui.components

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.PinRequest
import be.lumen.tv.ui.theme.LumenColors

/** Fond assombri commun aux fenêtres superposées ; le focus ne peut pas en sortir avec le D-pad. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OverlayScrim(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } },
        ) {
            content()
        }
    }
}

/** Saisie du code PIN à 4 chiffres : pavé à l'écran, chiffres de la télécommande acceptés aussi. */
@Composable
fun PinDialog(
    request: PinRequest,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onCancel: () -> Unit,
) {
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }
    val entered = stringResource(R.string.pin_digits_entered, request.input.length)

    OverlayScrim(Modifier.testTag(TestTags.PIN)) {
        Column(
            Modifier
                .width(260.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(request.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)

            Row(
                Modifier.semantics { contentDescription = entered },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(if (i < request.input.length) Color.White else LumenColors.Border, CircleShape),
                    )
                }
            }

            Text(
                request.error ?: stringResource(R.string.pin_hint),
                fontSize = 9.sp,
                color = if (request.error != null) LumenColors.Standby else LumenColors.Muted,
                textAlign = TextAlign.Center,
            )

            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("←", "0", "✕"))
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { c, key ->
                        val modifier = if (r == 0 && c == 0) Modifier.focusRequester(firstKey) else Modifier
                        val keyLabel = when (key) {
                            "←" -> stringResource(R.string.pin_backspace)
                            "✕" -> stringResource(R.string.action_cancel)
                            else -> key
                        }
                        FocusSurface(
                            onClick = {
                                when (key) {
                                    "←" -> onBackspace()
                                    "✕" -> onCancel()
                                    else -> onDigit(key.toInt())
                                }
                            },
                            modifier = modifier
                                .size(width = 60.dp, height = 34.dp)
                                .semantics { contentDescription = keyLabel },
                            shape = RoundedCornerShape(8.dp),
                            container = LumenColors.CardAlt,
                            scale = 1.06f,
                            borderInset = 2.dp,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(key, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ligne de menu d'une fenêtre superposée (menu d'app, choix d'une rangée…). */
@Composable
fun OverlayMenuItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trailing: String? = null,
) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.weight(1f))
            if (trailing != null) Text(trailing, fontSize = 9.sp, color = LumenColors.Muted)
        }
    }
}
