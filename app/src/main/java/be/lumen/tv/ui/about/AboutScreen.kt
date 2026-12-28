package be.lumen.tv.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.BuildConfig
import be.lumen.tv.MainViewModel
import be.lumen.tv.R
import be.lumen.tv.ui.TestTags
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.QrImage
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors

/** Adresses publiques (dépôt GitHub public) : politique de confidentialité et code source. */
object AboutLinks {
    const val PRIVACY = "https://github.com/Momo-ELb/lumen-tv/blob/main/PRIVACY.md"
    const val SOURCE = "https://github.com/Momo-ELb/lumen-tv"
}

/** À propos et confidentialité : version, politique de confidentialité (QR), rapports de plantage, licences. */
@Composable
fun AboutScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.ABOUT_SCREEN)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(
            title = stringResource(R.string.about_title),
            subtitle = stringResource(R.string.about_subtitle, BuildConfig.VERSION_NAME),
            onBack = onBack,
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(stringResource(R.string.about_privacy))
                QrCard(AboutLinks.PRIVACY, stringResource(R.string.about_privacy_title), stringResource(R.string.about_privacy_desc))
                SectionLabel(stringResource(R.string.about_diagnostics))
                ToggleRow(
                    title = stringResource(R.string.about_crash_reports),
                    subtitle = stringResource(R.string.about_crash_reports_desc),
                    checked = settings.crashReports,
                    onToggle = vm::setCrashReports,
                )
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(stringResource(R.string.about_licenses))
                Text(stringResource(R.string.about_licenses_desc), fontSize = 10.sp, color = LumenColors.Light)
                SectionLabel(stringResource(R.string.about_source))
                QrCard(AboutLinks.SOURCE, stringResource(R.string.about_source_title), stringResource(R.string.about_source_desc))
            }
        }
        Spacer(Modifier.height(10.dp))
        HintBar(stringResource(R.string.hint_back) to stringResource(R.string.common_close))
    }
}

@Composable
private fun QrCard(url: String, title: String, desc: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(10.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QrImage(url, Modifier.size(96.dp), sizePx = 384)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(desc, fontSize = 9.sp, color = LumenColors.Muted)
            Text(url.removePrefix("https://"), fontSize = 9.sp, color = LumenColors.Muted)
        }
    }
}
