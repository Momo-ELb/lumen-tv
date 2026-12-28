package be.lumen.tv.model

import org.json.JSONArray
import org.json.JSONObject

/** Disposition des tuiles d'une rangée d'apps. */
enum class RowArrangement { LINE, GRID, SPOTLIGHT, FEATURED }

/** Widgets disponibles dans une rangée de widgets. */
/**
 * Widgets d'une rangée. v0.4 : horloge, météo, système, dernière app ; v0.8 : météo de 3 villes, agenda ICS,
 * actualités RSS / Atom, marchés (BCE, crypto), réseau, note du téléphone, QR du Wi-Fi invités.
 */
enum class WidgetKind {
    CLOCK, WEATHER, SYSTEM, LAST_APP, CITIES, AGENDA, NEWS, MARKETS, NETWORK, NOTE, WIFI_QR,

    /** v0.9 : favoris Home Assistant, minuteur enfant. */
    HOUSE, TIMER;

    companion object {
        /** Widgets d'une nouvelle rangée de widgets. */
        val DEFAULT_ROW = listOf(CLOCK, WEATHER, SYSTEM, LAST_APP)
    }
}

/**
 * Ce que contient une rangée. CONTINUE = « Reprendre » (Watch Next de toutes les apps),
 * CHANNEL = une rangée de contenu proposée par une app ([HomeRow.channel]).
 */
enum class RowKind { SOURCES, APPS, WIDGETS, CONTINUE, CHANNEL }

enum class DockSurface { DARK, TRANSLUCENT, NONE }

enum class DockSize(val scale: Float) { SMALL(0.85f), NORMAL(1f), LARGE(1.2f) }

/** Taille du contenu de toute l'interface (facteur appliqué à la densité). */
enum class UiScale(val factor: Float) { SMALL(0.9f), NORMAL(1f), LARGE(1.12f), XLARGE(1.25f) }

/** Un élément d'une rangée ou du Dock. */
sealed class HomeItem {
    data class App(val packageName: String, val big: Boolean = false) : HomeItem()
    data class Folder(val id: String) : HomeItem()
    data class Widget(val kind: WidgetKind) : HomeItem()

    fun serialize(): String = when (this) {
        is App -> if (big) "app2:$packageName" else "app:$packageName"
        is Folder -> "folder:$id"
        is Widget -> "widget:${kind.name}"
    }

    companion object {
        fun parse(s: String): HomeItem? = when {
            s.startsWith("app2:") -> App(s.removePrefix("app2:"), big = true)
            s.startsWith("app:") -> App(s.removePrefix("app:"))
            s.startsWith("folder:") -> Folder(s.removePrefix("folder:"))
            s.startsWith("widget:") -> runCatching { Widget(WidgetKind.valueOf(s.removePrefix("widget:"))) }.getOrNull()
            else -> null
        }
    }
}

/** Où se trouve un élément : le Dock, une rangée ou un dossier. */
sealed class HomeContainer {
    object Dock : HomeContainer()
    data class Row(val id: String) : HomeContainer()
    data class Folder(val id: String) : HomeContainer()
}

data class HomeRow(
    val id: String,
    val kind: RowKind,
    /** Titre choisi par l'utilisateur ; vide = titre par défaut traduit (Sources, Widgets…). */
    val title: String = "",
    val arrangement: RowArrangement = RowArrangement.LINE,
    val items: List<HomeItem> = emptyList(),
    val hideInKids: Boolean = false,
    /** Rangée de contenu (CHANNEL) : chaîne de l'app, « paquet/identifiant » ([ContentChannel.key]). */
    val channel: String = "",
) {
    /** Paquet de l'app qui fournit une rangée de contenu. */
    val channelPackage: String get() = channel.substringBefore('/')

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("kind", kind.name)
        .put("title", title)
        .put("arrangement", arrangement.name)
        .put("items", JSONArray().apply { items.forEach { put(it.serialize()) } })
        .put("hideInKids", hideInKids)
        .put("channel", channel)

    companion object {
        fun fromJson(o: JSONObject): HomeRow? {
            val kind = runCatching { RowKind.valueOf(o.getString("kind")) }.getOrNull() ?: return null
            return HomeRow(
                id = o.optString("id").ifBlank { return null },
                kind = kind,
                title = o.optString("title", ""),
                arrangement = runCatching { RowArrangement.valueOf(o.optString("arrangement")) }.getOrDefault(RowArrangement.LINE),
                items = o.optJSONArray("items").strings().mapNotNull(HomeItem::parse),
                hideInKids = o.optBoolean("hideInKids", false),
                channel = o.optString("channel", ""),
            )
        }
    }
}

data class AppFolder(val id: String, val name: String, val apps: List<String> = emptyList()) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("apps", JSONArray().apply { apps.forEach { put(it) } })

    companion object {
        fun fromJson(o: JSONObject): AppFolder? = AppFolder(
            id = o.optString("id").ifBlank { return null },
            name = o.optString("name", ""),
            apps = o.optJSONArray("apps").strings(),
        )
    }
}

data class DockConfig(
    val items: List<HomeItem> = emptyList(),
    val surface: DockSurface = DockSurface.TRANSLUCENT,
    val size: DockSize = DockSize.NORMAL,
    val fadeAtRest: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("items", JSONArray().apply { items.forEach { put(it.serialize()) } })
        .put("surface", surface.name)
        .put("size", size.name)
        .put("fadeAtRest", fadeAtRest)

    companion object {
        fun fromJson(o: JSONObject): DockConfig = DockConfig(
            items = o.optJSONArray("items").strings().mapNotNull(HomeItem::parse).filter { it !is HomeItem.Widget },
            surface = runCatching { DockSurface.valueOf(o.optString("surface")) }.getOrDefault(DockSurface.TRANSLUCENT),
            size = runCatching { DockSize.valueOf(o.optString("size")) }.getOrDefault(DockSize.NORMAL),
            fadeAtRest = o.optBoolean("fadeAtRest", false),
        )
    }
}

/** Ce que la capsule d'état affiche en haut de l'accueil. */
data class StatusCapsule(
    val input: Boolean = true,
    val weather: Boolean = true,
    val network: Boolean = true,
    val date: Boolean = true,
    /** Mini-lecteur « Lecture en cours » sous la capsule (si une app joue quelque chose). */
    val nowPlaying: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("input", input).put("weather", weather).put("network", network).put("date", date)
        .put("nowPlaying", nowPlaying)

    companion object {
        fun fromJson(o: JSONObject): StatusCapsule = StatusCapsule(
            input = o.optBoolean("input", true),
            weather = o.optBoolean("weather", true),
            network = o.optBoolean("network", true),
            date = o.optBoolean("date", true),
            nowPlaying = o.optBoolean("nowPlaying", true),
        )
    }
}

/**
 * Mise en page complète de l'accueil : rangées (de haut en bas), Dock, dossiers, taille, capsule.
 * Toutes les opérations rendent une nouvelle mise en page (immuable), ce qui les rend faciles à tester.
 */
data class HomeLayout(
    val rows: List<HomeRow> = emptyList(),
    val dock: DockConfig = DockConfig(),
    val folders: List<AppFolder> = emptyList(),
    val uiScale: UiScale = UiScale.NORMAL,
    val capsule: StatusCapsule = StatusCapsule(),
    /** Dernier scénario appliqué (v0.6) ; ZEN change l'affichage (grande horloge, rangées masquées). */
    val scenario: HomeScenario = HomeScenario.DEFAULT,
) {

    // ---- Lecture ---------------------------------------------------------------------------

    fun row(id: String): HomeRow? = rows.firstOrNull { it.id == id }

    fun folder(id: String): AppFolder? = folders.firstOrNull { it.id == id }

    val appRows: List<HomeRow> get() = rows.filter { it.kind == RowKind.APPS }

    fun items(container: HomeContainer): List<HomeItem> = when (container) {
        HomeContainer.Dock -> dock.items
        is HomeContainer.Row -> row(container.id)?.items.orEmpty()
        is HomeContainer.Folder -> folder(container.id)?.apps.orEmpty().map { HomeItem.App(it) }
    }

    fun contains(container: HomeContainer, packageName: String): Boolean =
        items(container).any { it is HomeItem.App && it.packageName == packageName }

    /** Toutes les apps placées sur l'accueil (Dock, rangées, dossiers), sans doublon. */
    fun allPackages(includeKidsHidden: Boolean = true): Set<String> {
        val result = LinkedHashSet<String>()
        fun collect(items: List<HomeItem>) = items.forEach { item ->
            when (item) {
                is HomeItem.App -> result += item.packageName
                is HomeItem.Folder -> folder(item.id)?.apps?.let(result::addAll)
                is HomeItem.Widget -> Unit
            }
        }
        collect(dock.items)
        rows.filter { includeKidsHidden || !it.hideInKids }.forEach { collect(it.items) }
        return result
    }

    // ---- Rangées ---------------------------------------------------------------------------

    fun addRow(row: HomeRow): HomeLayout = copy(rows = rows + row)

    fun updateRow(id: String, block: (HomeRow) -> HomeRow): HomeLayout =
        copy(rows = rows.map { if (it.id == id) block(it) else it })

    /** La rangée Sources ne se supprime pas (elle peut seulement être déplacée). */
    fun deleteRow(id: String): HomeLayout =
        copy(rows = rows.filterNot { it.id == id && it.kind != RowKind.SOURCES })

    fun moveRow(id: String, delta: Int): HomeLayout = copy(rows = rows.moved({ it.id == id }, delta))

    // ---- Éléments (Dock, rangée, dossier) ----------------------------------------------------

    fun add(container: HomeContainer, item: HomeItem): HomeLayout {
        if (item is HomeItem.App && contains(container, item.packageName)) return this
        return when (container) {
            HomeContainer.Dock -> if (item is HomeItem.Widget) this else copy(dock = dock.copy(items = dock.items + item))
            is HomeContainer.Row -> updateRow(container.id) { r ->
                val allowed = when (r.kind) {
                    RowKind.APPS -> item !is HomeItem.Widget
                    RowKind.WIDGETS -> item is HomeItem.Widget
                    RowKind.SOURCES, RowKind.CONTINUE, RowKind.CHANNEL -> false
                }
                if (allowed && item !in r.items) r.copy(items = r.items + item) else r
            }
            is HomeContainer.Folder -> if (item is HomeItem.App) {
                updateFolder(container.id) { f -> f.copy(apps = f.apps + item.packageName) }
            } else {
                this
            }
        }
    }

    fun remove(container: HomeContainer, item: HomeItem): HomeLayout = when (container) {
        HomeContainer.Dock -> copy(dock = dock.copy(items = dock.items.filterNot { it.sameAs(item) }))
        is HomeContainer.Row -> updateRow(container.id) { r -> r.copy(items = r.items.filterNot { it.sameAs(item) }) }
        is HomeContainer.Folder -> if (item is HomeItem.App) {
            updateFolder(container.id) { f -> f.copy(apps = f.apps - item.packageName) }
        } else {
            this
        }
    }

    fun move(container: HomeContainer, item: HomeItem, delta: Int): HomeLayout = when (container) {
        HomeContainer.Dock -> copy(dock = dock.copy(items = dock.items.moved({ it.sameAs(item) }, delta)))
        is HomeContainer.Row -> updateRow(container.id) { r -> r.copy(items = r.items.moved({ it.sameAs(item) }, delta)) }
        is HomeContainer.Folder -> if (item is HomeItem.App) {
            updateFolder(container.id) { f -> f.copy(apps = f.apps.moved({ it == item.packageName }, delta)) }
        } else {
            this
        }
    }

    /**
     * Réordonne le Dock selon [keys] ([HomeItem.serialize]) : les clés inconnues sont ignorées,
     * les éléments absents de la liste gardent leur ordre, à la fin.
     */
    fun reorderDock(keys: List<String>): HomeLayout {
        val byKey = dock.items.associateBy { it.serialize() }
        val ordered = keys.distinct().mapNotNull(byKey::get)
        val rest = dock.items.filterNot { it in ordered }
        return copy(dock = dock.copy(items = ordered + rest))
    }

    /** Rangée « Reprendre » présente ? */
    val hasContinueRow: Boolean get() = rows.any { it.kind == RowKind.CONTINUE }

    /** Insère une rangée juste sous la rangée Sources (ou en haut s'il n'y en a pas). */
    fun addRowBelowSources(row: HomeRow): HomeLayout {
        val index = rows.indexOfFirst { it.kind == RowKind.SOURCES }
        return copy(rows = rows.toMutableList().apply { add(index + 1, row) })
    }

    /** Grande tuile (×2) ou tuile normale, dans une rangée d'apps. */
    fun toggleBig(rowId: String, packageName: String): HomeLayout = updateRow(rowId) { r ->
        r.copy(items = r.items.map { if (it is HomeItem.App && it.packageName == packageName) it.copy(big = !it.big) else it })
    }

    // ---- Dossiers ----------------------------------------------------------------------------

    fun updateFolder(id: String, block: (AppFolder) -> AppFolder): HomeLayout =
        copy(folders = folders.map { if (it.id == id) block(it) else it })

    /** Crée un dossier contenant [packageName], placé à l'endroit où se trouvait l'app dans [container]. */
    fun createFolder(id: String, name: String, container: HomeContainer, packageName: String): HomeLayout {
        val folderItem = HomeItem.Folder(id)
        val withFolder = copy(folders = folders + AppFolder(id, name, listOf(packageName)))
        fun replaceIn(items: List<HomeItem>): List<HomeItem> {
            val index = items.indexOfFirst { it is HomeItem.App && it.packageName == packageName }
            return if (index >= 0) items.toMutableList().apply { set(index, folderItem) } else items + folderItem
        }
        return when (container) {
            HomeContainer.Dock -> withFolder.copy(dock = dock.copy(items = replaceIn(dock.items)))
            is HomeContainer.Row -> withFolder.updateRow(container.id) { it.copy(items = replaceIn(it.items)) }
            is HomeContainer.Folder -> withFolder.copy(dock = dock.copy(items = dock.items + folderItem))
        }
    }

    /** Dissout un dossier : ses apps reprennent sa place, dans l'ordre. */
    fun dissolveFolder(id: String): HomeLayout {
        val folder = folder(id) ?: return this
        val apps = folder.apps.map { HomeItem.App(it) }
        fun expand(items: List<HomeItem>): List<HomeItem> = items.flatMap { item ->
            if (item is HomeItem.Folder && item.id == id) apps.filterNot { a -> items.any { it.sameAs(a) } } else listOf(item)
        }
        return copy(
            folders = folders.filterNot { it.id == id },
            dock = dock.copy(items = expand(dock.items)),
            rows = rows.map { it.copy(items = expand(it.items)) },
        )
    }

    /** Retire partout une app désinstallée ou masquée. */
    fun forget(packageName: String): HomeLayout = copy(
        dock = dock.copy(items = dock.items.filterNot { it is HomeItem.App && it.packageName == packageName }),
        rows = rows.map { r -> r.copy(items = r.items.filterNot { it is HomeItem.App && it.packageName == packageName }) },
        folders = folders.map { it.copy(apps = it.apps - packageName) },
    )

    fun toJson(): JSONObject = JSONObject()
        .put("version", VERSION)
        .put("rows", JSONArray().apply { rows.forEach { put(it.toJson()) } })
        .put("dock", dock.toJson())
        .put("folders", JSONArray().apply { folders.forEach { put(it.toJson()) } })
        .put("uiScale", uiScale.name)
        .put("capsule", capsule.toJson())
        .put("scenario", scenario.name)

    companion object {
        const val SOURCES_ROW_ID = "sources"
        const val WIDGETS_ROW_ID = "widgets"
        const val CONTINUE_ROW_ID = "continue"

        /** Version du format : 2 = v0.5 (rangée « Reprendre » ajoutée une fois aux accueils existants). */
        const val VERSION = 2

        /** Accueil par défaut : Sources, Reprendre, widgets, et le Dock avec les anciens favoris (v0.3). */
        fun default(favorites: List<String> = emptyList()): HomeLayout = HomeLayout(
            rows = listOf(
                HomeRow(SOURCES_ROW_ID, RowKind.SOURCES),
                HomeRow(CONTINUE_ROW_ID, RowKind.CONTINUE),
                HomeRow(
                    WIDGETS_ROW_ID,
                    RowKind.WIDGETS,
                    items = listOf(HomeItem.Widget(WidgetKind.WEATHER), HomeItem.Widget(WidgetKind.SYSTEM), HomeItem.Widget(WidgetKind.LAST_APP)),
                ),
            ),
            dock = DockConfig(items = favorites.map { HomeItem.App(it) }),
        )

        fun fromJson(o: JSONObject): HomeLayout {
            val parsed = o.optJSONArray("rows").objects().mapNotNull(HomeRow::fromJson).distinctBy { it.id }
            // La rangée Sources existe toujours, une seule fois.
            var rows = if (parsed.none { it.kind == RowKind.SOURCES }) listOf(HomeRow(SOURCES_ROW_ID, RowKind.SOURCES)) + parsed else parsed
            // Accueil d'avant la v0.5 : « Reprendre » est ajoutée une seule fois, sous les Sources.
            if (o.optInt("version", 1) < 2 && rows.none { it.kind == RowKind.CONTINUE }) {
                val index = rows.indexOfFirst { it.kind == RowKind.SOURCES }
                rows = rows.toMutableList().apply { add(index + 1, HomeRow(CONTINUE_ROW_ID, RowKind.CONTINUE)) }
            }
            return HomeLayout(
                rows = rows,
                dock = o.optJSONObject("dock")?.let(DockConfig::fromJson) ?: DockConfig(),
                folders = o.optJSONArray("folders").objects().mapNotNull(AppFolder::fromJson),
                uiScale = runCatching { UiScale.valueOf(o.optString("uiScale")) }.getOrDefault(UiScale.NORMAL),
                capsule = o.optJSONObject("capsule")?.let(StatusCapsule::fromJson) ?: StatusCapsule(),
                scenario = runCatching { HomeScenario.valueOf(o.optString("scenario")) }.getOrDefault(HomeScenario.DEFAULT),
            )
        }
    }
}

private fun HomeItem.sameAs(other: HomeItem): Boolean = when {
    this is HomeItem.App && other is HomeItem.App -> packageName == other.packageName
    else -> this == other
}

/** Déplace l'élément trouvé de [delta] places (borné aux extrémités). */
internal fun <T> List<T>.moved(predicate: (T) -> Boolean, delta: Int): List<T> {
    val from = indexOfFirst(predicate)
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, lastIndex)
    if (from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
