package be.lumen.tv.data.content

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import be.lumen.tv.model.ContentCard
import be.lumen.tv.model.ContentChannel
import be.lumen.tv.model.ContentState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.net.URISyntaxException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Contenus que les apps publient pour l'écran d'accueil d'Android TV, lus dans le TvProvider :
 * « Reprendre » (Watch Next) et les rangées de contenu (chaînes de type preview).
 *
 * Le TvProvider ne montre à une app que ses propres lignes, sauf si elle a la permission
 * `READ_TV_LISTINGS` (dangereuse : demandée à l'écran, ou `adb shell pm grant`). Sans elle,
 * tout est vide et l'accueil propose d'autoriser l'accès.
 */
@Singleton
class TvContentRepository @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasAccess(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Tout lire d'un coup (sur IO) : Reprendre et les chaînes visibles avec leurs programmes. */
    suspend fun load(): ContentState = withContext(Dispatchers.IO) {
        if (!hasAccess()) return@withContext ContentState(access = false, loaded = true)
        val watchNext = query(WATCH_NEXT_URI, ContentCursors::watchNext)
            .sortedByDescending { it.lastEngagement }
        val channels = query(CHANNELS_URI, ContentCursors::previewChannels)
        val programs = query(PREVIEW_PROGRAMS_URI, ContentCursors::previewPrograms).groupBy { it.channelId }
        ContentState(
            access = true,
            watchNext = watchNext,
            channels = channels.map { it.copy(cards = programs[it.id].orEmpty()) },
            loaded = true,
        )
    }

    private fun <T> query(uri: Uri, read: (Cursor) -> List<T>): List<T> = try {
        // Le TvProvider refuse toute sélection sans l'accès complet : on lit tout et on filtre ici.
        context.contentResolver.query(uri, null, null, null, null)?.use(read).orEmpty()
    } catch (e: SecurityException) {
        Log.i(TAG, "Accès refusé à $uri", e)
        emptyList()
    } catch (e: IllegalArgumentException) {
        Log.i(TAG, "TvProvider absent ou ancien ($uri)", e)
        emptyList()
    }

    /** Signale tout changement dans le TvProvider (une app ajoute un épisode à Reprendre…). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = runCatching {
            context.contentResolver.registerContentObserver(ROOT_URI, true, observer)
        }.isSuccess
        awaitClose { if (registered) context.contentResolver.unregisterContentObserver(observer) }
    }

    /** Intent qui ouvre le programme dans son app ; null si l'app n'a pas donné de lien valide. */
    fun intentFor(card: ContentCard): Intent? {
        if (card.intentUri.isBlank()) return null
        return try {
            val intent = Intent.parseUri(card.intentUri, Intent.URI_INTENT_SCHEME)
            // Un lien de contenu ne doit ouvrir que l'app qui l'a publié, sans droits d'accès en plus.
            val target = intent.component?.packageName ?: intent.`package`
            if (target != null && target != card.packageName) return null
            if (target == null) intent.`package` = card.packageName
            intent.selector = null
            intent.flags = (intent.flags and GRANT_FLAGS.inv()) or Intent.FLAG_ACTIVITY_NEW_TASK
            intent
        } catch (e: URISyntaxException) {
            Log.i(TAG, "Lien de programme illisible pour ${card.packageName}", e)
            null
        }
    }

    companion object {
        private const val TAG = "TvContent"
        const val PERMISSION = "android.permission.READ_TV_LISTINGS"
        private const val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        const val ADB_GRANT = "adb shell pm grant be.lumen.tv android.permission.READ_TV_LISTINGS"
        private const val AUTHORITY = "android.media.tv"
        val ROOT_URI: Uri = Uri.parse("content://$AUTHORITY")
        val WATCH_NEXT_URI: Uri = Uri.parse("content://$AUTHORITY/watch_next_program")
        val CHANNELS_URI: Uri = Uri.parse("content://$AUTHORITY/channel")
        val PREVIEW_PROGRAMS_URI: Uri = Uri.parse("content://$AUTHORITY/preview_program")
    }
}

/**
 * Lecture des curseurs du TvProvider (colonnes de `android.media.tv.TvContract`, écrites en clair
 * pour que les tests puissent fournir les mêmes curseurs).
 */
object ContentCursors {
    const val ID = "_id"
    const val PACKAGE = "package_name"
    const val TITLE = "title"
    const val EPISODE_TITLE = "episode_title"
    const val SEASON = "season_display_number"
    const val EPISODE = "episode_display_number"
    const val POSTER = "poster_art_uri"
    const val THUMBNAIL = "thumbnail_uri"
    const val INTENT = "intent_uri"
    const val POSITION = "last_playback_position_millis"
    const val DURATION = "duration_millis"
    const val BROWSABLE = "browsable"
    const val LAST_ENGAGEMENT = "last_engagement_time_utc_millis"
    const val CHANNEL_ID = "channel_id"
    const val WEIGHT = "weight"
    const val TYPE = "type"
    const val DISPLAY_NAME = "display_name"
    const val TYPE_PREVIEW = "TYPE_PREVIEW"

    fun watchNext(c: Cursor): List<ContentCard> = rows(c) { card(it) }.filter { it.title.isNotBlank() }

    fun previewPrograms(c: Cursor): List<ContentCard> {
        val withWeight = rows(c) { r -> card(r)?.let { r.long(WEIGHT) to it } }
        return withWeight.filter { it.second.title.isNotBlank() }
            .sortedByDescending { it.first }
            .map { it.second }
    }

    fun previewChannels(c: Cursor): List<ContentChannel> = rows(c) { r ->
        if (r.string(TYPE) != TYPE_PREVIEW || r.int(BROWSABLE, 1) == 0) {
            null
        } else {
            ContentChannel(id = r.long(ID), packageName = r.string(PACKAGE), name = r.string(DISPLAY_NAME))
        }
    }.filter { it.packageName.isNotBlank() }

    private fun card(r: Cursor): ContentCard? {
        if (r.int(BROWSABLE, 1) == 0) return null
        return ContentCard(
            id = r.long(ID),
            packageName = r.string(PACKAGE),
            title = r.string(TITLE),
            episodeTitle = r.string(EPISODE_TITLE),
            season = r.string(SEASON),
            episode = r.string(EPISODE),
            imageUri = r.string(POSTER).ifBlank { r.string(THUMBNAIL) },
            intentUri = r.string(INTENT),
            positionMs = r.long(POSITION),
            durationMs = r.long(DURATION),
            lastEngagement = r.long(LAST_ENGAGEMENT),
            channelId = r.long(CHANNEL_ID),
        )
    }

    private fun <T> rows(c: Cursor, read: (Cursor) -> T?): List<T> {
        val result = ArrayList<T>()
        if (!c.moveToFirst()) return result
        do {
            read(c)?.let(result::add)
        } while (c.moveToNext())
        return result
    }

    private fun Cursor.index(column: String): Int = getColumnIndex(column)

    private fun Cursor.string(column: String): String {
        val i = index(column)
        return if (i < 0 || isNull(i)) "" else getString(i).orEmpty()
    }

    private fun Cursor.long(column: String): Long {
        val i = index(column)
        return if (i < 0 || isNull(i)) 0L else getLong(i)
    }

    private fun Cursor.int(column: String, default: Int): Int {
        val i = index(column)
        return if (i < 0 || isNull(i)) default else getInt(i)
    }
}
