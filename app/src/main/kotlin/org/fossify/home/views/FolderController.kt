package org.fossify.home.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.view.animation.DecelerateInterpolator
import org.fossify.home.helpers.FolderRules
import org.fossify.home.models.HomeScreenGridItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// in a non-square cell, the gap between the items of an open folder is this share of the cell
private const val GAP_DIVISOR = 5f

// above the title, between the title and the items, and below the items
private const val VERTICAL_PADDINGS = 3

/**
 * The open folder on the home screen: which one it is, how far its opening or closing animation
 * has come, and where it and its items are drawn. [HomeScreenGrid] draws it and routes touches
 * to it; the order of the items and what happens when they leave is in [FolderRules].
 *
 * The open folder is kept by its ID and looked up in the items shown now, so a new snapshot of
 * the home screen never leaves it pointing at an old copy.
 */
@Suppress("TooManyFunctions")
class FolderController(private val host: Host) {
    interface Host {
        /** The folder [id] as it is shown now, or null when it is gone. */
        fun folderItem(id: Long): HomeScreenGridItem?

        /** The items in the folder [folderId], in their order. */
        fun childrenOf(folderId: Long): List<HomeScreenGridItem>

        /** The center of the cell of [folder], or null before the cells are known. */
        fun cellCenter(folder: HomeScreenGridItem): PointF?

        /** Where an open folder may be drawn. */
        fun bounds(): RectF

        fun metrics(): Metrics

        fun redraw()

        /** Runs [action] on the UI thread after the current one, like View.post. */
        fun post(action: () -> Unit)

        /** A folder was opened or closed: what accessibility services see has changed. */
        fun openFolderChanged()
    }

    /**
     * The sizes an open folder is drawn with, in pixels. [labelHeight] is the room for the labels
     * under the icons, or 0 when labels are hidden.
     */
    data class Metrics(
        val cellWidth: Int,
        val cellHeight: Int,
        val padding: Float,
        val titleHeight: Float,
        val labelHeight: Float,
    ) {
        val cellSize get() = min(cellWidth, cellHeight)
        val gap get() = if (cellSize == cellWidth) 0f else cellSize / GAP_DIVISOR
        val rowGap get() = gap + labelHeight
    }

    private var openId: Long? = null
    private var closing = false
    private var animator: ValueAnimator? = null

    /** How large the open folder is drawn, from 0 to 1, while it opens or closes. */
    var scale = 1f
        private set

    /** The open folder, or null. */
    val openFolder: HomeScreenGridItem?
        get() = openId?.let(host::folderItem)

    val isOpen get() = openId != null

    fun isOpen(folderId: Long?) = folderId != null && folderId == openId

    /** The items of the open folder, in their order. */
    fun children(): List<HomeScreenGridItem> = openId?.let(host::childrenOf).orEmpty()

    /** Opens [folder]; when another folder is open, that one closes instead. */
    fun open(folder: HomeScreenGridItem) {
        val id = folder.id ?: return
        when (openId) {
            null -> {
                openId = id
                closing = false
                scale = 0f
                host.post { animate(to = 1f, duration = ANIMATION_DURATION) { host.redraw() } }
                host.redraw()
            }

            id -> {}
            else -> close()
        }
        host.openFolderChanged()
    }

    fun close(redraw: Boolean = false) {
        if (openId == null) {
            return
        }
        host.post {
            if (openId == null || closing) {
                return@post
            }
            closing = true
            animate(to = CLOSED_SCALE, duration = (ANIMATION_DURATION * max(0f, scale - CLOSED_SCALE)).toLong()) {
                openId = null
                closing = false
                if (redraw) {
                    host.redraw()
                }
                host.openFolderChanged()
            }
        }
    }

    /** The shown items changed: an open folder that is gone, e.g. emptied, closes at once. */
    fun itemsChanged() {
        val id = openId ?: return
        if (host.folderItem(id) == null) {
            stopAnimation()
            openId = null
            closing = false
            scale = 1f
            host.openFolderChanged()
        }
    }

    /** The open folder's frame, or an empty one when no folder is open. */
    fun drawingRect(): RectF {
        val folder = openFolder ?: return RectF()
        val count = host.childrenOf(folder.id!!).size
        val center = host.cellCenter(folder)
        if (count == 0 || center == null) {
            return RectF()
        }

        val metrics = host.metrics()
        val columns = FolderRules.columns(count)
        val rows = FolderRules.rows(count)
        val width = columns * metrics.cellSize + 2 * metrics.padding + (columns - 1) * metrics.gap
        val height = rows * metrics.cellSize + VERTICAL_PADDINGS * metrics.padding + metrics.titleHeight +
            rows * metrics.rowGap
        var left = center.x - width / 2
        var top = center.y - height / 2

        // keep it on the screen
        val bounds = host.bounds()
        if (left < bounds.left) left = bounds.left
        if (left + width > bounds.right) left = bounds.right - width
        if (top < bounds.top) top = bounds.top
        if (top + height > bounds.bottom) top = bounds.bottom - height
        return RectF(left, top, left + width, top + height)
    }

    /** The part of the open folder where its items are. */
    fun itemsRect(): RectF {
        val frame = drawingRect()
        if (frame.isEmpty) {
            return frame
        }
        val metrics = host.metrics()
        return RectF(
            frame.left + metrics.padding,
            frame.top + metrics.padding * 2 + metrics.titleHeight,
            frame.right - metrics.padding,
            frame.bottom - metrics.padding
        )
    }

    /** Where [child] of the open folder is drawn, or null when it is not in it. */
    fun itemRect(child: HomeScreenGridItem): Rect? {
        val children = children()
        val place = children.indexOfFirst { it.id == child.id }
        if (place == -1) {
            return null
        }
        val items = itemsRect()
        val metrics = host.metrics()
        val (column, row) = FolderRules.cellOf(place, children.size)
        val left = (items.left + column * (metrics.cellSize + metrics.gap)).roundToInt()
        val top = (items.top + row * (metrics.cellSize + metrics.rowGap)).roundToInt()
        return Rect(left, top, left + metrics.cellSize, top + metrics.cellSize)
    }

    /** The place in the open folder closest to [x], [y], counting the empty places of its last row. */
    fun placeAt(x: Int, y: Int): Int {
        val count = children().size
        val slots = FolderRules.columns(count) * FolderRules.rows(count)
        return (0 until slots).minByOrNull {
            val center = slotCenter(it, count)
            abs(center.x - x) + abs(center.y - y)
        } ?: 0
    }

    /** The center of [place] in the open folder, which has [count] items. */
    fun slotCenter(place: Int, count: Int = children().size): PointF {
        val items = itemsRect()
        val metrics = host.metrics()
        val (column, row) = FolderRules.cellOf(place, count)
        return PointF(
            items.left + column * (metrics.cellSize + metrics.gap) + metrics.cellSize / 2f,
            items.top + row * (metrics.cellSize + metrics.rowGap) + metrics.cellSize / 2f
        )
    }

    private fun animate(to: Float, duration: Long, onEnd: () -> Unit) {
        stopAnimation()
        animator = ValueAnimator.ofFloat(scale, to).apply {
            interpolator = DecelerateInterpolator()
            this.duration = duration
            addUpdateListener {
                scale = it.animatedValue as Float
                host.redraw()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    scale = to
                    onEnd()
                    if (to == CLOSED_SCALE) {
                        scale = 1f
                    }
                }
            })
            start()
        }
    }

    // a new animation replaces the running one without running its end
    private fun stopAnimation() {
        animator?.apply {
            removeAllListeners()
            removeAllUpdateListeners()
            cancel()
        }
        animator = null
    }

    companion object {
        private const val ANIMATION_DURATION = 200L
        private const val CLOSED_SCALE = 0.2f
    }
}
