package be.lumen.tv.ui.house

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import be.lumen.tv.R
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.model.HaAction
import be.lumen.tv.model.HaEntity
import java.util.Locale
import java.util.concurrent.TimeUnit

/** État lisible d'une entité : « Allumée », « Ouvert », « 21,5 °C »… (sinon l'état brut de Home Assistant). */
@Composable
fun stateLabel(entity: HaEntity): String {
    val res = when (entity.domain) {
        "scene" -> R.string.house_kind_scene
        "script" -> R.string.house_kind_script
        "button", "input_button" -> R.string.house_kind_button
        else -> when (entity.state) {
            "on" -> R.string.house_state_on
            "off" -> R.string.house_state_off
            "open", "opening" -> R.string.house_state_open
            "closed", "closing" -> R.string.house_state_closed
            "locked" -> R.string.house_state_locked
            "unlocked" -> R.string.house_state_unlocked
            "unavailable", "unknown" -> R.string.house_state_unavailable
            "playing" -> R.string.house_state_playing
            "paused", "idle" -> R.string.house_state_paused
            else -> null
        }
    }
    if (res != null) return stringResource(res)
    return if (entity.unit.isBlank()) entity.state else entity.state + " " + entity.unit
}

/** Ce que fait OK : « OK : éteindre », « OK : lancer », ou « lecture seule ». */
@Composable
fun actionLabel(entity: HaEntity): String {
    val verb = when (entity.action) {
        HaAction.TOGGLE -> if (entity.active) R.string.house_do_off else R.string.house_do_on
        HaAction.TURN_ON, HaAction.PRESS -> R.string.house_do_run
        HaAction.OPEN -> R.string.house_do_open
        HaAction.CLOSE -> R.string.house_do_close
        HaAction.LOCK -> R.string.house_do_lock
        HaAction.UNLOCK -> R.string.house_do_unlock
        HaAction.NONE -> return stringResource(R.string.house_read_only_short)
    }
    val text = stringResource(R.string.house_ok_action, stringResource(verb))
    return if (entity.risky) text + " · " + stringResource(R.string.house_pin_needed) else text
}

fun houseErrorRes(error: ServerError): Int = when (error) {
    ServerError.AUTH -> R.string.house_error_auth
    ServerError.NOT_FOUND -> R.string.house_error_not_found
    ServerError.NETWORK -> R.string.house_error_network
}

/** « 12:34 » ou « 1:02:03 » pour le minuteur. */
fun countdown(ms: Long): String {
    val total = TimeUnit.MILLISECONDS.toSeconds(ms + 999)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%d:%02d", m, sec)
}
