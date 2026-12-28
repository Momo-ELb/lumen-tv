package be.lumen.tv.data

import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import be.lumen.tv.model.AppCategories
import be.lumen.tv.model.AppCategory
import be.lumen.tv.model.TvApp

/** Liste et lancement des applications installées. */
@Singleton
class AppsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val pm = context.packageManager

    /**
     * @param includeNonLeanback inclut aussi les apps "téléphone" (sideload) que le launcher
     * Google cache, car elles n'ont pas de bannière TV.
     */
    fun load(includeNonLeanback: Boolean): List<TvApp> {
        val result = LinkedHashMap<String, TvApp>()

        query(Intent.CATEGORY_LEANBACK_LAUNCHER).forEach { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName) return@forEach
            result[pkg] = TvApp(
                packageName = pkg,
                label = ri.loadLabel(pm).toString(),
                icon = ri.loadIcon(pm),
                banner = runCatching { ri.activityInfo.loadBanner(pm) ?: ri.activityInfo.applicationInfo.loadBanner(pm) }.getOrNull(),
                isLeanback = true,
                category = categoryOf(ri),
                activityName = ri.activityInfo.name.orEmpty(),
            )
        }

        if (includeNonLeanback) {
            query(Intent.CATEGORY_LAUNCHER).forEach { ri ->
                val pkg = ri.activityInfo.packageName
                if (pkg == context.packageName || result.containsKey(pkg)) return@forEach
                result[pkg] = TvApp(
                    packageName = pkg,
                    label = ri.loadLabel(pm).toString(),
                    icon = ri.loadIcon(pm),
                    banner = null,
                    isLeanback = false,
                    category = categoryOf(ri),
                    activityName = ri.activityInfo.name.orEmpty(),
                )
            }
        }

        return result.values.sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION") // FLAG_IS_GAME : encore déclaré par beaucoup de jeux TV
    private fun categoryOf(ri: ResolveInfo): AppCategory {
        val info = ri.activityInfo.applicationInfo
        return AppCategories.of(info.packageName, info.category, isGame = info.flags and ApplicationInfo.FLAG_IS_GAME != 0)
    }

    private fun query(category: String): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        return runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
    }

    fun launch(app: TvApp): Boolean = launchPackage(app.packageName)

    fun launchPackage(packageName: String): Boolean {
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
