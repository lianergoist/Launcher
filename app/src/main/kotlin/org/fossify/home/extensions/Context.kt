package org.fossify.home.extensions

import android.app.role.RoleManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.util.Size
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import org.fossify.commons.extensions.realScreenSize
import org.fossify.commons.helpers.isQPlus
import org.fossify.commons.helpers.isSPlus
import org.fossify.home.R
import org.fossify.home.databases.AppsDatabase
import android.content.res.Configuration
import org.fossify.home.helpers.AppIconCache
import org.fossify.home.helpers.GridProfile
import org.fossify.home.helpers.Config
import org.fossify.home.interfaces.AppLaunchersDao
import org.fossify.home.interfaces.HiddenIconsDao
import org.fossify.home.interfaces.HomeScreenGridItemsDao
import kotlin.math.ceil
import kotlin.math.max

val Context.config: Config get() = Config.newInstance(applicationContext)

val Context.isLandscape: Boolean
    get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

/**
 * Whether the system may ignore the app's orientation lock: Android 16 can do so on large screens
 * (smallest width 600dp and up) for apps that target it, so the home screen may turn to landscape
 * even while rotation is not allowed. Some systems still keep the lock while auto-rotate is off.
 */
val Context.ignoresOrientationLock: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        applicationInfo.targetSdkVersion >= Build.VERSION_CODES.BAKLAVA &&
        resources.configuration.smallestScreenWidthDp >= LARGE_SCREEN_MIN_WIDTH_DP

private const val LARGE_SCREEN_MIN_WIDTH_DP = 600

/** The rows and columns of the home screen in the current orientation. */
val Context.homeGrid: GridProfile get() = config.homeGrid(isLandscape)

val Context.launchersDB: AppLaunchersDao
    get() = AppsDatabase.getInstance(applicationContext).AppLaunchersDao()

val Context.homeScreenGridItemsDB: HomeScreenGridItemsDao
    get() = AppsDatabase.getInstance(
        applicationContext
    ).HomeScreenGridItemsDao()

val Context.hiddenIconsDB: HiddenIconsDao
    get() = AppsDatabase.getInstance(applicationContext).HiddenIconsDao()

@get:RequiresApi(Build.VERSION_CODES.Q)
val Context.roleManager: RoleManager
    get() = getSystemService(RoleManager::class.java)

fun Context.getDrawableForPackageName(packageName: String): Drawable? {
    var drawable: Drawable? = null
    try {
        // try getting the properly colored launcher icons
        val launcher = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val activityList = launcher.getActivityList(packageName, Process.myUserHandle())[0]
        drawable = activityList.getBadgedIcon(0)
    } catch (e: Exception) {
    } catch (e: Error) {
    }

    if (drawable == null) {
        drawable = try {
            packageManager.getApplicationIcon(packageName)
        } catch (ignored: Exception) {
            null
        }
    }

    return drawable
}

/**
 * True while the package is installed for this user, also when it is disabled or sits on an
 * unmounted SD card. Only an app for which this is false is really gone, and its home screen
 * items may be deleted.
 */
fun Context.isAppInstalled(packageName: String): Boolean {
    return try {
        // MATCH_UNINSTALLED_PACKAGES also finds apps on unmounted storage; FLAG_INSTALLED then
        // tells them apart from apps that were uninstalled with their data kept
        val info = packageManager.getApplicationInfo(
            packageName,
            PackageManager.MATCH_UNINSTALLED_PACKAGES
        )
        info.flags and ApplicationInfo.FLAG_INSTALLED != 0
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/** True when the package has a launcher activity that can be started now. */
fun Context.isAppAvailable(packageName: String): Boolean {
    return try {
        val launcherApps = getSystemService(LauncherApps::class.java)
        launcherApps.getActivityList(packageName, Process.myUserHandle()).isNotEmpty()
    } catch (_: Exception) {
        false
    }
}

/**
 * The icon for an app on the home screen. An app that is disabled or on an unmounted SD card gets
 * a faded grey icon, so that it is kept, but visibly cannot be opened.
 */
fun Context.getHomeIconDrawable(packageName: String, activityName: String): Drawable? {
    val size = homeIconLoadSize
    AppIconCache.load(this, packageName, activityName, size)?.let {
        return it.toDrawable(resources)
    }

    val icon = getDrawableForPackageName(packageName) ?: packageManager.defaultActivityIcon
    return icon.toUnavailableIcon(this, size)
}

private const val UNAVAILABLE_ICON_ALPHA = 110

/** Home screen icons are loaded at the largest size they are drawn at, so they are never scaled up. */
val Context.homeIconLoadSize: Int
    get() = resources.getDimensionPixelSize(R.dimen.max_home_icon_size)

/** The size of the icons in the app drawer. */
val Context.drawerIconLoadSize: Int
    get() = resources.getDimensionPixelSize(R.dimen.launcher_icon_size)

/**
 * The width of a column in the app drawer in portrait, where the screen is as wide as its shorter
 * side. In landscape the drawer icons keep this size, with more room around them.
 */
val Context.portraitDrawerColumnWidth: Int
    get() = realScreenSize.let { minOf(it.x, it.y) } / config.portraitDrawerColumnCount

// Baked into a bitmap, because the grid draws copies made from the drawable's constant state,
// which leave out a color filter
private fun Drawable.toUnavailableIcon(context: Context, size: Int): Drawable {
    val width = size
    val height = size
    val source = toBitmap(width, height)
    val faded = createBitmap(width, height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        alpha = UNAVAILABLE_ICON_ALPHA
    }
    Canvas(faded).drawBitmap(source, 0f, 0f, paint)
    return faded.toDrawable(context.resources)
}

fun Context.getInitialCellSize(
    info: AppWidgetProviderInfo,
    fallbackWidth: Int,
    fallbackHeight: Int
): Size {
    return if (isSPlus() && info.targetCellWidth != 0 && info.targetCellHeight != 0) {
        Size(info.targetCellWidth, info.targetCellHeight)
    } else {
        val widthCells = getCellCount(fallbackWidth)
        val heightCells = getCellCount(fallbackHeight)
        Size(widthCells, heightCells)
    }
}

fun Context.getCellCount(size: Int): Int {
    val tiles = ceil(((size / resources.displayMetrics.density) - 30) / 70.0).toInt()
    return max(tiles, 1)
}

fun Context.isDefaultLauncher(): Boolean {
    return if (isQPlus()) {
        with(roleManager) {
            isRoleAvailable(RoleManager.ROLE_HOME) && isRoleHeld(RoleManager.ROLE_HOME)
        }
    } else {
        val filters = ArrayList<IntentFilter>()
        val activities = ArrayList<ComponentName>()
        @Suppress("DEPRECATION")
        packageManager.getPreferredActivities(filters, activities, null)
        return activities.indices.any { i ->
            activities[i].packageName == packageName &&
                    filters[i].hasAction(Intent.ACTION_MAIN) &&
                    filters[i].hasCategory(Intent.CATEGORY_HOME)
        }
    }
}
