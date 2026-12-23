package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsProvider(private val context: Context) {

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seen = HashSet<String>()
        val list = ArrayList<InstalledAppInfo>(resolved.size)

        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            val version = runCatching {
                val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                pInfo.versionName ?: "1.0"
            }.getOrDefault("1.0")

            list.add(
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isSelfApp = pkg == selfPkg,
                    versionName = version,
                    icon = icon
                )
            )
        }

        // Guarantee self app is present even in restricted test environments
        if (list.none { it.isSelfApp }) {
            list.add(
                InstalledAppInfo(
                    packageName = selfPkg,
                    label = "X140N Injector",
                    isSelfApp = true,
                    versionName = "1.0",
                    icon = runCatching { context.applicationInfo.loadIcon(pm) }.getOrNull()
                )
            )
        }

        list.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isSelfApp }
                .thenBy { it.label.lowercase() }
        )
    }
}
