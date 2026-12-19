package org.fossify.home.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import org.fossify.home.extensions.config
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** An installed icon pack, as the settings list it. */
data class IconPackInfo(val packageName: String, val label: String)

/**
 * Icon packs in the format of ADW and Nova, which nearly every pack ships.
 * The pack chosen in the settings is read once and kept until it changes or is updated.
 */
object IconPacks {
    private const val TAG = "IconPacks"

    /** The intents icon packs answer to; packs list several of them, so they are merged. */
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme",
    )

    private class Loaded(val packageName: String, val resources: Resources, val filter: IconPackFilter)

    @Volatile
    private var loaded: Loaded? = null


    fun installed(context: Context): List<IconPackInfo> {
        val pm = context.packageManager
        return ACTIONS
            .flatMap { action -> pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA) }
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { IconPackInfo(it.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * True when the icons shown are out of date, since another pack was chosen or the pack was
     * updated or uninstalled; the home screen reads them again on its next resume or app change.
     */
    @Volatile
    var iconsChanged = false

    /** Shows the icons of [packageName], or the system's with an empty one. */
    fun choose(context: Context, packageName: String) {
        if (context.config.iconPack == packageName) return
        context.config.iconPack = packageName
        packChanged()
    }

    /** Forgets the pack read and the icons made from it, e.g. after the pack was updated. */
    fun packChanged() {
        loaded = null
        PackIcons.clear()
        AppIconCache.clear()
        iconsChanged = true
    }

    /**
     * The pack's icon for an activity, [sizePx] square, or null without a pack or when the pack
     * neither has an icon for it nor fits other apps. [original] is the app's own, unbadged icon.
     */
    fun iconFor(
        context: Context,
        packageName: String,
        activityName: String,
        sizePx: Int,
        original: () -> Drawable,
    ): Bitmap? {
        val pack = current(context) ?: return null
        val filter = pack.filter
        filter.drawableFor(packageName, activityName)?.let { name ->
            drawable(pack.resources, pack.packageName, name)?.let {
                return it.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            }
        }
        if (!filter.themesOthers) return null
        return compose(pack, filter, packageName, activityName, sizePx, original())
    }

    private fun current(context: Context): Loaded? {
        val packageName = context.config.iconPack
        if (packageName.isEmpty()) return null
        loaded?.takeIf { it.packageName == packageName }?.let { return it }

        return synchronized(this) {
            loaded?.takeIf { it.packageName == packageName } ?: load(context, packageName)?.also { loaded = it }
        }
    }

    // a pack is another app's code and resources, which can fail in any way
    @Suppress("TooGenericExceptionCaught")
    private fun load(context: Context, packageName: String): Loaded? = try {
        val resources = context.packageManager.getResourcesForApplication(packageName)
        Loaded(packageName, resources, readFilter(resources, packageName))
    } catch (e: Exception) {
        // uninstalled meanwhile, or a broken pack: the system icons are used
        Log.w(TAG, "Cannot read icon pack $packageName", e)
        null
    }

    @SuppressLint("DiscouragedApi")
    internal fun readFilter(resources: Resources, packageName: String): IconPackFilter {
        val filter = IconPackFilter()
        val xmlId = resources.getIdentifier("appfilter", "xml", packageName)
        if (xmlId != 0) {
            resources.getXml(xmlId).use { readTags(it, filter) }
        } else {
            resources.assets.open("appfilter.xml").use { input ->
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(input, null)
                readTags(parser, filter)
            }
        }
        return filter
    }

    private fun readTags(parser: XmlPullParser, filter: IconPackFilter) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                filter.addTag(parser.name) { parser.getAttributeValue(null, it) }
            }
            event = parser.next()
        }
    }

    @SuppressLint("DiscouragedApi")
    internal fun drawable(resources: Resources, packageName: String, name: String): Drawable? {
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return try {
            ResourcesCompat.getDrawable(resources, id, null)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    /**
     * The app's own icon, cut by the pack's mask, on the pack's background and under its frame.
     * The background goes behind afterwards, so that the mask only cuts the icon.
     */
    private fun compose(
        pack: Loaded,
        filter: IconPackFilter,
        packageName: String,
        activityName: String,
        sizePx: Int,
        original: Drawable,
    ): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val whole = Rect(0, 0, sizePx, sizePx)

        val inset = ((sizePx - sizePx * filter.scale) / 2f).toInt()
        original.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).let { icon ->
            val target = Rect(inset, inset, sizePx - inset, sizePx - inset)
            canvas.drawBitmap(icon, null, target, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        filter.mask?.let { drawable(pack.resources, pack.packageName, it) }?.let { mask ->
            // the mask's opaque pixels cut the icon away, as in ADW
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            canvas.drawBitmap(mask.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888), null, whole, paint)
        }

        filter.backFor(packageName, activityName)?.let { drawable(pack.resources, pack.packageName, it) }?.let { back ->
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
            }
            canvas.drawBitmap(back.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888), null, whole, paint)
        }

        filter.front?.let { drawable(pack.resources, pack.packageName, it) }?.apply {
            bounds = whole
            draw(canvas)
        }
        return bitmap
    }
}
