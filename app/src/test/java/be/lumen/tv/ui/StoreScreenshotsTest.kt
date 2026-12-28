package be.lumen.tv.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.data.WeatherRepository
import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.DockConfig
import be.lumen.tv.model.DockSurface
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.HouseSettings
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KidsTimer
import be.lumen.tv.model.RowKind
import be.lumen.tv.model.WallpaperChoice
import be.lumen.tv.model.WidgetKind
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.Fixtures
import be.lumen.tv.support.LumenAppTest
import be.lumen.tv.support.RealTime
import coil.Coil
import coil.ImageLoader
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Captures 1920 × 1080 de la fiche Google Play, faites avec la vraie app (rendu natif de Robolectric) dans les
 * 8 langues : app/build/store/<langue Play>/N_ecran.png (zippées par la CI dans la release).
 * Apps fictives renommées, entrées HDMI sans nom de console, fond dessiné ici : aucune marque à l'écran.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "en-rUS-$STORE")
class StoreScreenshotsTest : LumenAppTest() {

    @BindValue
    @JvmField
    val weather: WeatherRepository = Fixtures.weather

    @Test fun en() = shoot("en-US")

    @Test @Config(qualifiers = "fr-rFR-$STORE")
    fun fr() = shoot("fr-FR")

    @Test @Config(qualifiers = "nl-rNL-$STORE")
    fun nl() = shoot("nl-NL")

    @Test @Config(qualifiers = "ru-rRU-$STORE")
    fun ru() = shoot("ru-RU")

    @Test @Config(qualifiers = "es-rES-$STORE")
    fun es() = shoot("es-ES")

    @Test @Config(qualifiers = "it-rIT-$STORE")
    fun it() = shoot("it-IT")

    @Test @Config(qualifiers = "tr-rTR-$STORE")
    fun tr() = shoot("tr-TR")

    @Test @Config(qualifiers = "ar-ldrtl-$STORE")
    fun ar() = shoot("ar")

    private fun shoot(folder: String) {
        Coil.setImageLoader(ImageLoader.Builder(context).build())
        val base = storeSettings(wallpaper())
        val out = File("build/store/$folder").apply { mkdirs() }

        driver.reset(base)
        RealTime.sleep(SETTLE_MS)
        capture(out, "1_accueil")

        driver.reset(base.copy(homeLayout = widgetsHome(base.homeLayout)))
        RealTime.sleep(SETTLE_MS)
        capture(out, "2_widgets")

        driver.reset(base)
        vm.navigate(Screen.House)
        driver.waitFor { vm.house.value.entities.isNotEmpty() }
        RealTime.sleep(SETTLE_MS)
        capture(out, "3_maison")

        driver.reset(base)
        vm.navigate(Screen.AllApps)
        RealTime.sleep(SETTLE_MS)
        capture(out, "4_apps")

        driver.reset(base)
        vm.navigate(Screen.Appearance)
        RealTime.sleep(SETTLE_MS)
        capture(out, "5_apparence")

        driver.reset(base.copy(kidsPin = "1234", kidsTimer = KidsTimer(endsAt = 1L, minutes = 45, finished = true)))
        RealTime.sleep(SETTLE_MS)
        capture(out, "6_minuteur")
    }

    private fun capture(dir: File, name: String) {
        compose.waitForIdle()
        val shot = compose.onRoot().captureToImage().asAndroidBitmap()
        val bitmap = if (shot.width == WIDTH && shot.height == HEIGHT) shot else Bitmap.createScaledBitmap(shot, WIDTH, HEIGHT, true)
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(WIDTH, bitmap.width)
    }

    /** Fond doux (bleu nuit, halo turquoise) : aucune photo d'autrui dans la fiche. */
    private fun wallpaper(): String {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), intArrayOf(0xFF1E3A5F.toInt(), 0xFF0F2A3D.toInt(), 0xFF07090C.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = RadialGradient(WIDTH * 0.78f, HEIGHT * 0.2f, WIDTH * 0.45f, intArrayOf(0x8814B8A6.toInt(), 0x0014B8A6), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        val file = File(context.filesDir, "phone_photos/store-wallpaper.png").apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private fun storeSettings(wallpaper: String): AppSettings {
        val apps = listOf(Fixtures.NETFLIX, Fixtures.YOUTUBE, Fixtures.SPOTIFY, Fixtures.GAME, Fixtures.VLC, Fixtures.PLEX, Fixtures.NEWS, Fixtures.PHOTOS)
        val custom = storeApps()
        val layout = HomeLayout(
            rows = listOf(
                HomeRow(HomeLayout.SOURCES_ROW_ID, RowKind.SOURCES),
                HomeRow("store_apps", RowKind.APPS, items = apps.map { HomeItem.App(it) }),
            ),
            dock = DockConfig(items = apps.take(4).map { HomeItem.App(it) }, surface = DockSurface.DARK),
        )
        return rich.copy(
            wallpaper = WallpaperChoice.Uploaded(wallpaper),
            homeLayout = layout,
            homeNote = null,
            assignments = mapOf(
                "demo:hdmi1" to InputAssignment(DeviceType.PC, customName = "Console"),
                "demo:hdmi2" to InputAssignment(DeviceType.BOX, customName = "Box"),
                "demo:hdmi3" to InputAssignment(DeviceType.OTHER, customName = "Blu-ray"),
            ),
            appCustom = custom,
            hiddenApps = emptySet(),
            lockedApps = emptySet(),
            lockedInputs = emptySet(),
            house = HouseSettings(FakeGallery.HA, favorites = listOf("light.salon", "scene.cinema", "cover.volets_salon")),
            kidsMode = false,
            kidsPin = "",
        )
    }

    /**
     * Apps fictives aux noms génériques, chacune avec une image de tuile dessinée ici (dégradé + forme simple) :
     * aucune icône ni bannière d'une vraie app dans la fiche.
     */
    private fun storeApps(): Map<String, AppCustom> {
        val apps = listOf(
            Triple(Fixtures.NETFLIX, "Movies", Glyph.PLAY), Triple(Fixtures.YOUTUBE, "Clips", Glyph.BARS),
            Triple(Fixtures.SPOTIFY, "Music", Glyph.WAVE), Triple(Fixtures.GAME, "Racing", Glyph.CHEVRON),
            Triple(Fixtures.VLC, "Player", Glyph.RING), Triple(Fixtures.PLEX, "Library", Glyph.GRID),
            Triple(Fixtures.NEWS, "News", Glyph.LINES), Triple(Fixtures.PHOTOS, "Photos", Glyph.PEAK),
            Triple(Fixtures.TOOLS, "Tools", Glyph.GRID), Triple(Fixtures.PHONE_APP, "Remote", Glyph.RING),
        )
        val colors = listOf(0xFF2563EB, 0xFF0D9488, 0xFF7C3AED, 0xFFEA580C, 0xFFDB2777, 0xFF059669, 0xFF0284C7, 0xFFCA8A04, 0xFF475569, 0xFF4F46E5)
        return apps.mapIndexed { index, (pkg, name, glyph) ->
            pkg to AppCustom(name = name, imagePath = tileImage("store-app-$index.png", colors[index].toInt(), glyph))
        }.toMap()
    }

    private enum class Glyph { PLAY, BARS, WAVE, CHEVRON, RING, GRID, LINES, PEAK }

    private fun tileImage(name: String, color: Int, glyph: Glyph): String {
        val w = 640f
        val h = 360f
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w, h, intArrayOf(color, darker(color)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = 0xF2FFFFFF.toInt()
        val cx = w / 2
        val cy = h * 0.42f
        val r = h * 0.2f
        when (glyph) {
            Glyph.PLAY -> canvas.drawPath(Path().apply { moveTo(cx - r * 0.7f, cy - r); lineTo(cx + r, cy); lineTo(cx - r * 0.7f, cy + r); close() }, paint)
            Glyph.BARS -> repeat(3) { i -> canvas.drawRoundRect(RectF(cx - r + i * r * 0.75f, cy - r * (0.4f + i * 0.3f), cx - r + i * r * 0.75f + r * 0.5f, cy + r), 8f, 8f, paint) }
            Glyph.WAVE -> repeat(5) { i ->
                val bar = r * listOf(0.5f, 0.9f, 1.3f, 0.9f, 0.5f)[i]
                canvas.drawRoundRect(RectF(cx - r * 1.2f + i * r * 0.5f, cy - bar, cx - r * 1.2f + i * r * 0.5f + r * 0.3f, cy + bar), 10f, 10f, paint)
            }
            Glyph.CHEVRON -> canvas.drawPath(Path().apply { moveTo(cx - r, cy - r); lineTo(cx + r * 0.2f, cy - r); lineTo(cx + r, cy); lineTo(cx + r * 0.2f, cy + r); lineTo(cx - r, cy + r); lineTo(cx - r * 0.2f, cy); close() }, paint)
            Glyph.RING -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = r * 0.35f
                canvas.drawCircle(cx, cy, r * 0.8f, paint)
                paint.style = Paint.Style.FILL
            }
            Glyph.GRID -> for (i in 0..1) for (j in 0..1) canvas.drawRoundRect(RectF(cx - r + i * r * 1.1f, cy - r + j * r * 1.1f, cx - r + i * r * 1.1f + r * 0.9f, cy - r + j * r * 1.1f + r * 0.9f), 10f, 10f, paint)
            Glyph.LINES -> repeat(3) { i -> canvas.drawRoundRect(RectF(cx - r * 1.3f, cy - r + i * r * 0.8f, cx + r * (if (i == 2) 0.4f else 1.3f), cy - r + i * r * 0.8f + r * 0.4f), 8f, 8f, paint) }
            Glyph.PEAK -> {
                canvas.drawPath(Path().apply { moveTo(cx - r * 1.4f, cy + r); lineTo(cx - r * 0.3f, cy - r * 0.6f); lineTo(cx + r * 0.4f, cy + r * 0.3f); lineTo(cx + r * 0.8f, cy - r * 0.1f); lineTo(cx + r * 1.4f, cy + r); close() }, paint)
                canvas.drawCircle(cx + r * 0.9f, cy - r * 0.8f, r * 0.3f, paint)
            }
        }
        val file = File(context.filesDir, "tile_images/$name").apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private fun darker(color: Int): Int {
        val r = (color shr 16 and 0xFF) * 6 / 10
        val g = (color shr 8 and 0xFF) * 6 / 10
        val b = (color and 0xFF) * 6 / 10
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun widgetsHome(home: HomeLayout): HomeLayout = home.copy(
        rows = listOf(
            HomeRow("store_widgets", RowKind.WIDGETS, items = listOf(WidgetKind.CLOCK, WidgetKind.WEATHER, WidgetKind.HOUSE, WidgetKind.TIMER).map { HomeItem.Widget(it) }),
        ) + home.rows,
    )

    private companion object {
        const val WIDTH = 1920
        const val HEIGHT = 1080
        const val SETTLE_MS = 1_500L
    }
}

/** 960 × 540 dp en densité 2× = 1920 × 1080 px, comme la Sony AG9. */
private const val STORE = "w960dp-h540dp-land-xhdpi"
