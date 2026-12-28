package be.lumen.tv.data.gallery

import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.model.AlbumSettings
import be.lumen.tv.model.AlbumSource
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.BackdropSource
import be.lumen.tv.model.GalleryImage
import be.lumen.tv.model.PhotoServers
import be.lumen.tv.model.ScreensaverSource
import be.lumen.tv.model.WallpaperChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ce que montrent le fond d'écran et l'écran de veille ([BackdropSource]) : une image, une vidéo ou le
 * diaporama de l'album tournant, quelle que soit sa source (téléphone, dossier de la TV, Immich, WebDAV).
 * Partagé par le ViewModel et le DreamService.
 */
@Singleton
class GalleryRepository @Inject constructor(
    private val wallpapers: WallpaperRepository,
    private val servers: PhotoServerRepository,
) {

    /** Photos de l'album tournant (liste vide si la source n'est pas prête ou pas joignable). */
    suspend fun albumImages(album: AlbumSettings, photoServers: PhotoServers): List<GalleryImage> = withContext(Dispatchers.IO) {
        runCatching {
            when (album.source) {
                AlbumSource.PHONE_PHOTOS -> phoneImages()
                AlbumSource.TV_FOLDER -> if (album.folder.isBlank()) {
                    emptyList()
                } else {
                    wallpapers.localImages(limit = PhotoServerRepository.MAX_IMAGES, bucketId = album.folder)
                        .map { GalleryImage("tv:$it", it, caption = album.folderLabel) }
                }
                AlbumSource.IMMICH -> if (photoServers.immich.configured && album.folder.isNotBlank()) {
                    servers.immichImages(photoServers.immich, album.folder)
                } else {
                    emptyList()
                }
                AlbumSource.WEBDAV -> if (photoServers.webdav.configured) servers.davImages(photoServers.webdav, album.folder) else emptyList()
            }
        }.getOrDefault(emptyList())
    }

    fun phoneImages(): List<GalleryImage> = wallpapers.uploadedPhotos().map { GalleryImage("file:${it.name}", it) }

    /** Fond d'écran : [albumImages] sert au choix « Album tournant ». */
    fun wallpaperSource(settings: AppSettings, albumImages: List<GalleryImage>): BackdropSource =
        when (val choice = settings.wallpaper) {
            WallpaperChoice.None -> BackdropSource.Empty
            WallpaperChoice.Album -> slideshow(albumImages, settings)
            is WallpaperChoice.Video -> videoSource(choice.uri, choice.credit)
            else -> wallpapers.modelFor(choice)?.let {
                BackdropSource.Image(GalleryImage(choice.serialize(), it, caption = wallpapers.captionFor(choice)))
            } ?: BackdropSource.Empty
        }

    /** Écran de veille : sa propre source, ou le fond d'écran. */
    fun screensaverSource(settings: AppSettings, albumImages: List<GalleryImage>): BackdropSource =
        when (settings.screensaver.source) {
            ScreensaverSource.WALLPAPER -> wallpaperSource(settings, albumImages)
            ScreensaverSource.ALBUM -> slideshow(albumImages, settings)
            ScreensaverSource.PHONE_PHOTOS -> slideshow(phoneImages(), settings)
            ScreensaverSource.VIDEO -> {
                val chosen = settings.screensaver.video.takeIf { it.isNotBlank() && File(it).exists() }
                val path = chosen ?: (settings.wallpaper as? WallpaperChoice.Video)?.uri ?: wallpapers.videos().firstOrNull()?.absolutePath
                if (path == null) wallpaperSource(settings, albumImages) else videoSource(path, "")
            }
        }

    private fun slideshow(images: List<GalleryImage>, settings: AppSettings): BackdropSource = when (images.size) {
        0 -> BackdropSource.Empty
        1 -> BackdropSource.Image(images.first())
        else -> BackdropSource.Slideshow(images, settings.album.intervalMs, settings.album.shuffle)
    }

    private fun videoSource(uri: String, caption: String): BackdropSource =
        if (uri.startsWith("/") && !File(uri).exists()) BackdropSource.Empty else BackdropSource.Video(uri, caption)
}
