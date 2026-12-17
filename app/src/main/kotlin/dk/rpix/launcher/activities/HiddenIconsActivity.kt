package dk.rpix.launcher.activities

import android.content.pm.LauncherApps
import android.os.Bundle
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.interfaces.RefreshRecyclerViewListener
import org.fossify.commons.views.MyGridLayoutManager
import dk.rpix.launcher.adapters.HiddenIconsAdapter
import dk.rpix.launcher.databinding.ActivityHiddenIconsBinding
import dk.rpix.launcher.extensions.config
import dk.rpix.launcher.extensions.getDrawableForPackageName
import dk.rpix.launcher.extensions.hiddenIconsDB
import dk.rpix.launcher.helpers.Profiles
import dk.rpix.launcher.helpers.userSuffix
import dk.rpix.launcher.models.HiddenIcon

class HiddenIconsActivity : SimpleActivity(), RefreshRecyclerViewListener {
    private val binding by viewBinding(ActivityHiddenIconsBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        updateIcons()

        setupEdgeToEdge(padBottomSystem = listOf(binding.manageHiddenIconsList))
        setupMaterialScrollListener(binding.manageHiddenIconsList, binding.manageHiddenIconsAppbar)

        val layoutManager = binding.manageHiddenIconsList.layoutManager as MyGridLayoutManager
        layoutManager.spanCount = config.drawerColumnCount
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.manageHiddenIconsAppbar, NavigationIcon.Arrow)
    }

    private fun updateIcons() {
        ensureBackgroundThread {
            val hiddenIcons = hiddenIconsDB.getHiddenIcons().sortedWith(
                compareBy({
                    it.title.normalizeString().lowercase()
                }, {
                    it.packageName
                })
            ).toMutableList() as ArrayList<HiddenIcon>

            val hiddenIconsEmpty = hiddenIcons.isEmpty()
            runOnUiThread {
                binding.manageHiddenIconsPlaceholder.beVisibleIf(hiddenIconsEmpty)
            }

            // the icons that cannot be read now, because their work profile is paused or locked
            val unreadableUsers = HashSet<Long>()
            if (hiddenIcons.isNotEmpty()) {
                val launcherApps = getSystemService(LauncherApps::class.java)
                for (user in Profiles.all(this)) {
                    val userSerial = Profiles.serialOf(this, user)
                    if (!Profiles.isAvailable(this, user)) {
                        unreadableUsers += userSerial
                        continue
                    }
                    val list = try {
                        launcherApps.getActivityList(null, user)
                    } catch (_: Exception) {
                        unreadableUsers += userSerial
                        emptyList()
                    }
                    for (info in list) {
                        val component = info.componentName
                        val identifier = "${component.packageName}/${component.className}${userSuffix(userSerial)}"
                        hiddenIcons.firstOrNull { it.getIconIdentifier() == identifier }?.apply {
                            drawable = info.getBadgedIcon(0) ?: getDrawableForPackageName(packageName, userSerial)
                        }
                    }
                }

                hiddenIcons.firstOrNull { it.packageName == applicationContext.packageName }?.apply {
                    drawable = getDrawableForPackageName(packageName)
                }

                hiddenIcons.filter { it.drawable == null && it.userSerial in unreadableUsers }.forEach {
                    it.drawable = packageManager.defaultActivityIcon
                }
            }

            // an app that is gone for good is not hidden any more
            val iconsToRemove = hiddenIcons.filter { it.drawable == null }
            if (iconsToRemove.isNotEmpty()) {
                hiddenIconsDB.removeHiddenIcons(iconsToRemove)
                hiddenIcons.removeAll(iconsToRemove)
            }

            runOnUiThread {
                HiddenIconsAdapter(this, hiddenIcons, this, binding.manageHiddenIconsList) {
                }.apply {
                    binding.manageHiddenIconsList.adapter = this
                }
            }
        }
    }

    override fun refreshItems() {
        updateIcons()
    }
}
