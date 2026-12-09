package com.example.data.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

class InstalledAppsProvider(private val context: Context) {

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun getLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val categories = listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_INFO)
        val resolveInfos = categories.flatMap { category ->
            val queryIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(category)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(
                        queryIntent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(queryIntent, PackageManager.MATCH_ALL)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val selfPackage = context.packageName
        val baseApps = resolveInfos
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val pkg = activityInfo.packageName ?: return@mapNotNull null
                if (pkg == selfPackage) return@mapNotNull null
                val label = try {
                    info.loadLabel(pm).toString().trim().ifEmpty {
                        activityInfo.applicationInfo?.let { pm.getApplicationLabel(it).toString().trim() }.orEmpty()
                    }
                } catch (_: Exception) {
                    ""
                }.ifEmpty { pkg }
                InstalledAppInfo(packageName = pkg, appName = label)
            }
            .distinctBy { it.packageName }
            .toMutableList()

        if (baseApps.none { it.packageName == YOUTUBE_SHORTS_VIRTUAL_PACKAGE }) {
            baseApps.add(
                InstalledAppInfo(
                    packageName = YOUTUBE_SHORTS_VIRTUAL_PACKAGE,
                    appName = YOUTUBE_SHORTS_DISPLAY_NAME
                )
            )
        }

        sortWithYouTubeShortsFirst(baseApps)
    }

    fun getCachedAppIcon(packageName: String): ImageBitmap? {
        return iconCache[packageName] ?: iconCache[hostPackageOf(packageName)]
    }

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        getCachedAppIcon(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            getAppIcon(packageName)
        }
    }

    fun getAppIcon(packageName: String): ImageBitmap? {
        getCachedAppIcon(packageName)?.let { return it }
        val hostPkg = hostPackageOf(packageName)
        return try {
            val drawable = context.packageManager.getApplicationIcon(hostPkg)
            val bitmap = drawableToBitmap(drawable).asImageBitmap()
            iconCache[hostPkg] = bitmap
            if (packageName != hostPkg) {
                iconCache[packageName] = bitmap
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun resolveAppLabel(
        packageName: String,
        launchableMap: Map<String, InstalledAppInfo> = emptyMap()
    ): String {
        if (isYouTubeShortsPackage(packageName)) return YOUTUBE_SHORTS_DISPLAY_NAME
        launchableMap[packageName]?.appName?.takeIf { it.isNotBlank() }?.let { return it }
        val hostPkg = hostPackageOf(packageName)
        launchableMap[hostPkg]?.appName?.takeIf { it.isNotBlank() }?.let { return it }
        val pmLabel = try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    hostPkg,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(hostPkg, 0)
            }
            context.packageManager.getApplicationLabel(appInfo).toString().trim()
        } catch (_: Exception) {
            ""
        }
        if (pmLabel.isNotEmpty() && pmLabel != hostPkg) {
            return pmLabel
        }
        return formatFallbackAppLabel(hostPkg)
    }

    fun getAppLabelIfLaunchable(packageName: String): String? {
        if (packageName == context.packageName) return null
        if (isYouTubeShortsPackage(packageName)) return YOUTUBE_SHORTS_DISPLAY_NAME
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return null
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(
                    launchIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(launchIntent, 0)
            } ?: return null
            val label = resolved.loadLabel(context.packageManager).toString().trim()
            label.ifEmpty { packageName }
        } catch (_: Exception) {
            null
        }
    }

    fun launchApp(packageName: String): Boolean {
        val targetPkg = hostPackageOf(packageName)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val width = drawable.intrinsicWidth.coerceIn(48, 128)
        val height = drawable.intrinsicHeight.coerceIn(48, 128)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        const val YOUTUBE_SHORTS_VIRTUAL_PACKAGE = "com.google.android.youtube#shorts"
        const val YOUTUBE_SHORTS_DISPLAY_NAME = "YouTube Shorts"

        fun isYouTubeShortsPackage(packageName: String): Boolean =
            packageName == YOUTUBE_SHORTS_VIRTUAL_PACKAGE

        fun isVirtualPackage(packageName: String): Boolean =
            packageName.contains('#')

        fun hostPackageOf(packageName: String): String =
            packageName.substringBefore('#')

        private val KNOWN_SYSTEM_APP_LABELS: Map<String, String> = mapOf(
            "com.android.settings" to "Settings",
            "com.google.android.apps.wellbeing" to "Digital Wellbeing",
            "com.android.vending" to "Google Play Store",
            "com.android.dialer" to "Phone",
            "com.google.android.dialer" to "Phone",
            "com.samsung.android.dialer" to "Phone",
            "com.android.documentsui" to "Files",
            "com.google.android.documentsui" to "Files",
            "com.android.camera" to "Camera",
            "com.android.camera2" to "Camera",
            "com.google.android.GoogleCamera" to "Camera",
            "com.android.deskclock" to "Clock",
            "com.google.android.deskclock" to "Clock",
            "com.android.contacts" to "Contacts",
            "com.google.android.contacts" to "Contacts",
            "com.android.mms" to "Messages",
            "com.google.android.apps.messaging" to "Messages",
            "com.android.packageinstaller" to "Package Installer",
            "com.google.android.packageinstaller" to "Package Installer"
        )

        fun formatFallbackAppLabel(packageName: String): String {
            KNOWN_SYSTEM_APP_LABELS[packageName]?.let { return it }
            val segment = packageName.substringAfterLast('.').trim()
            if (segment.isEmpty()) return packageName
            return segment
                .replace('_', ' ')
                .replace('-', ' ')
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
                }
                .ifEmpty { packageName }
        }

        fun sortWithYouTubeShortsFirst(
            apps: List<InstalledAppInfo>,
            pinnedPackages: Set<String> = emptySet()
        ): List<InstalledAppInfo> {
            return apps.sortedWith(
                compareBy<InstalledAppInfo>(
                    { !isYouTubeShortsPackage(it.packageName) },
                    { pinnedPackages.isNotEmpty() && it.packageName !in pinnedPackages },
                    { it.appName.lowercase() }
                )
            )
        }
    }
}
