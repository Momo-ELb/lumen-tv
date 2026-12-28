package be.lumen.tv.model

import androidx.annotation.StringRes
import be.lumen.tv.R
import org.json.JSONArray
import org.json.JSONObject

/** Thèmes prêts : couleurs des surfaces et de l'accent (le fond reste noir pour l'OLED). */
enum class ThemePreset(@StringRes val labelRes: Int) {
    NIGHT(R.string.theme_night),
    SLATE(R.string.theme_slate),
    OCEAN(R.string.theme_ocean),
    FOREST(R.string.theme_forest),
    SAND(R.string.theme_sand),
}

/** Comment un élément montre qu'il a le focus (toujours via FocusSurface). */
enum class FocusEffect(@StringRes val labelRes: Int) {
    /** Bord blanc + zoom + halo (style d'origine). */
    GLOW(R.string.focus_glow),

    /** Bord blanc + zoom, sans halo. */
    BORDER(R.string.focus_border),

    /** Zoom seul (plus marqué), sans bord ni halo. */
    ZOOM(R.string.focus_zoom),

    /** Bord seul, sans zoom ni halo : le plus calme. */
    SUBTLE(R.string.focus_subtle),
}

/** Polices libres de droits embarquées (SIL Open Font License), ou celle du système. */
enum class FontChoice(@StringRes val labelRes: Int) {
    SYSTEM(R.string.font_system),
    LEXEND(R.string.font_lexend),
    NUNITO(R.string.font_nunito),
    ATKINSON(R.string.font_atkinson),
    SPACE_GROTESK(R.string.font_space_grotesk),
}

/** Aspect des cartes de l'accueil (capsule, widgets, tuiles, Dock, lecteur, note). */
enum class SurfaceStyle(@StringRes val labelRes: Int) {
    SOLID(R.string.surface_solid),
    TRANSLUCENT(R.string.surface_translucent_cards),

    /** Verre : surface claire translucide ; fond flouté dessous sur Android 12+ (pas sur la AG9). */
    GLASS(R.string.surface_glass),
}

/** Style des icônes d'apps générées à partir du logo de l'app. */
enum class IconStyle(@StringRes val labelRes: Int) {
    ORIGINAL(R.string.icon_style_original),

    /** L'icône sur un carré arrondi de sa couleur dominante. */
    PLATE(R.string.icon_style_plate),

    /** L'icône en gris dans un cercle clair. */
    OUTLINE(R.string.icon_style_outline),

    /** L'icône teintée de l'accent, avec une lueur. */
    NEON(R.string.icon_style_neon),
}

/** Apparence complète de Lumen, enregistrée en JSON (réglages et « looks »). */
data class Appearance(
    val theme: ThemePreset = ThemePreset.NIGHT,
    /** Accent et teinte des surfaces tirés du fond d'écran (Palette) au lieu du thème. */
    val wallpaperColors: Boolean = false,
    val focus: FocusEffect = FocusEffect.GLOW,
    val font: FontChoice = FontChoice.SYSTEM,
    val surfaces: SurfaceStyle = SurfaceStyle.TRANSLUCENT,
    /** Paquet du pack d'icônes (format appfilter.xml), vide = icônes des apps. */
    val iconPack: String = "",
    val iconStyle: IconStyle = IconStyle.ORIGINAL,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("theme", theme.name)
        .put("wallpaperColors", wallpaperColors)
        .put("focus", focus.name)
        .put("font", font.name)
        .put("surfaces", surfaces.name)
        .put("iconPack", iconPack)
        .put("iconStyle", iconStyle.name)

    companion object {
        private inline fun <reified E : Enum<E>> JSONObject.enumOr(key: String, default: E): E =
            runCatching { enumValueOf<E>(optString(key)) }.getOrDefault(default)

        fun fromJson(o: JSONObject?): Appearance {
            if (o == null) return Appearance()
            val d = Appearance()
            return Appearance(
                theme = o.enumOr("theme", d.theme),
                wallpaperColors = o.optBoolean("wallpaperColors", d.wallpaperColors),
                focus = o.enumOr("focus", d.focus),
                font = o.enumOr("font", d.font),
                surfaces = o.enumOr("surfaces", d.surfaces),
                iconPack = o.optString("iconPack", ""),
                iconStyle = o.enumOr("iconStyle", d.iconStyle),
            )
        }
    }
}

/** Un look enregistré : une apparence nommée, à réappliquer d'un clic. */
data class SavedLook(val id: String, val name: String, val appearance: Appearance) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("appearance", appearance.toJson())

    companion object {
        const val MAX_LOOKS = 12

        fun fromJson(o: JSONObject): SavedLook? = SavedLook(
            id = o.optString("id").ifBlank { return null },
            name = o.optString("name", ""),
            appearance = Appearance.fromJson(o.optJSONObject("appearance")),
        )

        fun listToJson(looks: List<SavedLook>): String = JSONArray().apply { looks.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(text: String?): List<SavedLook> =
            if (text.isNullOrBlank()) emptyList() else runCatching { JSONArray(text).objects().mapNotNull(::fromJson) }.getOrDefault(emptyList())
    }
}

/**
 * Scénarios d'accueil : une présentation complète appliquée d'un coup. Les apps, dossiers et rangées
 * de l'utilisateur sont gardés ; seuls l'ordre, les dispositions et l'affichage changent.
 */
enum class HomeScenario(@StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    DEFAULT(R.string.scenario_default, R.string.scenario_default_desc),

    /** Grande horloge et Dock ; les rangées sont masquées (pas supprimées). */
    ZEN(R.string.scenario_zen, R.string.scenario_zen_desc),

    /** Reprendre et rangées des apps d'abord, apps en Projecteur, fond plus sombre. */
    CINEMA(R.string.scenario_cinema, R.string.scenario_cinema_desc),

    /** Toutes les rangées d'apps en grille. */
    MOSAIC(R.string.scenario_mosaic, R.string.scenario_mosaic_desc),

    /** Widgets en haut, puis sources et apps. */
    DESK(R.string.scenario_desk, R.string.scenario_desk_desc),
}

/** Applique un scénario à une mise en page ([newId] fabrique l'identifiant d'une rangée à créer). */
fun HomeLayout.withScenario(scenario: HomeScenario, newId: (String) -> String): HomeLayout {
    fun of(vararg kinds: RowKind) = rows.filter { it.kind in kinds }
    fun ensureContinue(list: List<HomeRow>) =
        if (list.any { it.kind == RowKind.CONTINUE }) list else list + HomeRow(newId("continue"), RowKind.CONTINUE)
    fun ensureWidgets(list: List<HomeRow>) = if (list.any { it.kind == RowKind.WIDGETS }) {
        list
    } else {
        list + HomeRow(newId("widgets"), RowKind.WIDGETS, items = listOf(WidgetKind.CLOCK, WidgetKind.WEATHER, WidgetKind.SYSTEM).map { HomeItem.Widget(it) })
    }
    fun apps(arrangement: RowArrangement?) =
        of(RowKind.APPS).map { if (arrangement == null) it else it.copy(arrangement = arrangement) }

    val ordered = when (scenario) {
        HomeScenario.DEFAULT, HomeScenario.ZEN ->
            of(RowKind.SOURCES) + of(RowKind.CONTINUE) + of(RowKind.CHANNEL) + apps(if (scenario == HomeScenario.DEFAULT) RowArrangement.LINE else null) + of(RowKind.WIDGETS)
        HomeScenario.CINEMA ->
            ensureContinue(of(RowKind.CONTINUE)) + of(RowKind.CHANNEL) + apps(RowArrangement.SPOTLIGHT) + of(RowKind.SOURCES) + of(RowKind.WIDGETS)
        HomeScenario.MOSAIC ->
            of(RowKind.SOURCES) + apps(RowArrangement.GRID) + of(RowKind.CONTINUE) + of(RowKind.CHANNEL) + of(RowKind.WIDGETS)
        HomeScenario.DESK ->
            ensureWidgets(of(RowKind.WIDGETS)) + of(RowKind.SOURCES) + apps(RowArrangement.LINE) + of(RowKind.CONTINUE) + of(RowKind.CHANNEL)
    }
    val capsule = when (scenario) {
        HomeScenario.DESK -> capsule.copy(input = true, weather = true, network = true, date = true)
        else -> capsule
    }
    return copy(rows = ordered, scenario = scenario, capsule = capsule)
}

/** Voile conseillé pour un scénario (Cinéma assombrit davantage le fond). */
fun HomeScenario.suggestedDim(current: Int): Int = if (this == HomeScenario.CINEMA) maxOf(current, 70) else current
