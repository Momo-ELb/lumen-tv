package be.lumen.tv.media

import android.service.notification.NotificationListenerService
import be.lumen.tv.data.media.NowPlayingRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Écouteur de notifications : Lumen ne lit aucune notification, ce service n'existe que parce
 * qu'Android exige un écouteur autorisé pour donner accès aux sessions média des autres apps
 * (mini-lecteur « Lecture en cours »).
 */
@AndroidEntryPoint
class LumenNotificationListener : NotificationListenerService() {

    @Inject
    lateinit var nowPlaying: NowPlayingRepository

    override fun onListenerConnected() {
        super.onListenerConnected()
        nowPlaying.refresh()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        nowPlaying.refresh()
    }
}
