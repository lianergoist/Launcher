package org.fossify.home.helpers

import android.content.Context
import androidx.core.content.edit

/** An icon of an icon pack: [drawable] in the pack with package name [pack]. */
data class PackIcon(val pack: String, val drawable: String)

/**
 * Icons the user chose for single apps, from any installed icon pack. They are shown in place of
 * the app's own icon and of the chosen pack's, until the user goes back to the default icon.
 * When the pack is gone, the app gets its usual icon again.
 */
object CustomIcons {
    private const val PREFS = "custom_icons"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(packageName: String, activityName: String) = "$packageName/$activityName"

    private fun decode(value: String): PackIcon? {
        val slash = value.indexOf('/')
        if (slash <= 0 || slash == value.lastIndex) return null
        return PackIcon(value.substring(0, slash), value.substring(slash + 1))
    }

    fun get(context: Context, packageName: String, activityName: String): PackIcon? =
        prefs(context).getString(key(packageName, activityName), null)?.let(::decode)

    /** Chooses [icon] for the app, or goes back to its default icon with null. */
    fun set(context: Context, packageName: String, activityName: String, icon: PackIcon?) {
        prefs(context).edit {
            val key = key(packageName, activityName)
            if (icon == null) remove(key) else putString(key, "${icon.pack}/${icon.drawable}")
        }
    }

    /** The icon packs that some chosen icon comes from. */
    fun packsInUse(context: Context): Set<String> =
        prefs(context).all.values.mapNotNull { (it as? String)?.let(::decode)?.pack }.toSet()
}
