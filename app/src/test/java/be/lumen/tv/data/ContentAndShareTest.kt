package be.lumen.tv.data

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainActivity
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.media.LumenNotificationListener
import be.lumen.tv.model.ContentCard
import be.lumen.tv.model.NowPlaying
import be.lumen.tv.share.ShareReceiverActivity
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import javax.inject.Inject

/** Contenus des apps (TvProvider), lecture en cours, vidéos et partage « Utiliser dans Lumen TV ». */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class ContentAndShareTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject
    lateinit var content: TvContentRepository

    @Inject
    lateinit var nowPlaying: NowPlayingRepository

    @Inject
    lateinit var wallpapers: WallpaperRepository

    private lateinit var app: Application

    @Before
    fun setUp() {
        hilt.inject()
        app = ApplicationProvider.getApplicationContext()
    }

    // ---- TvProvider ---------------------------------------------------------------------

    @Test
    fun sans_permission_rien_n_est_lu() {
        FakeTvProvider.install(app, granted = false)
        assertFalse(content.hasAccess())
        val state = runBlocking { content.load() }
        assertFalse(state.access)
        assertTrue(state.loaded && state.watchNext.isEmpty() && state.channels.isEmpty())
    }

    @Test
    fun avec_permission_reprendre_et_les_chaines_visibles_sont_lus() {
        FakeTvProvider.install(app)
        val state = runBlocking { content.load() }
        assertTrue(state.access)
        // Le programme retiré de l'accueil (browsable = 0) n'apparaît pas ; tri par dernière activité.
        assertEquals(listOf("Recette du couscous", "Le Professeur", "Contenu d'une app masquée"), state.watchNext.map { it.title })
        val prof = state.watchNext.first { it.title == "Le Professeur" }
        assertEquals("1", prof.season)
        assertEquals("3", prof.episode)
        assertEquals(0.64f, prof.progress!!, 0.001f)
        // Chaînes : seulement les chaînes « preview » visibles, avec leurs programmes triés par poids.
        assertEquals(listOf("Pour vous", "Films de famille"), state.channels.map { it.name })
        val youtube = state.channel(FakeTvProvider.YOUTUBE_CHANNEL)!!
        assertEquals(listOf("Promenade en forêt", "Concert du nouvel an"), youtube.cards.map { it.title })
    }

    @Test
    fun un_lien_de_programme_n_ouvre_que_l_app_qui_l_a_publie() {
        val card = ContentCard(1, Fixtures.NETFLIX, "t", intentUri = "intent:#Intent;action=android.intent.action.VIEW;launchFlags=0x1;end")
        val intent = content.intentFor(card)!!
        assertEquals(Fixtures.NETFLIX, intent.`package`)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertNull(content.intentFor(card.copy(intentUri = "intent:#Intent;component=com.autre/.Main;end")))
        assertNull(content.intentFor(card.copy(intentUri = "")))
        assertNull(content.intentFor(card.copy(intentUri = "intent:#Intent;%%%")))
    }

    @Test
    fun les_changements_du_tvprovider_sont_signales() = runBlocking {
        FakeTvProvider.install(app)
        val signalled = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.Unconfined) { content.changes().collect { signalled.complete(Unit) } }
        app.contentResolver.notifyChange(TvContentRepository.ROOT_URI, null)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(signalled.isCompleted)
        job.cancel()
    }

    // ---- Lecture en cours -----------------------------------------------------------------

    @Test
    fun une_session_media_devient_le_mini_lecteur() {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Lo-fi")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "Chillhop")
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "Lundi")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000)
            .putBitmap(MediaMetadata.METADATA_KEY_ART, Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888))
            .build()
        val state = PlaybackState.Builder()
            .setState(PlaybackState.STATE_PLAYING, 50_000, 1f)
            .setActions(PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_PLAY_PAUSE)
            .build()
        val np = NowPlayingRepository.from(Fixtures.SPOTIFY, metadata, state)!!
        assertEquals("Lo-fi", np.title)
        assertEquals("Chillhop · Lundi", np.subtitle)
        assertTrue(np.playing && np.canNext && !np.canPrevious)
        assertEquals(200_000L, np.durationMs)
        assertNotNull(np.art)

        val untitled = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_ARTIST, "x").build()
        assertNull(NowPlayingRepository.from(Fixtures.SPOTIFY, untitled, state))
        assertNull(NowPlayingRepository.from(Fixtures.SPOTIFY, null, null))
        val display = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Affiché")
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, "Sous-titre")
            .build()
        val paused = NowPlayingRepository.from(Fixtures.SPOTIFY, display, null)!!
        assertEquals("Affiché", paused.title)
        assertEquals("Sous-titre", paused.subtitle)
        assertFalse(paused.playing)
    }

    @Test
    fun sans_acces_aux_notifications_pas_de_lecture_en_cours() {
        nowPlaying.showForTest(NowPlaying(Fixtures.SPOTIFY, "Titre"))
        nowPlaying.refresh()
        assertFalse(nowPlaying.access.value)
        assertNull(nowPlaying.state.value)
        // Les commandes ne font rien quand rien ne joue.
        nowPlaying.togglePlay()
        nowPlaying.next()
        nowPlaying.previous()
        assertFalse(nowPlaying.open())
    }

    @Test
    fun avec_l_ecouteur_autorise_les_sessions_sont_lues() {
        Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            "${app.packageName}/${LumenNotificationListener::class.java.name}",
        )
        val controller = Robolectric.buildService(LumenNotificationListener::class.java).create()
        controller.get().onListenerConnected()
        assertTrue(nowPlaying.hasAccess())
        assertTrue(nowPlaying.access.value)
        assertNull(nowPlaying.state.value)
        controller.get().onListenerDisconnected()
        controller.destroy()
    }

    // ---- Vidéos et partage ---------------------------------------------------------------

    private fun file(name: String, bytes: ByteArray): File = File(app.cacheDir, name).apply { writeBytes(bytes) }

    private val mp4 = byteArrayOf(0, 0, 0, 0x18) + "ftypmp42".toByteArray() + ByteArray(64)

    @Test
    fun une_image_ou_une_video_partagee_est_copiee_au_bon_endroit() {
        val image = wallpapers.importShared(Uri.fromFile(Fixtures.image(app.cacheDir, "partage.png")))!!
        assertFalse(image.video)
        assertEquals(wallpapers.uploadsDir.canonicalPath, File(image.path).parentFile!!.canonicalPath)

        val video = wallpapers.importShared(Uri.fromFile(file("clip.mp4", mp4)))!!
        assertTrue(video.video)
        assertEquals(listOf(File(video.path).name), wallpapers.videos().map { it.name })

        assertNull(wallpapers.importShared(Uri.fromFile(file("texte.txt", "bonjour, ceci n'est pas une image".toByteArray()))))
        val unreadable = Uri.parse("content://inconnu/rien")
        shadowOf(app.contentResolver).registerInputStream(
            unreadable,
            object : java.io.InputStream() {
                override fun read(): Int = throw java.io.IOException("illisible")
            },
        )
        assertNull(wallpapers.importShared(unreadable))
        assertTrue(wallpapers.uploadsDir.listFiles().orEmpty().none { it.name.endsWith(".part") })

        val tile = wallpapers.copyToTileImages(image.path)!!
        assertTrue(File(tile).exists())
        assertNull(wallpapers.copyToTileImages(File(app.cacheDir, "absente.png").path))

        assertFalse(wallpapers.deleteVideo(File(image.path)))
        assertTrue(wallpapers.deleteVideo(File(video.path)))
        assertTrue(wallpapers.videos().isEmpty())
    }

    @Test
    fun le_partage_android_ouvre_lumen_avec_le_fichier_copie() {
        val source = Uri.fromFile(Fixtures.image(app.cacheDir, "galerie.png"))
        val share = Intent(app, ShareReceiverActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, source)
        val activity = Robolectric.buildActivity(ShareReceiverActivity::class.java, share).setup().get()
        RealTime.waitUntil { shadowOf(app).peekNextStartedActivity() != null || activity.isFinishing }
        val started = shadowOf(app).nextStartedActivity
        assertNotNull(started)
        val path = started!!.getStringExtra(MainActivity.EXTRA_SHARED_PATH)!!
        assertTrue(File(path).exists())
        assertFalse(started.getBooleanExtra(MainActivity.EXTRA_SHARED_VIDEO, true))
        assertTrue(activity.isFinishing)
    }

    @Test
    fun un_partage_sans_fichier_ferme_simplement() {
        val activity = Robolectric.buildActivity(ShareReceiverActivity::class.java, Intent(Intent.ACTION_VIEW)).setup().get()
        assertTrue(activity.isFinishing)
        assertNull(ShareReceiverActivity.sharedUri(null))
        assertNull(ShareReceiverActivity.sharedUri(Intent(Intent.ACTION_SEND)))
    }
}
