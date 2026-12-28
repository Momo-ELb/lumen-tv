package be.lumen.tv.spec

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.MainViewModel
import be.lumen.tv.UploadState
import be.lumen.tv.UploadTarget
import be.lumen.tv.data.AppsRepository
import be.lumen.tv.data.DeviceStatusRepository
import be.lumen.tv.data.InputsRepository
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.IconPackRepository
import be.lumen.tv.data.WallpaperColorsRepository
import be.lumen.tv.data.content.TvContentRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.RealTime
import be.lumen.tv.support.ownedViewModel
import be.lumen.tv.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Spécification v0.5 — Étant donné la TV et un téléphone sur le même réseau, quand le téléphone envoie une note,
 * une proposition d'accueil, une vidéo ou du texte, alors la TV l'affiche, le valide ou le refuse ; et les contenus
 * des apps (Reprendre) s'ouvrent dans leur app, avec les règles du mode enfants et des verrous.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneAndContentSpec {

    private lateinit var app: Application
    private lateinit var settings: SettingsRepository
    private lateinit var wallpapers: WallpaperRepository
    private lateinit var vm: MainViewModel
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        Fixtures.installApps(app)
        FakeTvProvider.install(app)
        settings = SettingsRepository(app)
        wallpapers = WallpaperRepository(app)
        runBlocking {
            settings.update {
                AppSettings(
                    weatherCity = "",
                    homeLayout = HomeLayout.default(listOf(Fixtures.NETFLIX, Fixtures.YOUTUBE, Fixtures.SPOTIFY)),
                    assignments = mapOf("demo:hdmi1" to InputAssignment(DeviceType.PS5)),
                    hiddenApps = setOf(Fixtures.TOOLS),
                )
            }
        }
        vm = ownedViewModel(store) {
            MainViewModel(
                app, settings, InputsRepository(app), AppsRepository(app), wallpapers, Fixtures.weather,
                DeviceStatusRepository(app), TvContentRepository(app), NowPlayingRepository(app), IconPackRepository(app), WallpaperColorsRepository(app),
                FakeGallery.gallery(wallpapers), FakeGallery.pexels(), FakeGallery.servers(), FakeGallery.widgets(), FakeGallery.house(), FakeGallery.devices(app), FakeGallery.timerAlarm(app),
            )
        }
        waitFor { vm.apps.value.size == Fixtures.apps.size && vm.settings.value.homeLayout.dock.items.size == 3 }
    }

    @After
    fun tearDown() {
        vm.stopUploadServer()
        store.clear()
        Dispatchers.resetMain()
    }

    private fun waitSettings(condition: (AppSettings) -> Boolean): AppSettings =
        runBlocking { withTimeout(5_000) { vm.settings.first(condition) } }

    private fun waitFor(condition: () -> Boolean) = RealTime.waitUntil(condition = condition)

    private fun server(target: UploadTarget): String {
        vm.startUploadServer(target)
        val ready = vm.upload.value as? UploadState.Ready
        assumeTrue("pas d'adresse réseau locale sur cette machine", ready != null)
        return ready!!.url
    }

    private fun call(readyUrl: String, path: String, body: ByteArray? = null): Pair<Int, String> {
        val uri = URI(readyUrl)
        val token = readyUrl.substringAfter("t=")
        val sep = if ('?' in path) '&' else '?'
        val c = URL("http://127.0.0.1:${uri.port}$path${sep}t=$token").openConnection() as HttpURLConnection
        return try {
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            code to ((if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    // ---- Note ------------------------------------------------------------------------------

    @Test
    fun une_note_du_telephone_s_affiche_puis_s_efface() {
        val url = server(UploadTarget.HUB)
        assertEquals(200, call(url, "/note", """{"text":"Pizza à 19 h","author":"Sara","hours":3}""".toByteArray()).first)
        val s = waitSettings { it.homeNote != null }
        assertEquals("Sara", s.homeNote!!.author)
        assertTrue(vm.message.value!!.contains("Sara"))
        vm.clearHomeNote()
        waitSettings { it.homeNote == null }
        vm.setHomeNote("   ", "", 1) // vide : rien
        vm.setHomeNote("Sans signature", "", 1)
        waitSettings { it.homeNote?.text == "Sans signature" }
    }

    // ---- Proposition d'accueil ---------------------------------------------------------------

    @Test
    fun le_telephone_lit_l_accueil_et_propose_un_ordre_valide_sur_la_tv() {
        val url = server(UploadTarget.HUB)
        val state = JSONObject(call(url, "/state").second)
        val dock = state.getJSONArray("dock")
        assertEquals(listOf("Netflix", "YouTube", "Spotify"), (0 until dock.length()).map { dock.getJSONObject(it).getString("label") })
        val apps = state.getJSONArray("apps")
        val labels = (0 until apps.length()).map { apps.getJSONObject(it).getString("label") }
        assertFalse("une app masquée n'est pas proposée", "Outils" in labels)
        assertEquals(labels.sortedBy { it.lowercase() }, labels)

        val body = """{"dock":["app:${Fixtures.SPOTIFY}","app:${Fixtures.NETFLIX}"],"rowTitle":"Films","rowApps":["${Fixtures.PLEX}"]}"""
        val id = JSONObject(call(url, "/proposal", body.toByteArray()).second).getString("id")
        waitFor { vm.proposal.value != null }
        assertTrue(vm.hasOverlay)
        assertEquals("pending", JSONObject(call(url, "/proposal?id=$id").second).getString("status"))
        // Tant que la TV n'a pas accepté, l'accueil ne change pas.
        assertEquals(Fixtures.NETFLIX, (vm.settings.value.homeLayout.dock.items.first() as HomeItem.App).packageName)

        vm.acceptProposal()
        val s = waitSettings { it.homeLayout.rows.any { r -> r.title == "Films" } }
        assertEquals(listOf(Fixtures.SPOTIFY, Fixtures.NETFLIX, Fixtures.YOUTUBE), s.homeLayout.dock.items.map { (it as HomeItem.App).packageName })
        assertNull(vm.proposal.value)
        assertEquals("accepted", JSONObject(call(url, "/proposal?id=$id").second).getString("status"))

        // Une deuxième proposition, refusée par Retour.
        val second = JSONObject(call(url, "/proposal", """{"dock":["app:${Fixtures.YOUTUBE}"]}""".toByteArray()).second).getString("id")
        waitFor { vm.proposal.value != null }
        assertTrue(vm.back())
        assertEquals("refused", JSONObject(call(url, "/proposal?id=$second").second).getString("status"))
    }

    @Test
    fun en_mode_enfants_accepter_demande_le_code_parental() {
        runBlocking { settings.update { it.copy(kidsMode = true, kidsPin = "1234") } }
        waitSettings { it.kidsMode }
        val url = server(UploadTarget.HUB)
        call(url, "/proposal", """{"dock":["app:${Fixtures.YOUTUBE}"]}""".toByteArray())
        waitFor { vm.proposal.value != null }
        vm.acceptProposal()
        assertNotNull(vm.pin.value)
        "1234".forEach { vm.pinDigit(it - '0') }
        waitSettings { (it.homeLayout.dock.items.first() as HomeItem.App).packageName == Fixtures.YOUTUBE }
        // Une nouvelle proposition remplace celle qui attend (refusée).
        val first = JSONObject(call(url, "/proposal", """{"dock":["app:${Fixtures.SPOTIFY}"]}""".toByteArray()).second).getString("id")
        waitFor { vm.proposal.value?.id == first }
        call(url, "/proposal", """{"dock":["app:${Fixtures.NETFLIX}"]}""".toByteArray())
        waitFor { vm.proposal.value?.id != first }
        assertEquals("refused", JSONObject(call(url, "/proposal?id=$first").second).getString("status"))
        vm.goHome()
        assertNull(vm.proposal.value)
    }

    // ---- Vidéos et texte ----------------------------------------------------------------------

    @Test
    fun une_video_envoyee_se_lit_puis_se_supprime() {
        val url = server(UploadTarget.HUB)
        val mp4 = byteArrayOf(0, 0, 0, 0x18) + "ftypisom".toByteArray() + ByteArray(256)
        assertEquals(200, call(url, "/upload", mp4).first)
        waitFor { vm.videosVersion.value > 0 && vm.videos().isNotEmpty() }
        val video = vm.videos().first()
        vm.playVideo(video)
        assertEquals(Screen.Video(video.absolutePath), vm.screen.value)
        vm.back()
        vm.deleteVideo(video)
        waitFor { vm.videos().isEmpty() }
    }

    @Test
    fun le_texte_tape_sur_le_telephone_remplit_la_recherche() {
        val url = server(UploadTarget.SEARCH)
        assertEquals(200, call(url, "/text", "netf".toByteArray()).first)
        waitFor { vm.searchQuery.value == "netf" }
        // Cet écran n'accepte pas de photos.
        assertEquals(403, call(url, "/upload", ByteArray(20)).first)
        vm.setSearchQuery("x".repeat(500))
        assertEquals(100, vm.searchQuery.value.length)
    }

    // ---- Partage Android ------------------------------------------------------------------

    @Test
    fun une_image_partagee_devient_fond_ou_tuile_ou_reste_dans_les_photos() {
        val photo = Fixtures.image(wallpapers.uploadsDir, "partage.png")
        vm.openShared(photo.absolutePath, video = false)
        assertNotNull(vm.shared.value)
        vm.useSharedAsWallpaper()
        waitSettings { it.wallpaper == WallpaperChoice.Uploaded(photo.absolutePath) }

        vm.openShared(photo.absolutePath, video = false)
        vm.useSharedForTile("demo:hdmi1")
        waitSettings { it.assignments["demo:hdmi1"]?.imagePath?.isNotBlank() == true }

        vm.openShared(photo.absolutePath, video = false)
        vm.useSharedForTile("demo:inconnue") // pas d'assignation : la fenêtre reste ouverte
        assertNotNull(vm.shared.value)
        vm.keepShared()
        assertNull(vm.shared.value)

        // Un fichier hors des dossiers de Lumen est ignoré.
        vm.openShared(File(app.cacheDir, "ailleurs.png").absolutePath, video = false)
        assertNull(vm.shared.value)
    }

    @Test
    fun une_video_partagee_se_lit_tout_de_suite() {
        val clip = File(wallpapers.videosDir, "video-1.mp4").apply { writeBytes(ByteArray(32)) }
        vm.openShared(clip.absolutePath, video = true)
        assertTrue(vm.back()) // Retour ferme la fenêtre
        vm.openShared(clip.absolutePath, video = true)
        vm.playShared()
        assertEquals(Screen.Video(clip.absolutePath), vm.screen.value)
        vm.goHome()
        vm.openShared(clip.absolutePath, video = true)
        vm.keepShared()
        assertTrue(vm.message.value!!.isNotBlank())
    }

    // ---- Contenus des apps ------------------------------------------------------------------

    @Test
    fun reprendre_ouvre_le_programme_dans_son_app() {
        vm.refreshContent(force = true)
        waitFor { vm.content.value.access && vm.content.value.watchNext.size == 3 }
        val shadow = shadowOf(app)
        while (shadow.nextStartedActivity != null) Unit

        val prof = vm.content.value.watchNext.first { it.packageName == Fixtures.NETFLIX }
        vm.openContent(prof)
        assertEquals(Fixtures.NETFLIX, shadow.nextStartedActivity?.`package`)
        waitSettings { it.lastApp == Fixtures.NETFLIX }

        // Lien vers une autre app : refusé, Lumen essaie d'ouvrir l'app elle-même (jamais l'autre app).
        val couscous = vm.content.value.watchNext.first { it.packageName == Fixtures.YOUTUBE }
        vm.openContent(couscous)
        val started = shadow.nextStartedActivity
        assertTrue(started?.component?.packageName != "com.autre.app")
    }

    @Test
    fun en_mode_enfants_les_contenus_d_apps_non_autorisees_ne_s_ouvrent_pas() {
        vm.refreshContent(force = true)
        waitFor { vm.content.value.watchNext.isNotEmpty() }
        runBlocking { settings.update { it.copy(kidsMode = true, homeLayout = HomeLayout.default(listOf(Fixtures.YOUTUBE))) } }
        waitSettings { it.kidsMode }
        while (shadowOf(app).nextStartedActivity != null) Unit
        vm.openContent(vm.content.value.watchNext.first { it.packageName == Fixtures.NETFLIX })
        assertNull(shadowOf(app).nextStartedActivity)

        runBlocking { settings.update { it.copy(kidsMode = false, kidsPin = "1234", lockedApps = setOf(Fixtures.NETFLIX)) } }
        waitSettings { !it.kidsMode && Fixtures.NETFLIX in it.lockedApps }
        vm.openContent(vm.content.value.watchNext.first { it.packageName == Fixtures.NETFLIX })
        assertNotNull("une app verrouillée demande le code", vm.pin.value)
        vm.cancelPin()
    }

    @Test
    fun sans_permission_la_tv_explique_la_commande_adb() {
        FakeTvProvider.setAccess(app, granted = false)
        vm.onTvListingsPermission(false)
        waitFor { vm.message.value?.contains(TvContentRepository.ADB_GRANT) == true }
        waitFor { !vm.content.value.access && vm.content.value.loaded }
    }

    @Test
    fun rangees_reprendre_et_contenu_d_une_app() {
        runBlocking { settings.update { it.copy(homeLayout = it.homeLayout.deleteRow(HomeLayout.CONTINUE_ROW_ID)) } }
        waitSettings { !it.homeLayout.hasContinueRow }
        vm.addContinueRow()
        waitSettings { it.homeLayout.hasContinueRow }
        vm.addContinueRow() // déjà là : rien ne change
        val id = vm.addChannelRow(FakeTvProvider.YOUTUBE_CHANNEL)
        val s = waitSettings { it.homeLayout.row(id) != null }
        vm.addChannelRow(FakeTvProvider.YOUTUBE_CHANNEL)
        RealTime.sleep(100)
        assertEquals(1, vm.settings.value.homeLayout.rows.count { it.kind == RowKind.CHANNEL })
        assertEquals(1, s.homeLayout.rows.count { it.kind == RowKind.CONTINUE })
    }

    // ---- Lecture en cours -----------------------------------------------------------------

    @Test
    fun les_commandes_du_mini_lecteur_ne_plantent_pas_sans_session() {
        assertFalse(vm.notificationAccess.value)
        vm.mediaToggle()
        vm.mediaNext()
        vm.mediaPrevious()
        vm.mediaOpen()
        assertTrue(vm.message.value!!.isNotBlank())
        // Explication d'abord (règle Google Play), le réglage Android seulement après « Accepter ».
        while (shadowOf(app).nextStartedActivity != null) Unit
        vm.askNotificationAccess()
        assertNotNull(vm.disclosure.value)
        assertNull(shadowOf(app).nextStartedActivity)
        vm.acceptDisclosure()
        assertNull(vm.disclosure.value)
        assertNotNull(shadowOf(app).nextStartedActivity)
        vm.askAccessibility()
        assertTrue(vm.back())
        assertNull(vm.disclosure.value)
        assertNull(shadowOf(app).nextStartedActivity)
        vm.askAccessibility()
        vm.acceptDisclosure()
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, shadowOf(app).nextStartedActivity?.action)
    }
}
