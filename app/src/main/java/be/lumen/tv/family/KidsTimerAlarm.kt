package be.lumen.tv.family

import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import be.lumen.tv.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fin du minuteur enfant quand Lumen n'est pas à l'écran (app ou entrée HDMI ouverte) : une alarme ouvre
 * directement MainActivity avec [MainActivity.OPEN_TIMER_DONE], qui affiche « C'est fini ! ».
 *
 * Android 10+ limite l'ouverture d'une activité depuis l'arrière-plan : elle reste permise ici parce que l'alarme
 * est une PendingIntent créée par Lumen et que Lumen a un service lié par le système (remappeur d'accessibilité),
 * ou sans condition sur Android 9 (Sony AG9). Sans le remappeur sur Android 10+, l'écran apparaît au retour sur
 * Lumen. Alarme exacte si Android l'autorise (toujours sur Android 9 à 11), sinon à quelques minutes près.
 */
@Singleton
class KidsTimerAlarm @Inject constructor(@ApplicationContext private val context: Context) {

    private val alarms get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun schedule(endsAt: Long) {
        val manager = alarms ?: return
        val operation = pendingIntent()
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, operation)
            }
        }
    }

    fun cancel() {
        runCatching { alarms?.cancel(pendingIntent()) }
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_TIMER_DONE)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            PendingIntent.getActivity(context, REQUEST_CODE, intent, flags, options.toBundle())
        } else {
            PendingIntent.getActivity(context, REQUEST_CODE, intent, flags)
        }
    }

    private companion object {
        const val REQUEST_CODE = 9001
    }
}
