package org.fossify.home.helpers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle

/**
 * Listens to app installs, updates and uninstalls for the whole process, so that the launcher
 * no longer has to rebuild its app list every time it returns to the home screen.
 *
 * Events of every profile the launcher shows arrive on the main thread, see [Profiles]. They go
 * to [listener] when the home screen is alive; when it is not, [fullRefreshNeeded] is set, and
 * the next resume rebuilds the list once.
 */
object AppChangeMonitor {
    interface Listener {
        /**
         * The launcher activities of these apps were added, changed or became unavailable,
         * e.g. by an install, update or unmounted SD card.
         */
        fun onPackagesChanged(apps: Set<PackageUser>)

        /** This app was uninstalled from its user. */
        fun onPackageRemoved(app: PackageUser)

        /** A work profile was added, removed, paused, turned on or unlocked: every app list may have changed. */
        fun onProfilesChanged()
    }

    /**
     * True when the app list may be out of date and must be rebuilt in full: at process start,
     * after an event that arrived without a listener, and after icons are unhidden.
     */
    @Volatile
    var fullRefreshNeeded = true

    var listener: Listener? = null

    private var registered = false
    private lateinit var appContext: Context

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) {
            changed(user, setOf(packageName))
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            changed(user, setOf(packageName))
        }

        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            val app = appOf(user, packageName) ?: return
            AppIconCache.evict(app)
            listener?.onPackageRemoved(app) ?: run { fullRefreshNeeded = true }
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            changed(user, packageNames.toSet())
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            // Apps on an unmounted SD card are only temporarily gone: they leave the app drawer,
            // but their home screen items are kept and shown as unavailable
            changed(user, packageNames.toSet())
        }
    }

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            listener?.onProfilesChanged() ?: run { fullRefreshNeeded = true }
        }
    }

    fun register(context: Context) {
        if (registered) return
        appContext = context.applicationContext
        val launcherApps = appContext.getSystemService(LauncherApps::class.java)
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))

        val profileChanges = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        }
        // Sent by the system only, so nobody else needs to reach it. Before Android 13 the flag is
        // left out: ContextCompat then needs a permission that Fossify Commons removes from the
        // manifest, and registering would crash; these broadcasts are protected anyway.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(profileReceiver, profileChanges, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(profileReceiver, profileChanges)
        }
        registered = true
    }

    private fun changed(user: UserHandle, packageNames: Set<String>) {
        val apps = packageNames.mapNotNull { appOf(user, it) }.toSet()
        if (apps.isEmpty()) return
        // an update can bring a new icon
        apps.forEach { AppIconCache.evict(it) }
        listener?.onPackagesChanged(apps) ?: run { fullRefreshNeeded = true }
    }

    /** The app [packageName] of [user], or null when the launcher does not show that profile. */
    private fun appOf(user: UserHandle, packageName: String): PackageUser? {
        if (user !in Profiles.all(appContext)) return null
        return PackageUser(packageName, Profiles.serialOf(appContext, user))
    }
}
