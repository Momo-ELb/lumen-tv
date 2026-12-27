package be.lumen.tv.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import be.lumen.tv.ui.TestTags
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import be.lumen.tv.BuildConfig
import be.lumen.tv.MainViewModel
import be.lumen.tv.ui.Screen
import be.lumen.tv.ui.components.HintBar
import be.lumen.tv.ui.components.PillButton
import be.lumen.tv.ui.components.ScreenHeader
import be.lumen.tv.ui.components.SectionLabel
import be.lumen.tv.ui.components.SettingRow
import be.lumen.tv.ui.components.ToggleRow
import be.lumen.tv.ui.theme.LumenColors

/** Réglages rapides : raccourcis système + options du launcher. */
@Composable
fun QuickSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val inputs by vm.inputs.collectAsState()
    val weather by vm.weather.collectAsState()
    val context = LocalContext.current

    fun open(action: String) {
        runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    val assignedSummary = inputs.mapNotNull { settings.assignments[it.inputId]?.type?.initials }
        .ifEmpty { listOf("aucune assignée") }
        .joinToString(" · ")

    Column(
        Modifier
            .fillMaxSize()
            .testTag(TestTags.SETTINGS)
            .background(Color.Black)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(title = "Réglages rapides", subtitle = "Raccourcis système et options du launcher.", onBack = onBack)
        Spacer(Modifier.height(16.dp))

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // ---- Colonne gauche : système ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel("Téléviseur")
                SettingRow(title = "Wi-Fi", subtitle = "Réseau et connexion", onClick = { open(Settings.ACTION_WIFI_SETTINGS) }) { Chevron() }
                SettingRow(title = "Bluetooth", subtitle = "Manettes, casques, télécommandes", onClick = { open(Settings.ACTION_BLUETOOTH_SETTINGS) }) { Chevron() }
                SettingRow(title = "Son", subtitle = "Sortie audio et volume", onClick = { open(Settings.ACTION_SOUND_SETTINGS) }) { Chevron() }
                SettingRow(title = "Affichage", subtitle = "Image, mode Jeu, HDMI", onClick = { open(Settings.ACTION_DISPLAY_SETTINGS) }) { Chevron() }
                SettingRow(title = "Écran de veille", subtitle = "Choisir « Lumen TV » pour réutiliser ton fond d'écran", onClick = { open(Settings.ACTION_DREAM_SETTINGS) }) { Chevron() }
                SettingRow(title = "Tous les paramètres Android TV", subtitle = null, onClick = { open(Settings.ACTION_SETTINGS) }) { Chevron() }

                Spacer(Modifier.height(6.dp))
                SectionLabel("Lumen TV")
                SettingRow(title = "Entrées HDMI", subtitle = assignedSummary, onClick = { vm.navigate(Screen.Assign(null)) }) { Chevron() }
                SettingRow(title = "Décoration", subtitle = "Fond d'écran, assombrissement, rotation", onClick = { vm.navigate(Screen.Decoration) }) { Chevron() }
                SettingRow(
                    title = "Touches de la télécommande",
                    subtitle = when (val n = settings.keyMappings.count { it.isActive }) {
                        0 -> "Remapper Home, les touches de couleur, Input…"
                        1 -> "1 touche remappée"
                        else -> "$n touches remappées"
                    },
                    onClick = { vm.navigate(Screen.Remap) },
                ) { Chevron() }
                WeatherCityRow(
                    city = settings.weatherCity,
                    status = weather?.let { "${it.temperatureC} °C à ${it.place}" } ?: "Météo indisponible (connexion ou ville inconnue)",
                    onApply = { vm.setWeatherCity(it) },
                )
            }

            // ---- Colonne droite : options ----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel("Options")
                ToggleRow(
                    title = "Mode enfants",
                    subtitle = if (settings.kidsPin.isBlank()) "Favoris uniquement, entrées masquées cachées · un code sera demandé"
                    else "Favoris uniquement, entrées masquées cachées · code requis pour quitter",
                    checked = settings.kidsMode,
                    onToggle = { vm.requestKidsMode(it) },
                )
                SettingRow(
                    title = if (settings.kidsPin.isBlank()) "Définir le code parental" else "Modifier le code parental",
                    subtitle = "4 chiffres, tapés avec la télécommande",
                    onClick = { vm.changePin() },
                ) { Chevron() }
                if (settings.kidsPin.isNotBlank()) {
                    SettingRow(title = "Supprimer le code parental", subtitle = "Désactive aussi le mode enfants", onClick = { vm.removePin() }) { Chevron() }
                }
                ToggleRow(
                    title = "Protection OLED",
                    subtitle = "Atténuation et pixel shift après 2 min sans télécommande",
                    checked = settings.oledProtection,
                    onToggle = { vm.setOledProtection(it) },
                )
                ToggleRow(
                    title = "Bannières des apps",
                    subtitle = "Désactivé : tuiles sobres avec icône et nom",
                    checked = settings.appBanners,
                    onToggle = { vm.setAppBanners(it) },
                )
                ToggleRow(
                    title = "Afficher aussi les apps non TV",
                    subtitle = "Apps installées en sideload que le launcher Google cache",
                    checked = settings.showNonLeanback,
                    onToggle = { vm.setShowNonLeanback(it) },
                )

                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(LumenColors.Card, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                ) {
                    Text("Lumen TV ${BuildConfig.VERSION_NAME}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(
                        "Touches 1–4 de la télécommande = HDMI 1–4 depuis l'accueil. Appui long sur une tuile = modifier. Appui long sur une app = favoris, déplacer, infos.",
                        fontSize = 9.sp,
                        color = LumenColors.Muted,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HintBar("OK" to "Ouvrir", "Retour" to "Fermer")
    }
}

@Composable
private fun Chevron() {
    Text("›", fontSize = 16.sp, color = LumenColors.Muted, modifier = Modifier.width(10.dp))
}

/** Ville pour la météo : champ texte + bouton Appliquer. */
@Composable
private fun WeatherCityRow(city: String, status: String, onApply: (String) -> Unit) {
    var value by remember(city) { mutableStateOf(city) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(LumenColors.Card, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Ville pour la météo", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(status, fontSize = 9.sp, color = LumenColors.Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onApply(value) }),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(Color(0xFF0F0F12), RoundedCornerShape(6.dp))
                            .border(1.dp, LumenColors.Border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) Text("Ex. Bruxelles, Anvers, Liège", fontSize = 11.sp, color = LumenColors.Muted)
                        inner()
                    }
                },
            )
            PillButton(text = "Appliquer", onClick = { onApply(value) })
        }
    }
}
