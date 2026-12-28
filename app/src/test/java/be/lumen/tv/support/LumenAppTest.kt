package be.lumen.tv.support

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import be.lumen.tv.MainActivity
import be.lumen.tv.MainViewModel
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.model.AppSettings
import be.lumen.tv.remap.KeyRemapBridge
import dagger.hilt.android.testing.HiltAndroidRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import java.io.File
import javax.inject.Inject

/** Écran de test : assez grand pour que les listes paresseuses composent toutes leurs rangées. */
const val TV_QUALIFIERS = "w1200dp-h1500dp-land-xhdpi"

/**
 * Base des tests qui lancent la vraie app (MainActivity, Hilt, DataStore) sur la JVM avec Robolectric.
 * Les classes filles portent @HiltAndroidTest, @RunWith(AndroidJUnit4::class), @Config(application =
 * HiltTestApplication::class, qualifiers = TV_QUALIFIERS) et remplacent la météo par Fixtures.weather (@BindValue).
 */
abstract class LumenAppTest {

    protected val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Réglages de départ (accueil complet), image de tuile et photo reçue créées avant le lancement de l'app. */
    protected lateinit var rich: AppSettings
    protected lateinit var tileImage: String

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val seed = object : ExternalResource() {
        override fun before() {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            Fixtures.installApps(ctx)
            FakeTvProvider.install(ctx)
            tileImage = Fixtures.image(File(ctx.filesDir, "tile_images"), "tuile-test.png").absolutePath
            Fixtures.image(File(ctx.filesDir, "phone_photos"), "photo-test.png")
            rich = Fixtures.richSettings(tileImage)
            Fixtures.offlineImages(ctx)
            runBlocking { SettingsRepository(ctx).update { rich } }
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val hangDump = HangDump()

    @Inject
    lateinit var settingsRepo: SettingsRepository

    protected val driver by lazy { LumenScreenDriver(compose) { settingsRepo } }
    protected val vm: MainViewModel get() = driver.vm

    @Before
    fun startWithRichHome() {
        hilt.inject()
        driver.waitFor {
            vm.apps.value.size == Fixtures.apps.size &&
                vm.settings.value.homeLayout.rows.size == rich.homeLayout.rows.size
        }
    }

    @After
    fun stopEverything() {
        vm.stopLearning()
        vm.stopUploadServer()
        KeyRemapBridge.connected.value = false
    }
}
