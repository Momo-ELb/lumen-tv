package be.lumen.tv.model

import be.lumen.tv.data.upload.MediaSniffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modèles de la v0.5 : recherche, note, proposition du téléphone, contenus, lecture en cours, types de fichiers. */
class ContentModelsTest {

    // ---- Recherche ------------------------------------------------------------------------

    @Test
    fun la_recherche_ignore_accents_et_majuscules() {
        assertEquals("decoration", SearchText.normalize("  Décoration "))
        assertEquals(4, SearchText.score("netflix", "Netflix"))
        assertEquals(3, SearchText.score("net", "Netflix"))
        assertEquals(2, SearchText.score("vid", "Prime Video"))
        assertEquals(1, SearchText.score("flix", "Netflix"))
        assertEquals(0, SearchText.score("zzz", "Netflix"))
        assertEquals(0, SearchText.score("", "Netflix"))
        assertEquals(2, SearchText.score("mode enf", "Mode des enfants"))
        assertEquals(3, SearchText.bestScore("ecran", listOf("Rien", "Écran de veille")))
        assertEquals(0, SearchText.bestScore("x", emptyList()))
    }

    @Test
    fun les_resultats_sont_tries_par_pertinence_puis_dans_l_ordre() {
        val names = listOf("Spotify", "Prime Video", "VLC video", "Video", "Plex")
        assertEquals(listOf("Video", "Prime Video", "VLC video"), names.searchBy("video") { listOf(it) })
        assertEquals(listOf("Video"), names.searchBy("video", limit = 1) { listOf(it) })
        assertTrue(names.searchBy("  ") { listOf(it) }.isEmpty())
    }

    // ---- Note ---------------------------------------------------------------------------

    @Test
    fun une_note_est_nettoyee_bornee_et_expire() {
        val now = 1_000_000L
        val note = HomeNote.create("  Pizza à 19 h  ", " Sara ", hours = 500, now = now)!!
        assertEquals("Pizza à 19 h", note.text)
        assertEquals("Sara", note.author)
        assertEquals(now + 72 * 3_600_000L, note.expiresAt)
        assertTrue(note.isActive(now))
        assertFalse(note.isActive(note.expiresAt))
        assertEquals(now + 3_600_000L, HomeNote.create("x", "", 0, now)!!.expiresAt)
        assertNull(HomeNote.create("   ", "Sara", 3, now))
        assertEquals(HomeNote.MAX_TEXT, HomeNote.create("a".repeat(1000), "", 1, now)!!.text.length)
        assertEquals(note, HomeNote.fromJson(note.toJson()))
        assertNull(HomeNote.fromJson(JSONObject()))
        assertNull(HomeNote.fromJson(null))
    }

    // ---- Proposition du téléphone --------------------------------------------------------

    @Test
    fun une_proposition_reordonne_le_dock_et_ajoute_une_rangee() {
        val layout = HomeLayout.default(listOf("a", "b", "c"))
        val json = JSONObject("""{"dock":["app:c","app:a","app:inconnue"],"rowTitle":" Films ","rowApps":["a","x","a"]}""")
        val proposal = PhoneProposal.fromJson("p1", json)
        assertTrue(proposal.changesDock && proposal.addsRow && !proposal.isEmpty)
        val result = proposal.applyTo(layout, "row_new", installed = setOf("a", "b", "c"))
        assertEquals(listOf("c", "a", "b"), result.dock.items.map { (it as HomeItem.App).packageName })
        val row = result.row("row_new")!!
        assertEquals("Films", row.title)
        assertEquals(listOf(HomeItem.App("a")), row.items)
    }

    @Test
    fun une_proposition_sans_app_connue_n_ajoute_pas_de_rangee() {
        val layout = HomeLayout.default(listOf("a"))
        val proposal = PhoneProposal("p2", newRowTitle = "Vide", newRowApps = listOf("x"))
        assertEquals(layout, proposal.applyTo(layout, "r", installed = setOf("a")))
        assertTrue(PhoneProposal("p3").isEmpty)
    }

    // ---- Contenus et lecture en cours ------------------------------------------------------

    @Test
    fun avancement_d_un_programme_et_de_la_lecture() {
        assertEquals(0.5f, ContentCard(1, "p", "t", positionMs = 50, durationMs = 100).progress!!, 0.001f)
        assertNull(ContentCard(1, "p", "t").progress)
        assertEquals("p/1", ContentCard(1, "p", "t").key)

        val playing = NowPlaying("p", "Titre", playing = true, positionMs = 1_000, durationMs = 10_000, updatedAt = 100, speed = 1f)
        assertEquals(3_000L, playing.positionAt(2_100))
        assertEquals(10_000L, playing.positionAt(1_000_000))
        assertEquals(0.3f, playing.progressAt(2_100)!!, 0.001f)
        val paused = playing.copy(playing = false)
        assertEquals(1_000L, paused.positionAt(2_100))
        assertNull(playing.copy(durationMs = 0).progressAt(2_100))
        assertEquals(2_000L, playing.copy(durationMs = 0, positionMs = 0).positionAt(2_100))

        val state = ContentState(access = true, channels = listOf(ContentChannel(7, "yt", "Pour vous")))
        assertEquals("yt/7", state.channels.single().key)
        assertEquals("Pour vous", state.channel("yt/7")?.name)
        assertNull(state.channel("yt/8"))
    }

    // ---- Accueil v0.5 ---------------------------------------------------------------------

    @Test
    fun un_accueil_d_avant_la_v05_recoit_reprendre_une_seule_fois() {
        val old = JSONObject("""{"rows":[{"id":"sources","kind":"SOURCES"},{"id":"w","kind":"WIDGETS"}]}""")
        val migrated = HomeLayout.fromJson(old)
        assertEquals(listOf(RowKind.SOURCES, RowKind.CONTINUE, RowKind.WIDGETS), migrated.rows.map { it.kind })
        // Supprimée ensuite par l'utilisateur : elle ne revient pas.
        val without = HomeLayout.fromJson(migrated.deleteRow(HomeLayout.CONTINUE_ROW_ID).toJson())
        assertFalse(without.hasContinueRow)
        val back = without.addRowBelowSources(HomeRow("c2", RowKind.CONTINUE))
        assertEquals("c2", back.rows[1].id)
    }

    @Test
    fun rangee_de_contenu_et_lecteur_aller_retour() {
        val layout = HomeLayout.default()
            .addRow(HomeRow("ch", RowKind.CHANNEL, channel = "com.youtube/7"))
            .copy(capsule = StatusCapsule(nowPlaying = false))
        val back = HomeLayout.fromJson(JSONObject(layout.toJson().toString()))
        assertEquals(layout, back)
        assertEquals("com.youtube", back.row("ch")!!.channelPackage)
        // On n'ajoute pas d'apps dans une rangée de contenu.
        assertEquals(back, back.add(HomeContainer.Row("ch"), HomeItem.App("x")))
    }

    @Test
    fun le_dock_se_reordonne_sans_perdre_d_element() {
        val layout = HomeLayout.default(listOf("a", "b", "c")).add(HomeContainer.Dock, HomeItem.Folder("f"))
        val result = layout.reorderDock(listOf("folder:f", "app:c", "app:c", "inconnu"))
        assertEquals(listOf("folder:f", "app:c", "app:a", "app:b"), result.dock.items.map { it.serialize() })
    }

    // ---- Fichiers reçus ------------------------------------------------------------------

    @Test
    fun le_type_d_un_fichier_vient_de_ses_premiers_octets() {
        fun box(brand: String) = byteArrayOf(0, 0, 0, 0x18) + "ftyp$brand".toByteArray()
        assertEquals(SniffedMediaKind("heic", false), kind(box("heic")))
        assertEquals(SniffedMediaKind("heic", false), kind(box("mif1")))
        assertEquals(SniffedMediaKind("mp4", true), kind(box("isom")))
        assertEquals(SniffedMediaKind("mov", true), kind(box("qt  ")))
        assertEquals(SniffedMediaKind("3gp", true), kind(box("3gp4")))
        assertEquals(SniffedMediaKind("webm", true), kind(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(8)))
        assertEquals(SniffedMediaKind("gif", false), kind("GIF89a".toByteArray() + ByteArray(6)))
        assertEquals(SniffedMediaKind("webp", false), kind("RIFF".toByteArray() + ByteArray(4) + "WEBP".toByteArray()))
        assertNull(MediaSniffer.sniff(ByteArray(4)))
        assertNull(MediaSniffer.sniff("bonjour tout le monde".toByteArray()))
    }

    private data class SniffedMediaKind(val extension: String, val video: Boolean)

    private fun kind(head: ByteArray) = MediaSniffer.sniff(head)?.let { SniffedMediaKind(it.extension, it.video) }
}
