package be.lumen.tv.ui

import be.lumen.tv.data.gallery.DavListing
import be.lumen.tv.data.gallery.ImmichAlbum
import be.lumen.tv.data.gallery.PexelsError
import be.lumen.tv.data.gallery.PexelsPhoto
import be.lumen.tv.data.gallery.PexelsVideo
import be.lumen.tv.data.gallery.ServerError

/** Photos ou vidéos dans le navigateur Pexels. */
enum class PexelsKind { PHOTOS, VIDEOS }

/** Navigateur Pexels de Décoration : recherche, résultats, page, erreurs, quota et téléchargement en cours. */
data class PexelsUiState(
    val kind: PexelsKind = PexelsKind.PHOTOS,
    val query: String = "",
    val color: String? = null,
    val photos: List<PexelsPhoto> = emptyList(),
    val videos: List<PexelsVideo> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val error: PexelsError? = null,
    val remaining: Int? = null,
    /** Avancement (0..1) du téléchargement d'une vidéo choisie comme fond, null sinon. */
    val downloading: Float? = null,
)

/** Exploration des serveurs photo (albums Immich, dossiers WebDAV) dans l'onglet Album. */
data class ServerBrowseState(
    val loading: Boolean = false,
    val error: ServerError? = null,
    val immichAlbums: List<ImmichAlbum> = emptyList(),
    val dav: DavListing? = null,
)

/**
 * Saisie d'un texte (clé d'API, adresse, identifiant, mot de passe) : à la télécommande ou depuis le
 * téléphone (QR code, onglet « Taper »). [secret] masque la valeur à l'écran.
 */
data class FieldRequest(
    val title: String,
    val value: String,
    val secret: Boolean = false,
    val hint: String = "",
    val onSave: (String) -> Unit,
)
