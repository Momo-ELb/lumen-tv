package be.lumen.tv.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import be.lumen.tv.model.TvApp
import dagger.hilt.android.qualifiers.ApplicationContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Un pack d'icônes installé (app au format des launchers classiques : res/xml/appfilter.xml). */
data class IconPackInfo(val packageName: String, val label: String)

/** Icônes d'un pack, par « paquet/activité » (et par paquet seul en repli). */
class IconPack(
    val packageName: String,
    private val resources: Resources?,
    private val byComponent: Map<String, String>,
) {
    private val byPackage: Map<String, String> =
        byComponent.entries.groupBy({ it.key.substringBefore('/') }, { it.value }).mapValues { it.value.first() }

    val size: Int get() = byComponent.size

    /** Nom de la ressource proposée par le pack pour cette app, ou null. */
    fun drawableName(appPackage: String, activity: String): String? =
        byComponent["$appPackage/$activity"] ?: byPackage[appPackage]

    fun iconFor(app: TvApp): Drawable? {
        val res = resources ?: return null
        val name = drawableName(app.packageName, app.activityName) ?: return null
        @Suppress("DiscouragedApi") // les packs d'icônes ne publient que des noms de ressources
        val id = res.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return runCatching { ResourcesCompat.getDrawable(res, id, null) }.getOrNull()
    }
}

/** Lecture des balises `<item component="ComponentInfo{paquet/activité}" drawable="nom"/>`. */
object AppFilterParser {
    private val component = Regex("""ComponentInfo\{([^/}]+)/([^}]+)\}""")

    fun parse(parser: XmlPullParser): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val comp = parser.getAttributeValue(null, "component").orEmpty()
                val drawable = parser.getAttributeValue(null, "drawable").orEmpty()
                val match = component.find(comp)
                if (match != null && drawable.isNotBlank()) {
                    val pkg = match.groupValues[1]
                    // « .MainActivity » = activité relative au paquet.
                    val activity = match.groupValues[2].let { if (it.startsWith(".")) pkg + it else it }
                    result.putIfAbsent("$pkg/$activity", drawable)
                }
            }
            event = parser.next()
        }
        return result
    }
}

@Singleton
class IconPackRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val pm = context.packageManager

    /** Packs installés : apps qui répondent aux actions de thème des launchers classiques. */
    fun installedPacks(): List<IconPackInfo> = PACK_ACTIONS
        .flatMap { action -> runCatching { pm.queryIntentActivities(Intent(action), 0) }.getOrDefault(emptyList()) }
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != context.packageName }
        .map { pkg -> IconPackInfo(pkg, runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)) }
        .sortedBy { it.label.lowercase() }

    /** Charge le pack (res/xml/appfilter.xml, sinon assets/appfilter.xml) ; null s'il est absent ou illisible. */
    fun load(packageName: String): IconPack? {
        if (packageName.isBlank()) return null
        val res = try {
            pm.getResourcesForApplication(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            Log.i(TAG, "Pack d'icônes absent : $packageName", e)
            return null
        }
        val map = try {
            @Suppress("DiscouragedApi")
            val xmlId = res.getIdentifier("appfilter", "xml", packageName)
            if (xmlId != 0) {
                res.getXml(xmlId).use { AppFilterParser.parse(it) }
            } else {
                res.assets.open("appfilter.xml").use { input ->
                    val parser = Xml.newPullParser()
                    parser.setInput(input, null)
                    AppFilterParser.parse(parser)
                }
            }
        } catch (e: IOException) {
            Log.i(TAG, "appfilter.xml introuvable dans $packageName", e)
            return null
        } catch (e: XmlPullParserException) {
            Log.i(TAG, "appfilter.xml illisible dans $packageName", e)
            return null
        }
        return IconPack(packageName, res, map)
    }

    /** Remplace l'icône de chaque app par celle du pack quand il en propose une. */
    fun apply(pack: IconPack?, apps: List<TvApp>): List<TvApp> =
        if (pack == null) apps else apps.map { app -> pack.iconFor(app)?.let { app.copy(icon = it) } ?: app }

    companion object {
        private const val TAG = "IconPacks"
        val PACK_ACTIONS = listOf("org.adw.launcher.THEMES", "com.gau.go.launcherex.theme", "com.novalauncher.THEME")
    }
}
