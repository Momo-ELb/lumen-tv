package be.lumen.tv.support

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import be.lumen.tv.data.content.ContentCursors as C
import be.lumen.tv.data.content.TvContentRepository
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * TvProvider fictif (autorité android.media.tv) : « Reprendre » de Netflix et YouTube, une chaîne YouTube
 * visible avec deux programmes, une chaîne masquée et une chaîne de télévision classique (ignorées).
 */
class FakeTvProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? =
        when (uri.lastPathSegment) {
            "watch_next_program" -> watchNext()
            "channel" -> channels()
            "preview_program" -> previewPrograms()
            else -> null
        }

    private fun watchNext() = MatrixCursor(
        arrayOf(C.ID, C.PACKAGE, C.TITLE, C.EPISODE_TITLE, C.SEASON, C.EPISODE, C.POSTER, C.INTENT, C.POSITION, C.DURATION, C.BROWSABLE, C.LAST_ENGAGEMENT),
    ).apply {
        addRow(arrayOf<Any?>(1L, Fixtures.NETFLIX, "Le Professeur", "Le retour", "1", "3", "https://example.org/prof.jpg", "intent:#Intent;action=android.intent.action.VIEW;package=${Fixtures.NETFLIX};end", 640_000L, 1_000_000L, 1, 2_000L))
        addRow(arrayOf<Any?>(2L, Fixtures.YOUTUBE, "Recette du couscous", null, null, null, "", "intent:#Intent;component=com.autre.app/.Main;end", 0L, 0L, 1, 3_000L))
        addRow(arrayOf<Any?>(3L, Fixtures.TOOLS, "Contenu d'une app masquée", null, null, null, "", "", 0L, 0L, 1, 1_000L))
        addRow(arrayOf<Any?>(4L, Fixtures.NETFLIX, "Retiré de l'accueil", null, null, null, "", "", 0L, 0L, 0, 9_000L))
    }

    private fun channels() = MatrixCursor(arrayOf(C.ID, C.PACKAGE, C.TYPE, C.DISPLAY_NAME, C.BROWSABLE)).apply {
        addRow(arrayOf<Any?>(CHANNEL_ID, Fixtures.YOUTUBE, C.TYPE_PREVIEW, "Pour vous", 1))
        addRow(arrayOf<Any?>(8L, Fixtures.PLEX, C.TYPE_PREVIEW, "Masquée", 0))
        addRow(arrayOf<Any?>(9L, "com.tv.tuner", "TYPE_DVB_T", "La Une", 1))
        addRow(arrayOf<Any?>(10L, Fixtures.PLEX, C.TYPE_PREVIEW, "Films de famille", 1))
    }

    private fun previewPrograms() = MatrixCursor(arrayOf(C.ID, C.PACKAGE, C.CHANNEL_ID, C.TITLE, C.THUMBNAIL, C.INTENT, C.WEIGHT, C.BROWSABLE)).apply {
        addRow(arrayOf<Any?>(11L, Fixtures.YOUTUBE, CHANNEL_ID, "Concert du nouvel an", "https://example.org/c.jpg", "", 1L, 1))
        addRow(arrayOf<Any?>(12L, Fixtures.YOUTUBE, CHANNEL_ID, "Promenade en forêt", "", "", 5L, 1))
        addRow(arrayOf<Any?>(13L, Fixtures.PLEX, 10L, "Vacances 2025", "", "", 1L, 1))
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    companion object {
        const val CHANNEL_ID = 7L

        /** Clé de la chaîne YouTube visible (HomeRow.channel). */
        val YOUTUBE_CHANNEL = "${Fixtures.YOUTUBE}/$CHANNEL_ID"

        /** Enregistre le fournisseur et accorde (ou non) READ_TV_LISTINGS à Lumen. */
        fun install(context: Context, granted: Boolean = true) {
            Robolectric.buildContentProvider(FakeTvProvider::class.java).create("android.media.tv")
            setAccess(context, granted)
        }

        fun setAccess(context: Context, granted: Boolean) {
            val app = shadowOf(context.applicationContext as android.app.Application)
            if (granted) app.grantPermissions(TvContentRepository.PERMISSION) else app.denyPermissions(TvContentRepository.PERMISSION)
        }
    }
}
