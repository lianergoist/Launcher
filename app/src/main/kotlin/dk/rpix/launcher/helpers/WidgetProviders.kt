package dk.rpix.launcher.helpers

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import dk.rpix.launcher.models.HomeScreenGridItem

/**
 * The widget providers of every profile the home screen keeps, e.g. a work profile next to the
 * own user. AppWidgetManager.installedProviders lists the own user's only.
 *
 * A work profile lists only the providers its admin allows across profiles
 * (DevicePolicyManager.addCrossProfileWidgetProvider); Android hides the others from every
 * launcher. The providers of a paused work profile are not listed either: its widgets keep their
 * rows meanwhile, like those of an app being updated (see WidgetSync).
 */
object WidgetProviders {
    fun all(context: Context): List<AppWidgetProviderInfo> {
        val manager = AppWidgetManager.getInstance(context)
        return Profiles.all(context).flatMap {
            try {
                manager.getInstalledProvidersForProfile(it)
            } catch (_: Exception) {
                // e.g. a profile that is being removed
                emptyList()
            }
        }
    }

    /** The provider of the widget [item], among [providers]: same class, same profile. */
    fun find(
        context: Context,
        providers: List<AppWidgetProviderInfo>,
        item: HomeScreenGridItem,
    ): AppWidgetProviderInfo? {
        val candidates = providers.filter { it.provider.className == item.className }
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { Profiles.serialOf(context, it.profile) == item.userSerial }
    }

    fun isSame(a: AppWidgetProviderInfo?, b: AppWidgetProviderInfo?) =
        a != null && b != null && a.provider == b.provider && a.profile == b.profile
}
