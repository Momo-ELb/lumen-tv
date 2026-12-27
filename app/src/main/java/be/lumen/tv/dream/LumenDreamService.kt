package be.lumen.tv.dream

import be.lumen.tv.util.longDateFormat
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import be.lumen.tv.data.SettingsRepository
import be.lumen.tv.data.WallpaperRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import coil.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/**
 * Écran de veille Android TV : le fond d'écran choisi (très assombri) + l'horloge, avec un léger
 * pixel shift chaque minute pour protéger la dalle OLED. À activer dans
 * Paramètres → Écran de veille → Lumen TV.
 *
 * Vues classiques (pas de Compose) : un DreamService n'est pas un LifecycleOwner.
 */
@AndroidEntryPoint
class LumenDreamService : DreamService() {

    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var wallpaperRepository: WallpaperRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val dateFormat = longDateFormat(Locale.getDefault())

    private val tick = object : Runnable {
        override fun run() {
            val now = LocalDateTime.now()
            clock.text = timeFormat.format(now)
            date.text = dateFormat.format(now).replaceFirstChar { it.uppercase() }
            // Pixel shift : ±8 px, une fois par minute.
            root.translationX = Random.nextInt(-8, 9).toFloat()
            root.translationY = Random.nextInt(-8, 9).toFloat()
            handler.postDelayed(this, millisUntilNextMinute())
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        setContentView(buildContent())
        handler.post(tick)
    }

    /** Fond, horloge et date ; séparé de [onAttachedToWindow] pour être testé sans fenêtre. */
    internal fun buildContent(): FrameLayout {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.30f
        }
        root.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        clock = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
            alpha = 0.85f
        }
        root.addView(
            clock,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.START or Gravity.BOTTOM
                setMargins(dp(48), 0, 0, dp(56))
            },
        )

        date = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 14f
            alpha = 0.85f
        }
        root.addView(
            date,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.START or Gravity.BOTTOM
                setMargins(dp(50), 0, 0, dp(36))
            },
        )

        scope.launch {
            val settings = settingsRepository.settings.first()
            val model = wallpaperRepository.modelFor(settings.wallpaper)
            if (model != null) image.load(model) { crossfade(600) }
        }
        return root
    }

    /** Met l'horloge à l'heure et décale l'image (pixel shift) ; se relance à la minute suivante. */
    internal fun tickNow() = tick.run()

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tick)
        scope.cancel()
        super.onDetachedFromWindow()
    }

    private fun millisUntilNextMinute(): Long {
        val now = System.currentTimeMillis()
        return 60_000L - (now % 60_000L) + 50L
    }
}
