package be.lumen.tv.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {

    private val netflix = HomeItem.App("com.netflix")
    private val youtube = HomeItem.App("com.youtube")
    private val plex = HomeItem.App("com.plex")

    private fun layoutWithRow(): HomeLayout = HomeLayout.default()
        .addRow(HomeRow("films", RowKind.APPS, title = "Films", items = listOf(netflix, youtube)))

    @Test
    fun json_aller_retour_conserve_toute_la_mise_en_page() {
        val layout = layoutWithRow()
            .copy(uiScale = UiScale.LARGE, capsule = StatusCapsule(weather = false))
            .add(HomeContainer.Dock, plex)
            .createFolder("f1", "Docus", HomeContainer.Row("films"), "com.youtube")
            .toggleBig("films", "com.netflix")
            .copy(dock = DockConfig(items = listOf(plex), surface = DockSurface.DARK, size = DockSize.LARGE, fadeAtRest = true))
        val back = HomeLayout.fromJson(JSONObject(layout.toJson().toString()))
        assertEquals(layout, back)
    }

    @Test
    fun la_rangee_sources_existe_toujours_meme_dans_un_json_incomplet() {
        val back = HomeLayout.fromJson(JSONObject("""{"rows":[{"id":"a","kind":"APPS","items":["app:x"]}]}"""))
        assertEquals(RowKind.SOURCES, back.rows.first().kind)
        assertEquals(listOf(HomeItem.App("x")), back.row("a")?.items)
    }

    @Test
    fun la_rangee_sources_ne_se_supprime_pas() {
        val layout = HomeLayout.default().deleteRow(HomeLayout.SOURCES_ROW_ID)
        assertTrue(layout.rows.any { it.kind == RowKind.SOURCES })
    }

    @Test
    fun une_app_n_est_ajoutee_qu_une_fois_au_meme_endroit() {
        val layout = HomeLayout.default().add(HomeContainer.Dock, netflix).add(HomeContainer.Dock, netflix)
        assertEquals(listOf(netflix), layout.dock.items)
    }

    @Test
    fun un_widget_ne_va_ni_dans_le_dock_ni_dans_une_rangee_d_apps() {
        val widget = HomeItem.Widget(WidgetKind.CLOCK)
        val layout = layoutWithRow().add(HomeContainer.Dock, widget).add(HomeContainer.Row("films"), widget)
        assertFalse(widget in layout.dock.items)
        assertFalse(widget in layout.row("films")!!.items)
    }

    @Test
    fun deplacer_est_borne_aux_extremites() {
        val layout = layoutWithRow().move(HomeContainer.Row("films"), netflix, -5)
        assertEquals(listOf(netflix, youtube), layout.row("films")?.items)
        val moved = layout.move(HomeContainer.Row("films"), netflix, +1)
        assertEquals(listOf(youtube, netflix), moved.row("films")?.items)
    }

    @Test
    fun creer_un_dossier_le_met_a_la_place_de_l_app_et_le_dissoudre_la_remet() {
        val withFolder = layoutWithRow().createFolder("f1", "Docus", HomeContainer.Row("films"), "com.youtube")
        assertEquals(listOf(netflix, HomeItem.Folder("f1")), withFolder.row("films")?.items)
        assertEquals(listOf("com.youtube"), withFolder.folder("f1")?.apps)

        val dissolved = withFolder.add(HomeContainer.Folder("f1"), plex).dissolveFolder("f1")
        assertEquals(listOf(netflix, youtube, plex), dissolved.row("films")?.items)
        assertTrue(dissolved.folders.isEmpty())
    }

    @Test
    fun toutes_les_apps_de_l_accueil_comptent_les_dossiers_et_respectent_le_mode_enfants() {
        val layout = layoutWithRow()
            .add(HomeContainer.Dock, plex)
            .createFolder("f1", "Docus", HomeContainer.Row("films"), "com.youtube")
            .updateRow("films") { it.copy(hideInKids = true) }
        assertEquals(setOf("com.plex", "com.netflix", "com.youtube"), layout.allPackages())
        assertEquals(setOf("com.plex"), layout.allPackages(includeKidsHidden = false))
    }

    @Test
    fun oublier_une_app_la_retire_partout() {
        val layout = layoutWithRow()
            .add(HomeContainer.Dock, netflix)
            .createFolder("f1", "Docus", HomeContainer.Row("films"), "com.youtube")
            .forget("com.netflix")
            .forget("com.youtube")
        assertTrue(layout.dock.items.isEmpty())
        assertEquals(listOf(HomeItem.Folder("f1")), layout.row("films")?.items)
        assertTrue(layout.folder("f1")!!.apps.isEmpty())
    }

    @Test
    fun accueil_par_defaut_reprend_les_favoris_v03_dans_le_dock() {
        val layout = HomeLayout.default(listOf("com.netflix", "com.plex"))
        assertEquals(listOf(netflix, plex), layout.dock.items)
        assertEquals(listOf(RowKind.SOURCES, RowKind.CONTINUE, RowKind.WIDGETS), layout.rows.map { it.kind })
    }

    @Test
    fun personnalisation_d_app_aller_retour() {
        val custom = AppCustom(name = "Films", imagePath = "/img.jpg", shape = TileShape.SQUIRCLE, labelColor = 0xFFFDE68A, hideLabel = true)
        assertEquals(custom, AppCustom.fromJson(JSONObject(custom.toJson().toString())))
        assertEquals(AppCustom(), AppCustom.fromJson(JSONObject(AppCustom().toJson().toString())))
        assertTrue(AppCustom().isEmpty)
    }

    @Test
    fun categories_automatiques() {
        assertEquals(AppCategory.GAMES, AppCategories.of("x.y", declared = -1, isGame = true))
        assertEquals(AppCategory.MUSIC, AppCategories.of("x.y", declared = 1))
        assertEquals(AppCategory.VIDEO, AppCategories.of("com.netflix.ninja", declared = -1))
        assertEquals(AppCategory.VIDEO, AppCategories.of("be.rtbf.auvio", declared = -1))
        assertEquals(AppCategory.MUSIC, AppCategories.of("com.spotify.tv.android", declared = -1))
        assertEquals(AppCategory.OTHER, AppCategories.of("org.exemple.inconnu", declared = -1))
    }
}
