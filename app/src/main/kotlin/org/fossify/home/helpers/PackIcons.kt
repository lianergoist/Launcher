package org.fossify.home.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

/** Single icons of any installed icon pack, for the icons chosen for single apps; see [CustomIcons]. */
object PackIcons {
    private const val TAG = "PackIcons"

    /** The resources of packs that icons were taken from, by package name. */
    private val packResources = ConcurrentHashMap<String, Resources>()

    /** Forgets the packs read, e.g. after one was updated. */
    fun clear() {
        packResources.clear()
    }

    private fun resourcesOf(context: Context, pack: String): Resources? {
        packResources[pack]?.let { return it }
        return try {
            context.packageManager.getResourcesForApplication(pack).also { packResources[pack] = it }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** One icon of a pack, [sizePx] square, or null when the pack or the icon is gone. */
    fun bitmapOf(context: Context, icon: PackIcon, sizePx: Int): Bitmap? {
        val resources = resourcesOf(context, icon.pack) ?: return null
        val drawable = IconPacks.drawable(resources, icon.pack, icon.drawable) ?: return null
        return drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    /**
     * The names of every icon [pack] offers, from its `drawable.xml`, or from its `appfilter.xml`
     * when it has none. Call off the main thread.
     */
    // a pack is another app's code and resources, which can fail in any way
    @Suppress("TooGenericExceptionCaught")
    @SuppressLint("DiscouragedApi")
    fun iconNames(context: Context, pack: String): List<String> {
        val resources = resourcesOf(context, pack) ?: return emptyList()
        val listed = try {
            readXml(resources, pack, "drawable") { parser, names ->
                if (parser.name == "item") {
                    parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let(names::add)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read the icon list of $pack", e)
            emptyList()
        }
        val names = listed.ifEmpty { filterOf(resources, pack)?.drawableNames?.toList().orEmpty() }
        return names.distinct().filter { resources.getIdentifier(it, "drawable", pack) != 0 }
    }

    /** The name of [pack]'s own icon for an activity, or null when it has none. */
    fun packIconFor(context: Context, pack: String, packageName: String, activityName: String): String? {
        val resources = resourcesOf(context, pack) ?: return null
        return filterOf(resources, pack)?.drawableFor(packageName, activityName)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun filterOf(resources: Resources, pack: String): IconPackFilter? = try {
        IconPacks.readFilter(resources, pack)
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read the app filter of $pack", e)
        null
    }

    /** The values that [onTag] collects from the pack's XML file [name], as a resource or else an asset. */
    @SuppressLint("DiscouragedApi")
    private fun readXml(
        resources: Resources,
        packageName: String,
        name: String,
        onTag: (XmlPullParser, MutableList<String>) -> Unit,
    ): List<String> {
        val values = ArrayList<String>()
        fun read(parser: XmlPullParser) {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) onTag(parser, values)
                event = parser.next()
            }
        }

        val xmlId = resources.getIdentifier(name, "xml", packageName)
        if (xmlId != 0) {
            resources.getXml(xmlId).use(::read)
        } else {
            resources.assets.open("$name.xml").use { input ->
                read(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(input, null) })
            }
        }
        return values
    }
}
