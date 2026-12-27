package be.lumen.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.tv.material3.Text
import be.lumen.tv.PinRequest
import be.lumen.tv.model.TvApp
import be.lumen.tv.ui.theme.LumenColors
import coil.compose.AsyncImage

/** Fond assombri commun aux fenêtres superposées ; le focus ne peut pas en sortir avec le D-pad. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OverlayScrim(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .focusGroup()
                .focusProperties { exit = { FocusRequester.Cancel } },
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

    OverlayScrim {
        Column(
            Modifier
                .width(260.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(request.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(if (i < request.input.length) Color.White else LumenColors.Border, CircleShape),
                    )
                }
            }

            Text(
                request.error ?: "Tape le code avec les chiffres de la télécommande",
                fontSize = 9.sp,
                color = if (request.error != null) LumenColors.Standby else LumenColors.Muted,
                textAlign = TextAlign.Center,
            )

            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("←", "0", "✕"))
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { c, key ->
                        val modifier = if (r == 0 && c == 0) Modifier.focusRequester(firstKey) else Modifier
                        FocusSurface(
                            onClick = {
                                when (key) {
                                    "←" -> onBackspace()
                                    "✕" -> onCancel()
                                    else -> onDigit(key.toInt())
                                }
                            },
                            modifier = modifier.size(width = 60.dp, height = 34.dp),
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

/** Menu contextuel d'une app (appui long) : ouvrir, favoris, déplacer, infos. */
@Composable
fun AppMenuOverlay(
    app: TvApp,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onInfo: () -> Unit,
    onClose: () -> Unit,
) {
    val firstItem = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstItem.requestFocus() } }

    OverlayScrim {
        Column(
            Modifier
                .width(300.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = app.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(app.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (isFavorite) "Favori · sur l'accueil" else "Pas dans les favoris", fontSize = 9.sp, color = LumenColors.Muted)
                }
            }
            Spacer(Modifier.height(4.dp))

            MenuItem("Ouvrir", onOpen, Modifier.focusRequester(firstItem))
            MenuItem(if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris", onToggleFavorite)
            if (isFavorite) {
                MenuItem("Déplacer vers la gauche", onMoveLeft)
                MenuItem("Déplacer vers la droite", onMoveRight)
            }
            MenuItem("Infos de l'application", onInfo)
            MenuItem("Fermer", onClose)
        }
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        container = LumenColors.CardAlt,
        scale = 1.02f,
        borderInset = 2.dp,
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}
