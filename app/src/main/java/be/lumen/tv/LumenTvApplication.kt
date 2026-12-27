package be.lumen.tv

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** Point d'entrée Hilt : les dépôts (data/) sont des singletons injectés. */
@HiltAndroidApp
class LumenTvApplication : Application()
