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

/** Formats de la langue en cours : recalculés quand la langue de la TV change (le processus, lui, reste en vie). */
private class Formats(val locale: Locale) {
    val time: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)
    val date: DateTimeFormatter = longDateFormat(locale)
}

@Volatile
private var formats = Formats(Locale.getDefault())

private fun currentFormats(): Formats {
    val locale = Locale.getDefault()
    return formats.takeIf { it.locale == locale } ?: Formats(locale).also { formats = it }
}

/**
 * Jour et date dans l'ordre de la langue : « samedi 27 décembre », « zaterdag 27 december »,
 * « Saturday, December 27 ».
 */
fun longDateFormat(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)

private fun now(): ClockValue {
    val now = LocalDateTime.now()
    val current = currentFormats()
    val date = current.date.format(now).replaceFirstChar { it.uppercase() }
    return ClockValue(current.time.format(now), date)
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
