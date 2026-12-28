package be.lumen.tv.model

import androidx.compose.ui.graphics.Color
import be.lumen.tv.data.ImageColors
import be.lumen.tv.ui.theme.LumenColors
import be.lumen.tv.ui.theme.ThemePalette
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Apparence (v0.6) : JSON, looks, scénarios d'accueil et palettes des thèmes. */
class AppearanceTest {

    @After
    fun reset() = LumenColors.apply(Appearance(), null)

    @Test
    fun apparence_aller_retour_et_valeurs_inconnues() {
        val a = Appearance(ThemePreset.OCEAN, true, FocusEffect.SUBTLE, FontChoice.LEXEND, SurfaceStyle.GLASS, "com.pack", IconStyle.NEON)
        assertEquals(a, Appearance.fromJson(JSONObject(a.toJson().toString())))
        assertEquals(Appearance(), Appearance.fromJson(null))
        val broken = Appearance.fromJson(JSONObject("""{"theme":"VIOLET","focus":42,"font":"COMIC"}"""))
        assertEquals(Appearance(), broken)
    }

    @Test
    fun looks_aller_retour() {
        val looks = listOf(SavedLook("l1", "Soirée cinéma", Appearance(theme = ThemePreset.SAND)), SavedLook("l2", "Enfants", Appearance(font = FontChoice.NUNITO)))
        assertEquals(looks, SavedLook.listFromJson(SavedLook.listToJson(looks)))
        assertTrue(SavedLook.listFromJson(null).isEmpty())
        assertTrue(SavedLook.listFromJson("pas du json").isEmpty())
        assertTrue(SavedLook.listFromJson("""[{"name":"sans id"}]""").isEmpty())
    }

    private val layout = HomeLayout.default(listOf("a", "b"))
        .addRow(HomeRow("films", RowKind.APPS, title = "Films", items = listOf(HomeItem.App("c"))))
        .addRow(HomeRow("ch", RowKind.CHANNEL, channel = "yt/7"))

    private var ids = 0
    private val newId: (String) -> String = { prefix -> "${prefix}_${++ids}" }

    @Test
    fun chaque_scenario_garde_les_rangees_et_change_l_ordre() {
        val zen = layout.withScenario(HomeScenario.ZEN, newId)
        assertEquals(HomeScenario.ZEN, zen.scenario)
        assertEquals(layout.rows.map { it.id }.toSet(), zen.rows.map { it.id }.toSet())

        val cinema = layout.withScenario(HomeScenario.CINEMA, newId)
        assertEquals(listOf(RowKind.CONTINUE, RowKind.CHANNEL, RowKind.APPS, RowKind.SOURCES, RowKind.WIDGETS), cinema.rows.map { it.kind })
        assertEquals(RowArrangement.SPOTLIGHT, cinema.row("films")!!.arrangement)
        assertEquals(70, HomeScenario.CINEMA.suggestedDim(40))
        assertEquals(85, HomeScenario.CINEMA.suggestedDim(85))
        assertEquals(40, HomeScenario.ZEN.suggestedDim(40))

        val mosaic = layout.withScenario(HomeScenario.MOSAIC, newId)
        assertEquals(RowArrangement.GRID, mosaic.row("films")!!.arrangement)
        assertEquals(RowKind.SOURCES, mosaic.rows.first().kind)

        val desk = layout.withScenario(HomeScenario.DESK, newId)
        assertEquals(RowKind.WIDGETS, desk.rows.first().kind)
        assertTrue(desk.capsule.input && desk.capsule.weather && desk.capsule.network && desk.capsule.date)

        val back = desk.withScenario(HomeScenario.DEFAULT, newId)
        assertEquals(listOf(RowKind.SOURCES, RowKind.CONTINUE, RowKind.CHANNEL, RowKind.APPS, RowKind.WIDGETS), back.rows.map { it.kind })
        assertEquals(RowArrangement.LINE, back.row("films")!!.arrangement)
        assertEquals(HomeScenario.DEFAULT, HomeLayout.fromJson(back.toJson()).scenario)
        assertEquals(HomeScenario.ZEN, HomeLayout.fromJson(zen.toJson()).scenario)
    }

    @Test
    fun cinema_et_bureau_ajoutent_ce_qui_manque() {
        val bare = HomeLayout(rows = listOf(HomeRow(HomeLayout.SOURCES_ROW_ID, RowKind.SOURCES)))
        val cinema = bare.withScenario(HomeScenario.CINEMA, newId)
        assertTrue(cinema.hasContinueRow)
        val desk = bare.withScenario(HomeScenario.DESK, newId)
        val widgets = desk.rows.first()
        assertEquals(RowKind.WIDGETS, widgets.kind)
        assertEquals(3, widgets.items.size)
    }

    @Test
    fun themes_et_couleurs_du_fond() {
        ThemePreset.entries.forEach { preset -> assertNotEquals(Color.Unspecified, ThemePalette.of(preset).card) }
        assertEquals(Color.White, ThemePalette.of(ThemePreset.NIGHT).highlight)
        val tinted = ThemePalette.tinted(ThemePalette.of(ThemePreset.NIGHT), ImageColors(0xFF22AA44.toInt(), 0xFF102030.toInt()))
        assertEquals(Color(0xFF22AA44), tinted.highlight)
        assertNotEquals(ThemePalette.of(ThemePreset.NIGHT).card, tinted.card)
        val noDark = ThemePalette.tinted(ThemePalette.of(ThemePreset.NIGHT), ImageColors(0xFF22AA44.toInt(), null))
        assertEquals(ThemePalette.of(ThemePreset.NIGHT).card, noDark.card)

        LumenColors.apply(Appearance(theme = ThemePreset.FOREST, surfaces = SurfaceStyle.SOLID, focus = FocusEffect.ZOOM, iconStyle = IconStyle.PLATE), null)
        assertEquals(ThemePalette.of(ThemePreset.FOREST).card, LumenColors.surface(0.5f))
        assertEquals(FocusEffect.ZOOM, LumenColors.focus)
        assertEquals(IconStyle.PLATE, LumenColors.iconStyle)
        LumenColors.apply(Appearance(surfaces = SurfaceStyle.TRANSLUCENT), null)
        assertEquals(0.5f, LumenColors.surface(0.5f).alpha, 0.01f)
        LumenColors.apply(Appearance(surfaces = SurfaceStyle.GLASS, wallpaperColors = true), ImageColors(0xFF336699.toInt(), null))
        assertEquals(Color(0xFF336699), LumenColors.Highlight)
        assertTrue(LumenColors.surface(0.9f).alpha < 0.2f)
        assertTrue(LumenColors.surfaceBorder.alpha > 0.2f)
    }
}
