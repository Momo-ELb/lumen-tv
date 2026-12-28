package be.lumen.tv.util

import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Rapports de plantage (Firebase Crashlytics). Sans `google-services.json`, Firebase n'est pas initialisé :
 * rien n'est envoyé et l'option est sans effet.
 */
object CrashReporting {
    private const val TAG = "CrashReporting"

    fun setEnabled(enabled: Boolean) {
        runCatching { FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = enabled }
            .onFailure { Log.i(TAG, "Crashlytics absent de cette build") }
    }
}
