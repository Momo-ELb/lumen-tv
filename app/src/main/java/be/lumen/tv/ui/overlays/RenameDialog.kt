package be.lumen.tv.ui.overlays

import be.lumen.tv.ui.TestTags
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.R
import be.lumen.tv.ui.RenameRequest
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.theme.LumenColors

/** Saisie d'un nom au clavier de la TV (ou d'un clavier Bluetooth). */
@Composable
fun RenameDialog(request: RenameRequest, onSubmit: (String?) -> Unit, onCancel: () -> Unit) {
    var value by remember(request) { mutableStateOf(TextFieldValue(request.initial, TextRange(request.initial.length))) }
    var focused by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    LaunchedEffect(request) { runCatching { field.requestFocus() } }

    OverlayScrim(Modifier.testTag(TestTags.RENAME)) {
        Column(
            Modifier
                .width(360.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(request.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit(value.text) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = request.title },
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(Color(0xFF0F0F12), RoundedCornerShape(6.dp))
                            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else LumenColors.Border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { inner() }
                },
            )
            Text(stringResource(R.string.rename_hint), fontSize = 9.sp, color = LumenColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(stringResource(R.string.action_save), onClick = { onSubmit(value.text) }, primary = true)
                if (request.allowReset) PillButton(stringResource(R.string.rename_reset), onClick = { onSubmit(null) })
                PillButton(stringResource(R.string.action_cancel), onClick = onCancel)
            }
        }
    }
}
