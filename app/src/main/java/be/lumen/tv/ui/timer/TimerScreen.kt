package be.lumen.tv.ui.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.data.device.BraviaCommand
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.OverlayScrim
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.house.countdown
import be.lumen.tv.ui.theme.LumenColors
import kotlinx.coroutines.delay

/** Temps restant, relu chaque seconde tant que le minuteur tourne. */
@Composable
fun rememberRemaining(timer: KidsTimer): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (timer.running) {
            now = System.currentTimeMillis()
            delay(TICK_MS)
        }
    }
    return timer.remainingMs(now)
}

/** Minuteur enfant : durée fixe, puis écran « C'est fini ! » ; démarrer, prolonger et arrêter demandent le code. */
@Composable
fun TimerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val timer = settings.kidsTimer
    val remaining = rememberRemaining(timer)
    var minutes by remember { mutableIntStateOf(timer.minutes) }

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.TIMER_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.timer_title), subtitle = stringResource(R.string.timer_subtitle), onBack = onBack)
        Spacer(Modifier.height(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (timer.running) {
                Text(countdown(remaining), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(stringResource(R.string.timer_running, timer.minutes), fontSize = 11.sp, color = LumenColors.Light)
                SectionLabel(stringResource(R.string.timer_extra))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KidsTimer.EXTRA.forEach { m -> PillButton(stringResource(R.string.timer_plus, m), onClick = { vm.extendTimer(m) }) }
                    PillButton(stringResource(R.string.timer_stop), onClick = vm::stopTimer)
                }
            } else {
                SectionLabel(stringResource(R.string.timer_duration))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KidsTimer.DURATIONS.forEach { m -> PillButton(stringResource(R.string.timer_minutes, m), selected = minutes == m, onClick = { minutes = m }) }
                }
                PillButton(stringResource(R.string.timer_start, minutes), primary = true, onClick = { vm.startTimer(minutes) })
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.timer_help), fontSize = 9.sp, color = LumenColors.Muted, modifier = Modifier.width(620.dp))
        }
        HintBar(
            stringResource(R.string.hint_key_ok) to stringResource(R.string.common_choose),
            stringResource(R.string.hint_back) to stringResource(R.string.all_apps_back_home),
        )
    }
}

/**
 * « C'est fini ! » par-dessus tout (sauf le code PIN). Retour ne la ferme pas ; « Temps en plus » et « Terminer »
 * demandent le code parental ; « Éteindre la TV » passe par le contrôle IP Bravia s'il est réglé.
 */
@Composable
fun TimerDoneOverlay(vm: MainViewModel, timer: KidsTimer, canStandby: Boolean) {
    val first = remember { FocusRequester() }
    var extra by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    OverlayScrim(Modifier.testTag(TestTags.TIMER_DONE)) {
        Column(
            Modifier
                .width(520.dp)
                .background(LumenColors.Card, RoundedCornerShape(16.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.timer_done_title), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.timer_done_text, timer.minutes), fontSize = 14.sp, color = LumenColors.Light, textAlign = TextAlign.Center)
            Text(stringResource(R.string.timer_done_play), fontSize = 12.sp, color = LumenColors.Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            if (extra == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canStandby) {
                        PillButton(stringResource(R.string.timer_done_standby), primary = true, modifier = Modifier.focusRequester(first), onClick = { vm.tvCommand(BraviaCommand.STANDBY) })
                        PillButton(stringResource(R.string.timer_done_more), onClick = { extra = 1 })
                    } else {
                        PillButton(stringResource(R.string.timer_done_more), primary = true, modifier = Modifier.focusRequester(first), onClick = { extra = 1 })
                    }
                    PillButton(stringResource(R.string.timer_done_end), onClick = vm::stopTimer)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KidsTimer.EXTRA.forEachIndexed { i, m ->
                        val mod = if (i == 0) Modifier.focusRequester(first) else Modifier
                        PillButton(stringResource(R.string.timer_plus, m), modifier = mod, onClick = { vm.extendTimer(m) })
                    }
                    PillButton(stringResource(R.string.common_back), onClick = { extra = 0 })
                }
                LaunchedEffect(extra) { runCatching { first.requestFocus() } }
            }
            Text(stringResource(R.string.timer_done_pin), fontSize = 9.sp, color = LumenColors.Muted)
        }
    }
}

private const val TICK_MS = 1_000L
