package org.fossify.home.helpers

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.annotation.RequiresApi

/**
 * The user an app or a home screen item belongs to, as it is stored: 0 is the launcher's own
 * user, any other value the serial number of another profile, e.g. a work profile.
 *
 * 0 cannot be the serial number of another profile: it belongs to the system user, which is
 * never a profile of another user. Serial numbers, unlike user IDs, are never reused, so an item
 * of a removed profile can never turn up in a new one.
 */
const val OWN_USER = 0L

/** A package installed for a user: the same app in a work profile is another one. */
data class PackageUser(val packageName: String, val userSerial: Long = OWN_USER)

/** The suffix that tells apart the identifiers of the same app in different users. */
fun userSuffix(userSerial: Long) = if (userSerial == OWN_USER) "" else "@$userSerial"

/** The user profiles whose apps the launcher shows: its own user and e.g. a work profile. */
object Profiles {
    private fun userManager(context: Context) = context.getSystemService(UserManager::class.java)

    /**
     * The profiles whose apps the drawer lists and the home screen keeps. A private space is
     * left out: its apps are shown only in their own section of the drawer, see [privateSpace].
     */
    fun all(context: Context): List<UserHandle> =
        userManager(context).userProfiles.filterNot { isPrivate(context, it) }

    /**
     * The private space, or null when there is none or the launcher may not see it: that needs
     * Android 15, the ACCESS_HIDDEN_PROFILES permission and being the default launcher. Its apps
     * are kept in memory only, never in the database, so nothing of them is left while it is
     * locked.
     */
    fun privateSpace(context: Context): UserHandle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        return userManager(context).userProfiles.firstOrNull {
            it != Process.myUserHandle() && userType(context, it) == UserManager.USER_TYPE_PROFILE_PRIVATE
        }
    }

    fun isPrivateSpace(context: Context, userSerial: Long): Boolean =
        userSerial != OWN_USER && privateSpace(context)?.let { serialOf(context, it) } == userSerial

    /**
     * LauncherApps.privateSpaceSettingsIntent came with Android 16; Android 15 has no way for a
     * launcher to open them.
     */
    val canOpenPrivateSpaceSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    /** Locks the private space, or asks to unlock it, which may show the lock screen. */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun setPrivateSpaceLocked(context: Context, user: UserHandle, locked: Boolean) {
        userManager(context).requestQuietModeEnabled(locked, user)
    }

    fun serialOf(context: Context, user: UserHandle): Long =
        if (user == Process.myUserHandle()) OWN_USER else userManager(context).getSerialNumberForUser(user)

    /** The user stored as [userSerial], or null when that profile no longer exists. */
    fun userOf(context: Context, userSerial: Long): UserHandle? =
        if (userSerial == OWN_USER) {
            Process.myUserHandle()
        } else {
            userManager(context).getUserForSerialNumber(userSerial)?.takeIf {
                it in all(context) || it == privateSpace(context)
            }
        }

    /** False while a work profile is paused or still locked: its apps cannot be read or started then. */
    fun isAvailable(context: Context, user: UserHandle): Boolean {
        val userManager = userManager(context)
        return !userManager.isQuietModeEnabled(user) && userManager.isUserUnlocked(user)
    }

    private fun isPrivate(context: Context, user: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || user == Process.myUserHandle()) {
            return false
        }
        // a profile we may not ask about is not shown
        val type = userType(context, user)
        return type == UNKNOWN_TYPE || type == UserManager.USER_TYPE_PROFILE_PRIVATE
    }

    private const val UNKNOWN_TYPE = "?"

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun userType(context: Context, user: UserHandle): String? = try {
        context.getSystemService(LauncherApps::class.java).getLauncherUserInfo(user)?.userType
    } catch (_: SecurityException) {
        UNKNOWN_TYPE
    }
}
