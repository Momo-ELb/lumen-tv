package be.lumen.tv.model

import android.graphics.Bitmap
import org.json.JSONObject

/**
 * Un programme proposé par une app à l'écran d'accueil d'Android TV : carte « Reprendre »
 * (Watch Next) ou carte d'une rangée de contenu (preview program d'une chaîne).
 */
data class ContentCard(
    val id: Long,
    val packageName: String,
    val title: String,
    val episodeTitle: String = "",
    val season: String = "",
    val episode: String = "",
    val imageUri: String = "",
    val intentUri: String = "",
    /** Position de lecture et durée (ms), 0 si l'app ne les donne pas. */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val lastEngagement: Long = 0,
    val channelId: Long = 0,
) {
    /** Avancement 0..1, ou null si l'app ne donne pas la durée. */
    val progress: Float?
        get() = if (durationMs > 0 && positionMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null

    val key: String get() = "$packageName/$id"
}

/** Une chaîne d'une app (rangée de contenu sur l'accueil Android TV) avec ses programmes. */
data class ContentChannel(
    val id: Long,
    val packageName: String,
    val name: String,
    val cards: List<ContentCard> = emptyList(),
) {
    /** Identifiant enregistré dans la mise en page (HomeRow.channel). */
    val key: String get() = "$packageName/$id"
}

/** Ce que Lumen sait des contenus des apps. */
data class ContentState(
    /** La permission de lire les programmes TV est accordée. */
    val access: Boolean = false,
    val watchNext: List<ContentCard> = emptyList(),
    val channels: List<ContentChannel> = emptyList(),
    val loaded: Boolean = false,
) {
    fun channel(key: String): ContentChannel? = channels.firstOrNull { it.key == key }
}

/** Note laissée sur l'accueil depuis le téléphone (une seule à la fois). */
data class HomeNote(val text: String, val author: String = "", val expiresAt: Long) {
    fun isActive(now: Long): Boolean = text.isNotBlank() && expiresAt > now

    fun toJson(): JSONObject = JSONObject().put("text", text).put("author", author).put("expiresAt", expiresAt)

    companion object {
        const val MAX_TEXT = 280
        const val MAX_AUTHOR = 40
        /** Durées proposées sur le téléphone, en heures (1 h à 3 jours). */
        val DURATIONS_HOURS = listOf(1, 3, 12, 24, 72)
        private const val HOUR_MS = 3_600_000L

        fun create(text: String, author: String, hours: Int, now: Long): HomeNote? {
            val clean = text.trim().take(MAX_TEXT)
            if (clean.isBlank()) return null
            val h = hours.coerceIn(DURATIONS_HOURS.first(), DURATIONS_HOURS.last())
            return HomeNote(clean, author.trim().take(MAX_AUTHOR), now + h * HOUR_MS)
        }

        fun fromJson(o: JSONObject?): HomeNote? {
            if (o == null) return null
            val text = o.optString("text").ifBlank { return null }
            return HomeNote(text, o.optString("author", ""), o.optLong("expiresAt", 0))
        }
    }
}

/**
 * Modifications de l'accueil proposées depuis le téléphone. Rien n'est appliqué avant
 * la validation sur la TV ([HomeLayout] reste inchangée tant que la proposition attend).
 */
data class PhoneProposal(
    val id: String,
    /** Nouvel ordre du Dock : clés [HomeItem.serialize]. Vide = pas de changement. */
    val dockOrder: List<String> = emptyList(),
    val newRowTitle: String = "",
    val newRowApps: List<String> = emptyList(),
) {
    val changesDock: Boolean get() = dockOrder.isNotEmpty()
    val addsRow: Boolean get() = newRowTitle.isNotBlank() && newRowApps.isNotEmpty()
    val isEmpty: Boolean get() = !changesDock && !addsRow

    /** Applique la proposition ; les apps inconnues ([installed]) sont ignorées. */
    fun applyTo(layout: HomeLayout, newRowId: String, installed: Set<String>): HomeLayout {
        var result = layout
        if (changesDock) result = result.reorderDock(dockOrder)
        val apps = newRowApps.filter { it in installed }.distinct()
        if (newRowTitle.isNotBlank() && apps.isNotEmpty()) {
            result = result.addRow(HomeRow(newRowId, RowKind.APPS, title = newRowTitle, items = apps.map { HomeItem.App(it) }))
        }
        return result
    }

    companion object {
        const val MAX_TITLE = 40
        private const val MAX_APPS = 30

        fun fromJson(id: String, o: JSONObject): PhoneProposal = PhoneProposal(
            id = id,
            dockOrder = o.optJSONArray("dock").strings().take(MAX_APPS),
            newRowTitle = o.optString("rowTitle", "").trim().take(MAX_TITLE),
            newRowApps = o.optJSONArray("rowApps").strings().take(MAX_APPS),
        )
    }
}

/** État d'une proposition, lu par le téléphone pendant qu'il attend. */
enum class ProposalStatus { PENDING, ACCEPTED, REFUSED, UNKNOWN }

/** Ce qui joue en ce moment dans une app (session média active). */
data class NowPlaying(
    val packageName: String,
    val title: String,
    val subtitle: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** Horloge `SystemClock.elapsedRealtime()` de la dernière position connue, et vitesse de lecture. */
    val updatedAt: Long = 0,
    val speed: Float = 1f,
    val canPrevious: Boolean = false,
    val canNext: Boolean = false,
    val art: Bitmap? = null,
) {
    fun positionAt(elapsedRealtime: Long): Long {
        if (!playing || updatedAt <= 0) return positionMs
        val pos = positionMs + ((elapsedRealtime - updatedAt) * speed).toLong()
        return if (durationMs > 0) pos.coerceIn(0, durationMs) else pos.coerceAtLeast(0)
    }

    fun progressAt(elapsedRealtime: Long): Float? =
        if (durationMs > 0) (positionAt(elapsedRealtime).toFloat() / durationMs).coerceIn(0f, 1f) else null
}

/** Image ou vidéo partagée vers Lumen TV par une autre app de la TV (« Utiliser dans Lumen TV »). */
data class SharedMedia(val path: String, val video: Boolean)
