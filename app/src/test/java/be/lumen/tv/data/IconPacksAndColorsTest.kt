package be.lumen.tv.data

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Xml
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.model.TvApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.StringReader

/** Packs d'icônes (appfilter.xml) et couleurs tirées des images (Palette). */
@RunWith(AndroidJUnit4::class)
class IconPacksAndColorsTest {

    private lateinit var app: Application
    private lateinit var repo: IconPackRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repo = IconPackRepository(app)
    }

    private fun tvApp(pkg: String, activity: String = "$pkg.Main") =
        TvApp(pkg, pkg, ColorDrawable(Color.RED), null, isLeanback = true, activityName = activity)

    @Test
    fun appfilter_est_lu_avec_activites_relatives_et_repli_par_paquet() {
        val xml = """
            <resources>
              <item component="ComponentInfo{com.netflix.ninja/com.netflix.ninja.MainActivity}" drawable="netflix" />
              <item component="ComponentInfo{com.spotify.tv.android/.SpotifyTVActivity}" drawable="spotify" />
              <item component="ComponentInfo{com.netflix.ninja/com.netflix.ninja.Autre}" drawable="netflix_bis" />
              <item component="pas un composant" drawable="rien" />
              <item component="ComponentInfo{com.vide/.Main}" drawable="" />
              <calendar prefix="cal_" />
            </resources>
        """.trimIndent()
        val parser = Xml.newPullParser().apply { setInput(StringReader(xml)) }
        val map = AppFilterParser.parse(parser)
        assertEquals("netflix", map["com.netflix.ninja/com.netflix.ninja.MainActivity"])
        assertEquals("spotify", map["com.spotify.tv.android/com.spotify.tv.android.SpotifyTVActivity"])
        assertEquals(3, map.size)

        val pack = IconPack("com.pack", null, map)
        assertEquals(3, pack.size)
        assertEquals("netflix", pack.drawableName("com.netflix.ninja", "com.netflix.ninja.MainActivity"))
        assertEquals("netflix", pack.drawableName("com.netflix.ninja", "inconnue"))
        assertNull(pack.drawableName("com.inconnu", "x"))
        assertNull(pack.iconFor(tvApp("com.netflix.ninja")))
    }

    @Test
    fun une_icone_du_pack_remplace_celle_de_l_app() {
        // Le « pack » est Lumen lui-même : sa ressource ic_launcher sert d'icône de remplacement.
        val pack = IconPack(app.packageName, app.resources, mapOf("com.example.app/com.example.app.Main" to "ic_launcher", "com.example.manque/x" to "absente"))
        val apps = listOf(tvApp("com.example.app"), tvApp("com.example.manque", "x"), tvApp("com.autre"))
        val result = repo.apply(pack, apps)
        assertTrue(result[0].icon !== apps[0].icon)
        assertSame(apps[1].icon, result[1].icon)
        assertSame(apps[2].icon, result[2].icon)
        assertSame(apps, repo.apply(null, apps))
    }

    @Test
    fun les_packs_installes_sont_trouves_et_un_pack_absent_n_est_pas_charge() {
        val ri = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.iconpack"
                name = "com.example.iconpack.Theme"
                applicationInfo = ApplicationInfo().apply { packageName = "com.example.iconpack" }
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(Intent("org.adw.launcher.THEMES"), ri)
        assertEquals(listOf("com.example.iconpack"), repo.installedPacks().map { it.packageName })
        assertNull(repo.load(""))
        assertNull(repo.load("com.pas.installe"))
        // Lumen n'a pas d'appfilter.xml : pas de pack.
        assertNull(repo.load(app.packageName))
    }

    @Test
    fun couleurs_d_une_image_et_d_une_icone() = runBlocking {
        assertNull(WallpaperColorsRepository(app).colorsOf(null))
        // Aplat rouge : l'analyse ne plante pas (le résultat dépend du mode graphique de Robolectric).
        val bitmap = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        WallpaperColorsRepository.colorsOf(androidx.palette.graphics.Palette.from(bitmap).generate())
        val red = WallpaperColorsRepository.dominantOf("rouge", ColorDrawable(Color.RED))
        assertEquals(red, WallpaperColorsRepository.dominantOf("rouge", ColorDrawable(Color.BLUE)))
        assertNotNull(red)
    }
}
