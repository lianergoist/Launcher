package dk.rpix.launcher.helpers

import dk.rpix.launcher.adapters.DrawerEntry
import dk.rpix.launcher.models.AppLauncher
import dk.rpix.launcher.models.PrivateSpace

/**
 * The rows of the app drawer: the apps that match the search, then the private space section.
 *
 * While the private space is locked it shows only its header, and none of its apps, in a search
 * neither; during a search the header is shown only above matching apps. Step 5.1b of the plan.
 */
object DrawerList {
    fun entries(
        apps: List<AppLauncher>,
        privateSpace: PrivateSpace?,
        query: String,
        normalize: (String) -> String,
    ): List<DrawerEntry> {
        val normalizedQuery = normalize(query)
        fun matching(list: List<AppLauncher>) = if (query.isEmpty()) {
            list
        } else {
            list.filter { normalize(it.title).contains(normalizedQuery, ignoreCase = true) }
        }

        val entries = matching(apps).map<AppLauncher, DrawerEntry> { DrawerEntry.App(it) }.toMutableList()
        if (privateSpace != null) {
            val privateApps = if (privateSpace.locked) emptyList() else matching(privateSpace.apps)
            if (query.isEmpty() || privateApps.isNotEmpty()) {
                entries += DrawerEntry.PrivateSpaceHeader(privateSpace.locked)
                entries += privateApps.map { DrawerEntry.App(it) }
            }
        }
        return entries
    }
}
