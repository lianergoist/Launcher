package org.fossify.home.views

import android.os.SystemClock
import org.fossify.home.helpers.FolderHover
import org.fossify.home.models.HomeScreenGridItem

/**
 * The item being dragged over the home screen and where the finger is.
 *
 * It opens and closes folders under the item as it is held over them, and turns the page at
 * the screen edges, through [Host]. Where the item lands is decided by
 * [org.fossify.home.helpers.DropPlanner] when the finger is lifted.
 */
class DragController(
    private val host: Host,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) {
    interface Host {
        /** Whether the open folder contains the point, or null if no folder is open. */
        fun isInsideOpenFolder(x: Int, y: Int): Boolean?

        fun closeFolder()

        /** The closed folder that the dragged [item] is over, if it can go into folders. */
        fun folderUnder(x: Int, y: Int, item: HomeScreenGridItem): HomeScreenGridItem?

        /** Opens [folder] for [item], or refuses when it is full. */
        fun openFolderFor(folder: HomeScreenGridItem, item: HomeScreenGridItem)

        /** The finger moved to [x], [y]: near a screen edge, the page turns. */
        fun movedTo(x: Int, y: Int)

        /** The drag is over and the grid may show what changed meanwhile. */
        fun dragEnded()
    }

    private val hover = FolderHover()

    var item: HomeScreenGridItem? = null
        private set

    /** Where the finger is, or -1 before it has moved. */
    var x = -1
        private set
    var y = -1
        private set

    val isDragging get() = item != null
    val hasMoved get() = item != null && x != -1 && y != -1

    fun start(item: HomeScreenGridItem) {
        this.item = item
        x = -1
        y = -1
        hover.reset()
    }

    fun moveTo(x: Int, y: Int) {
        val dragged = item ?: return
        this.x = x
        this.y = y
        val now = clock()

        host.isInsideOpenFolder(x, y)?.let { inside ->
            if (hover.openFolder(inside, now)) {
                host.closeFolder()
            }
        }

        val folder = if (host.isInsideOpenFolder(x, y) == null) host.folderUnder(x, y, dragged) else null
        if (hover.overFolder(folder?.id, now) && folder != null) {
            host.openFolderFor(folder, dragged)
        }

        host.movedTo(x, y)
    }

    /** The drop is done, or the drag was given up. */
    fun finish() {
        if (item == null) {
            return
        }
        item = null
        x = -1
        y = -1
        hover.reset()
        host.dragEnded()
    }
}
