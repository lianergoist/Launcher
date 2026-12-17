package dk.rpix.launcher.helpers

import dk.rpix.launcher.models.AppLauncher

/**
 * The decisions of keeping the app list in step with the installed apps, without Android, so
 * that they can be tested. MainActivity loads the launchers, asks here what to change, and writes
 * the result to the database.
 *
 * The one rule behind all of them: home screen items are deleted only when their app is really
 * uninstalled. An update, a disabled app, an app without a launcher activity or an app on an
 * unmounted SD card only changes the app drawer.
 *
 * Apps are told apart by package and user: the same app in a work profile is another one, and
 * uninstalling it there leaves the personal one alone.
 */
object AppSync {
    /**
     * The result of one sync step.
     *
     * @param launchers the new app drawer list
     * @param removedFromDrawer apps whose rows in the apps table are deleted
     * @param homeItemsToDelete apps whose home screen items are deleted
     */
    data class Changes(
        val launchers: List<AppLauncher>,
        val removedFromDrawer: Set<PackageUser> = emptySet(),
        val homeItemsToDelete: Set<PackageUser> = emptySet(),
    )

    /**
     * [changed] packages were added, updated, enabled, disabled, mounted or unmounted, and
     * [reloaded] are their launcher activities now. A package without any has left the drawer,
     * but keeps its home screen items.
     */
    fun packagesChanged(
        current: List<AppLauncher>,
        changed: Set<PackageUser>,
        reloaded: List<AppLauncher>,
    ): Changes {
        val reloadedPackages = reloaded.map { it.packageUser }.toSet()
        return Changes(
            launchers = current.filterNot { it.packageUser in changed } + reloaded,
            removedFromDrawer = changed - reloadedPackages,
        )
    }

    /**
     * [app] was reported removed. When it is still installed, it was removed for another
     * reason than an uninstall, e.g. the update of a system app, and is only reloaded.
     *
     * @return null when the package is still installed: then call [packagesChanged]
     */
    fun packageRemoved(current: List<AppLauncher>, app: PackageUser, isInstalled: Boolean): Changes? {
        if (isInstalled) return null
        return Changes(
            launchers = current.filterNot { it.packageUser == app },
            removedFromDrawer = setOf(app),
            homeItemsToDelete = setOf(app),
        )
    }

    /**
     * A full rebuild: [loaded] are all launcher activities now, [previous] the drawer before it,
     * and [homePackages] the apps of the home screen items. Home screen items are deleted
     * only for apps that are no longer installed at all for their user.
     */
    fun fullRefresh(
        previous: List<AppLauncher>,
        loaded: List<AppLauncher>,
        homePackages: Collection<PackageUser>,
        isInstalled: (PackageUser) -> Boolean,
    ): Changes {
        val loadedPackages = loaded.map { it.packageUser }.toSet()
        return Changes(
            launchers = loaded,
            removedFromDrawer = previous.map { it.packageUser }.filterNot { it in loadedPackages }.toSet(),
            homeItemsToDelete = homePackages
                .filter { it.packageName.isNotEmpty() && it !in loadedPackages }
                .toSet()
                .filterNot(isInstalled)
                .toSet(),
        )
    }
}
