package be.lumen.tv.util

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ClockValue(val time: String, val date: String)

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val dateFormat: DateTimeFormatter = longDateFormat(Locale.getDefault())

/**
 * Jour et date dans l'ordre de la langue : « samedi 27 décembre », « zaterdag 27 december »,
 * « Saturday, December 27 ».
 */
fun longDateFormat(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)

private fun now(): ClockValue {
    val now = LocalDateTime.now()
    val date = dateFormat.format(now).replaceFirstChar { it.uppercase() }
    return ClockValue(timeFormat.format(now), date)
}

/** Horloge qui se met à jour chaque seconde (le texte ne change qu'à la minute). */
@Composable
fun rememberClock(): ClockValue {
    val state: State<ClockValue> = produceState(initialValue = now()) {
        while (true) {
            delay(1_000)
            val next = now()
            if (next != value) value = next
        }
    }
    return state.value
}
