package be.lumen.tv.support

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import coil.Coil
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.test.FakeImageLoaderEngine
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppFolder
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.DockConfig
import be.lumen.tv.model.DockSurface
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeNote
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.KeyMapping
import be.lumen.tv.model.RowArrangement
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.TileShape
import be.lumen.tv.model.UserCategory
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WidgetKind
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.Base64

/** Apps, réglages et réponses météo fictifs partagés par les tests Robolectric. */
object Fixtures {

    data class FakeApp(
        val packageName: String,
        val label: String,
        val category: Int = ApplicationInfo.CATEGORY_UNDEFINED,
        val game: Boolean = false,
        val leanback: Boolean = true,
    )

    const val NETFLIX = "com.netflix.ninja"
    const val YOUTUBE = "com.google.android.youtube.tv"
    const val SPOTIFY = "com.spotify.tv.android"
    const val GAME = "com.example.racing"
    const val VLC = "org.videolan.vlc"
    const val PLEX = "com.plexapp.android"
    const val NEWS = "com.example.news"
    const val PHOTOS = "com.example.photos"
    const val TOOLS = "com.example.tools"
    const val PHONE_APP = "com.example.phone"

    val apps = listOf(
        FakeApp(NETFLIX, "Netflix", ApplicationInfo.CATEGORY_VIDEO),
        FakeApp(YOUTUBE, "YouTube", ApplicationInfo.CATEGORY_VIDEO),
        FakeApp(SPOTIFY, "Spotify", ApplicationInfo.CATEGORY_AUDIO),
        FakeApp(GAME, "Course", game = true),
        FakeApp(VLC, "VLC"),
        FakeApp(PLEX, "Plex"),
        FakeApp(NEWS, "Infos", ApplicationInfo.CATEGORY_NEWS),
        FakeApp(PHOTOS, "Photos", ApplicationInfo.CATEGORY_IMAGE),
        FakeApp(TOOLS, "Outils", ApplicationInfo.CATEGORY_PRODUCTIVITY),
        FakeApp(PHONE_APP, "Appli téléphone", leanback = false),
    )

    /** Déclare les apps au PackageManager de Robolectric (lanceur TV, ou lanceur téléphone). */
    fun installApps(context: Context) {
        val pm = shadowOf(context.packageManager)
        apps.forEach { app ->
            val category = if (app.leanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER
            pm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(category), resolveInfo(app))
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveInfo(app: FakeApp): ResolveInfo {
        val appInfo = ApplicationInfo().apply {
            packageName = app.packageName
            name = app.label
            nonLocalizedLabel = app.label
            category = app.category
            if (app.game) flags = flags or ApplicationInfo.FLAG_IS_GAME
        }
        return ResolveInfo().apply {
            nonLocalizedLabel = app.label
            activityInfo = ActivityInfo().apply {
                packageName = app.packageName
                name = "${app.packageName}.MainActivity"
                applicationInfo = appInfo
                nonLocalizedLabel = app.label
            }
        }
    }

    /** Vraie image PNG de 1×1 pixel (les premiers octets sont vérifiés par le serveur d'envoi). */
    private val PNG: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
    )

    /** Petite image PNG dans [dir], comme une photo envoyée depuis le téléphone. */
    fun image(dir: File, name: String): File {
        dir.mkdirs()
        return File(dir, name).apply { writeBytes(PNG) }
    }

    /** Coil sans réseau : chaque image demandée (photos Pexels, icônes, fichiers) devient un aplat gris. */
    @OptIn(ExperimentalCoilApi::class)
    fun offlineImages(context: Context) {
        val engine = FakeImageLoaderEngine.Builder().default(ColorDrawable(Color.GRAY)).build()
        Coil.setImageLoader(ImageLoader.Builder(context).components { add(engine) }.build())
    }

    /** Open-Meteo hors-ligne : géocodage puis météo courante. */
    val weather = WeatherRepository { url ->
        if ("geocoding" in url) {
            """{"results":[{"name":"Bruxelles","latitude":50.85,"longitude":4.35}]}"""
        } else {
            """{"current":{"temperature_2m":7.4,"weather_code":61}}"""
        }
    }

    /**
     * Accueil complet : chaque disposition de rangée, tous les widgets, un dossier dans le Dock et un dans une
     * rangée, une grande tuile, des apps personnalisées, verrouillées et masquées, des entrées assignées.
     */
    fun richSettings(tileImage: String = ""): AppSettings {
        val folderDock = AppFolder("folder_dock", "Films", listOf(PLEX, VLC))
        val folderRow = AppFolder("folder_row", "Musique", listOf(SPOTIFY))
        val layout = HomeLayout(
            rows = listOf(
                HomeRow(HomeLayout.SOURCES_ROW_ID, RowKind.SOURCES),
                HomeRow(HomeLayout.CONTINUE_ROW_ID, RowKind.CONTINUE),
                HomeRow("row_channel", RowKind.CHANNEL, channel = FakeTvProvider.YOUTUBE_CHANNEL),
                HomeRow(
                    "row_line", RowKind.APPS, title = "Vidéo", arrangement = RowArrangement.LINE,
                    items = listOf(HomeItem.App(NETFLIX, big = true), HomeItem.App(YOUTUBE), HomeItem.Folder(folderRow.id)),
                ),
                HomeRow(
                    "row_grid", RowKind.APPS, title = "Grille", arrangement = RowArrangement.GRID,
                    items = listOf(HomeItem.App(NEWS), HomeItem.App(PHOTOS), HomeItem.App(TOOLS), HomeItem.App(GAME)),
                ),
                HomeRow(
                    "row_spot", RowKind.APPS, title = "Projecteur", arrangement = RowArrangement.SPOTLIGHT,
                    items = listOf(HomeItem.App(GAME), HomeItem.App(NETFLIX), HomeItem.App(SPOTIFY)),
                ),
                HomeRow(
                    "row_featured", RowKind.APPS, title = "Vedette", arrangement = RowArrangement.FEATURED, hideInKids = true,
                    items = listOf(HomeItem.App(YOUTUBE), HomeItem.App(NETFLIX), HomeItem.App(VLC), HomeItem.App(NEWS), HomeItem.App(PHOTOS)),
                ),
                HomeRow("row_empty", RowKind.APPS, title = "Vide"),
                HomeRow(HomeLayout.WIDGETS_ROW_ID, RowKind.WIDGETS, items = WidgetKind.entries.map { HomeItem.Widget(it) }),
            ),
            dock = DockConfig(
                items = listOf(HomeItem.App(NETFLIX), HomeItem.App(YOUTUBE), HomeItem.Folder(folderDock.id), HomeItem.App(PHONE_APP)),
                surface = DockSurface.DARK,
                fadeAtRest = true,
            ),
            folders = listOf(folderDock, folderRow),
        )
        return AppSettings(
            assignments = mapOf(
                "demo:hdmi1" to InputAssignment(DeviceType.PS5, customName = "Salon"),
                "demo:hdmi2" to InputAssignment(DeviceType.SW2, hideInKids = true, imagePath = tileImage),
                "demo:hdmi3" to InputAssignment(DeviceType.XSX, cecWake = false, gameMode = false),
            ),
            weatherCity = "Bruxelles",
            homeLayout = layout,
            appCustom = mapOf(
                NETFLIX to AppCustom(name = "Films", shape = TileShape.CAPSULE, labelColor = AppCustom.LABEL_COLORS[2]),
                YOUTUBE to AppCustom(shape = TileShape.SQUIRCLE, hideLabel = true),
                NEWS to AppCustom(shape = TileShape.SQUARE),
                PHOTOS to AppCustom(shape = TileShape.ROUNDED, imagePath = tileImage),
            ),
            hiddenApps = setOf(TOOLS),
            lockedApps = setOf(GAME),
            lockedInputs = setOf("demo:hdmi3"),
            userCategories = listOf(UserCategory("cat_kids", "Enfants", listOf(YOUTUBE, GAME)), UserCategory("cat_empty", "Vide")),
            lastApp = NETFLIX,
            lastInput = "demo:hdmi1",
            keyMappings = listOf(
                KeyMapping(android.view.KeyEvent.KEYCODE_HOME, short = KeyAction.LumenHome),
                KeyMapping(android.view.KeyEvent.KEYCODE_PROG_RED, short = KeyAction.Hdmi(1), long = KeyAction.OpenApp(NETFLIX, "Netflix")),
                KeyMapping(android.view.KeyEvent.KEYCODE_PROG_GREEN, short = KeyAction.Default, long = KeyAction.AllApps),
                KeyMapping(0, scanCode = 412, short = KeyAction.Mute),
            ),
            wallpaper = WallpaperChoice.None,
            homeNote = HomeNote("Pizza à 19 h", "Sara", expiresAt = NOTE_EXPIRES),
        )
    }

    /** 1er janvier 2100 : la note de l'accueil riche ne s'efface pas pendant les tests (horloge simulée). */
    const val NOTE_EXPIRES = 4_102_444_800_000L
}
