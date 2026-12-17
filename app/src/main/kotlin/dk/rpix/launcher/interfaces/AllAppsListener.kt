package dk.rpix.launcher.interfaces

import dk.rpix.launcher.models.AppLauncher

interface AllAppsListener {
    fun onAppLauncherLongPressed(x: Float, y: Float, appLauncher: AppLauncher)

    /** [lock] true to lock the private space, false to ask to unlock it. */
    fun onPrivateSpaceLockClicked(lock: Boolean)

    fun onPrivateSpaceSettingsClicked()
}
