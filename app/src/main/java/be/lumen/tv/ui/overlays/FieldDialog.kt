package be.lumen.tv.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.ui.FieldRequest
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.theme.LumenColors

/**
 * Saisie d'un texte long (clé d'API, adresse de serveur, mot de passe) : clavier de la TV, ou téléphone
 * via le QR code (onglet « Taper » de la page) — le texte reçu remplace le champ, on vérifie puis on enregistre.
 */
@Composable
fun FieldDialog(vm: MainViewModel, request: FieldRequest, upload: UploadState, phoneText: String?) {
    var value by remember(request) { mutableStateOf(TextFieldValue(request.value, TextRange(request.value.length))) }
    var focused by remember { mutableStateOf(false) }
    var reveal by remember(request) { mutableStateOf(!request.secret) }
    val field = remember { FocusRequester() }
    LaunchedEffect(request) { runCatching { field.requestFocus() } }
    LaunchedEffect(phoneText) { phoneText?.let { value = TextFieldValue(it, TextRange(it.length)) } }

    // Le serveur du téléphone ne tourne que pendant la saisie.
    LifecycleResumeEffect(request) {
        vm.startUploadServer(UploadTarget.FIELD)
        onPauseOrDispose { vm.stopUploadServer() }
    }

    OverlayScrim(Modifier.testTag(TestTags.FIELD_DIALOG)) {
        Row(
            Modifier
                .width(560.dp)
                .background(LumenColors.Card, RoundedCornerShape(12.dp))
                .padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(request.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                    cursorBrush = SolidColor(Color.White),
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (request.secret) KeyboardType.Password else KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { vm.saveField(value.text) }),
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
                if (request.hint.isNotBlank()) Text(request.hint, fontSize = 9.sp, color = LumenColors.Muted)
                if (phoneText != null) Text(stringResource(R.string.field_from_phone), fontSize = 9.sp, color = LumenColors.On)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(stringResource(R.string.action_save), onClick = { vm.saveField(value.text) }, primary = true)
                    if (request.secret) {
                        PillButton(stringResource(if (reveal) R.string.field_hide else R.string.field_show), onClick = { reveal = !reveal })
                    }
                    PillButton(stringResource(R.string.field_clear), onClick = { value = TextFieldValue("") })
                    PillButton(stringResource(R.string.action_cancel), onClick = { vm.closeField() })
                }
            }
            Column(Modifier.width(140.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (upload) {
                    is UploadState.Ready -> {
                        QrImage(text = upload.url, modifier = Modifier.size(120.dp))
                        Text(stringResource(R.string.field_phone_hint), fontSize = 9.sp, color = LumenColors.Light)
                        Text(upload.url, fontSize = 7.sp, color = LumenColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    is UploadState.Error -> Text(upload.message, fontSize = 9.sp, color = LumenColors.Standby)
                    UploadState.Stopped -> Text(stringResource(R.string.field_phone_off), fontSize = 9.sp, color = LumenColors.Muted)
                }
            }
        }
    }
}
