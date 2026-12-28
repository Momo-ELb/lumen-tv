package be.lumen.tv.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.data.media.NowPlayingRepository
import be.lumen.tv.model.NowPlaying
import be.lumen.tv.model.PhoneProposal
import be.lumen.tv.support.FakeTvProvider
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.TV_QUALIFIERS
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import javax.inject.Inject

/** Écrans et fenêtres de la v0.5 rendus avec la vraie app : Reprendre, lecture en cours, recherche, téléphone, partage. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = TV_QUALIFIERS)
class V05ScreensTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @Inject
    lateinit var nowPlaying: NowPlayingRepository

    private val playing = NowPlaying(Fixtures.SPOTIFY, "Lo-fi pour travailler", "Playlist", playing = true, durationMs = 100_000, canPrevious = true, canNext = true)

    private fun contentLoaded() {
        vm.refreshContent(force = true)
        driver.waitFor { vm.content.value.access && vm.content.value.watchNext.size == 3 }
    }

    private fun open(screen: Screen): () -> Unit = { vm.navigate(screen) }

    @Test
    fun l_accueil_montre_reprendre_la_rangee_de_l_app_et_la_note() {
        driver.reset(rich)
        contentLoaded()
        assertTrue(driver.shows(driver.string(R.string.content_continue).uppercase()))
        assertTrue(driver.shows("Le Professeur"))
        assertTrue(driver.shows("Recette du couscous"))
        assertFalse("contenu d'une app masquée", driver.shows("Contenu d'une app masquée"))
        assertTrue(driver.shows(driver.string(R.string.content_channel_title, "YouTube", "Pour vous").uppercase()))
        assertTrue(driver.shows("Promenade en forêt"))
        assertTrue(driver.shows("Pizza à 19 h"))

        // Appui long sur la note : elle s'efface (les cartes de contenu sont essayées par HomeScreenTest).
        compose.onNodeWithTag(TestTags.NOTE).performSemanticsAction(SemanticsActions.OnLongClick)
        driver.waitFor { vm.settings.value.homeNote == null }
        assertFalse(driver.shows("Pizza à 19 h"))
    }

    @Test
    fun le_mini_lecteur_pilote_la_lecture() {
        driver.reset(rich)
        nowPlaying.showForTest(playing)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.NOW_PLAYING).assertExists()
        assertTrue(driver.shows("Lo-fi pour travailler"))
        val pressed = driver.pressEverything(TestTags.NOW_PLAYING, rich) { nowPlaying.showForTest(playing) }
        assertTrue("pochette, précédent, pause, suivant", pressed >= 3)
        // En pause, sans pochette ni piste suivante.
        driver.pressEverything(TestTags.NOW_PLAYING, rich) { nowPlaying.showForTest(playing.copy(playing = false, canNext = false, canPrevious = false)) }
        // Option décochée dans Modifier l'accueil : plus de mini-lecteur.
        driver.reset(rich.copy(homeLayout = rich.homeLayout.copy(capsule = rich.homeLayout.capsule.copy(nowPlaying = false))))
        nowPlaying.showForTest(playing)
        compose.waitForIdle()
        assertFalse(driver.shows("Lo-fi pour travailler"))
        nowPlaying.showForTest(null)
    }

    @Test
    fun sans_permission_reprendre_propose_d_autoriser() {
        FakeTvProvider.setAccess(context, granted = false)
        val ask: () -> Unit = {
            vm.refreshContent(force = true)
            driver.waitFor { vm.content.value.loaded && !vm.content.value.access }
        }
        driver.reset(rich)
        ask()
        compose.onNodeWithTag(TestTags.CONTENT_PERMISSION).assertExists()
        driver.pressEverything(TestTags.CONTENT_PERMISSION, rich, open = ask)
        FakeTvProvider.setAccess(context, granted = true)
    }

    @Test
    fun la_recherche_trouve_apps_entrees_reglages_et_contenus() {
        driver.reset(rich)
        contentLoaded()
        vm.navigate(Screen.Search)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SEARCH).assertExists()
        assertTrue(driver.shows(driver.string(R.string.search_hint)))

        val typed = driver.typeEverywhere(TestTags.SEARCH, rich, "you", open(Screen.Search))
        assertTrue(typed >= 1)
        vm.setSearchQuery("prof")
        compose.waitForIdle()
        assertTrue(driver.shows("Le Professeur"))
        vm.setSearchQuery("zzzz")
        compose.waitForIdle()
        assertTrue(driver.shows(driver.string(R.string.search_nothing, "zzzz")))

        listOf("o", "salon", "oled", "co").forEach { query ->
            driver.pressEverything(TestTags.SEARCH, rich) {
                contentLoaded()
                vm.navigate(Screen.Search)
                vm.setSearchQuery(query)
            }
        }
        // Mode enfants : pas de réglages de Lumen dans les résultats.
        driver.reset(rich.copy(kidsMode = true))
        vm.navigate(Screen.Search)
        vm.setSearchQuery("oled")
        compose.waitForIdle()
        assertFalse(driver.shows(driver.string(R.string.search_entry_oled)))
        vm.setSearchQuery("")
    }

    @Test
    fun depuis_mon_telephone_photos_et_videos_recues() {
        File(context.filesDir, "phone_videos").apply { mkdirs() }.resolve("video-1.mp4").writeBytes(ByteArray(32))
        driver.reset(rich)
        vm.navigate(Screen.Phone)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.PHONE).assertExists()
        driver.pressEverything(TestTags.PHONE, rich, open = open(Screen.Phone))
        driver.pressEverything(TestTags.PHONE, rich, long = true, open = open(Screen.Phone))
    }

    @Test
    fun le_lecteur_video_repond_a_la_telecommande() {
        val clip = File(context.filesDir, "phone_videos").apply { mkdirs() }.resolve("video-2.mp4").apply { writeBytes(ByteArray(32)) }
        driver.reset(rich)
        vm.playVideo(clip)
        compose.waitForIdle()
        val node = compose.onNodeWithTag(TestTags.VIDEO)
        node.assertExists()
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performKeyInput {
            pressKey(Key.DirectionCenter)
            pressKey(Key.DirectionLeft)
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionCenter)
            pressKey(Key.A)
        }
        compose.waitForIdle()
        assertTrue(vm.back())
        assertEquals(Screen.Home, vm.screen.value)
    }

    @Test
    fun la_proposition_du_telephone_s_accepte_ou_se_refuse() {
        val proposal = PhoneProposal(
            "p1",
            dockOrder = listOf("app:${Fixtures.YOUTUBE}", "app:${Fixtures.NETFLIX}"),
            newRowTitle = "Films du dimanche",
            newRowApps = listOf(Fixtures.PLEX, Fixtures.VLC),
        )
        driver.reset(rich)
        vm.receiveProposal(proposal)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.PROPOSAL).assertExists()
        assertTrue(driver.shows("Plex, VLC", substring = true))
        driver.pressEverything(TestTags.PROPOSAL, rich) { vm.receiveProposal(proposal) }
        // En mode enfants avec un code, la fenêtre le signale.
        driver.pressEverything(TestTags.PROPOSAL, rich.copy(kidsMode = true, kidsPin = "1234")) { vm.receiveProposal(proposal) }
    }

    @Test
    fun le_partage_android_propose_fond_tuile_lecture() {
        val photo = Fixtures.image(File(context.filesDir, "phone_photos"), "photo-partage.png").absolutePath
        val video = File(context.filesDir, "phone_videos").apply { mkdirs() }.resolve("video-3.mp4").apply { writeBytes(ByteArray(32)) }.absolutePath
        driver.reset(rich)
        vm.openShared(photo, video = false)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SHARED).assertExists()
        driver.pressEverything(TestTags.SHARED, rich) { vm.openShared(photo, video = false) }
        driver.pressEverything(TestTags.SHARED, rich) {
            vm.openShared(photo, video = false)
            compose.waitForIdle()
            driver.press(driver.string(R.string.share_tile))
        }
        driver.pressEverything(TestTags.SHARED, rich) { vm.openShared(video, video = true) }
    }

    @Test
    fun modifier_l_accueil_rangees_de_contenu() {
        driver.reset(rich)
        contentLoaded()
        val openRow: (String) -> () -> Unit = { label ->
            {
                contentLoaded()
                vm.navigate(Screen.EditHome)
                compose.waitForIdle()
                driver.press(label)
            }
        }
        driver.pressEverything(TestTags.EDIT_HOME, rich, open = openRow(driver.string(R.string.content_continue)))
        driver.pressEverything(TestTags.EDIT_HOME, rich, open = openRow(driver.string(R.string.content_channel_title, "YouTube", "Pour vous")))
        driver.pressEverything(TestTags.CHANNEL_PICKER, rich, open = openRow(driver.string(R.string.edit_new_channel_row)))
        // Sans accès aux programmes : explication à la place des chaînes.
        FakeTvProvider.setAccess(context, granted = false)
        vm.refreshContent(force = true)
        driver.waitFor { !vm.content.value.access }
        vm.navigate(Screen.EditHome)
        compose.waitForIdle()
        driver.press(driver.string(R.string.edit_new_channel_row))
        assertTrue(driver.shows(driver.string(R.string.edit_content_no_access)))
        FakeTvProvider.setAccess(context, granted = true)
    }
}
