package org.fossify.home.helpers

/** A rectangle of grid cells, both ends included. */
data class CellRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(column: Int, row: Int) = column in left..right && row in top..bottom

    fun overlaps(other: CellRect) =
        left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom
}

/**
 * The cells an item takes on the home screen, with a docked item already moved to the dock
 * row. [outOfBounds] marks a widget that no longer fits the grid, for example after the
 * grid got fewer rows; it is not shown and does not block a drop.
 */
data class Footprint(
    val id: Long?,
    val cells: CellRect,
    val kind: Kind,
    val docked: Boolean = false,
    val outOfBounds: Boolean = false,
    val page: Int = 0,
) {
    enum class Kind { ICON, FOLDER, WIDGET }

    val isStaleWidget get() = kind == Kind.WIDGET && outOfBounds
}

/** Where a dragged item lands when it is let go. */
sealed interface Drop {
    /** An empty cell. */
    data class Cell(val column: Int, val row: Int) : Drop

    /** Onto an app or a folder on the grid: into that folder, or a new one with the app. */
    data class Onto(val column: Int, val row: Int, val targetId: Long, val targetIsFolder: Boolean) : Drop

    /** Empty cells for a widget. */
    data class Area(val cells: CellRect) : Drop

    /** Nowhere: the item goes back where it came from. */
    data object Blocked : Drop
}

/** A [drop], and the out of bounds widgets under it, which are removed to make room. */
data class DropPlan(val drop: Drop, val staleWidgetIds: List<Long> = emptyList())

/** A cell on a given page. */
data class PageCell(val page: Int, val column: Int, val row: Int)

/**
 * Decides where a dragged item lands, from what is on the shown page and the dock.
 *
 * Pure Kotlin without Android types, so that it can be unit tested.
 */
object DropPlanner {
    /** An app or shortcut let go over [column], [row]. */
    fun forIcon(column: Int, row: Int, shown: List<Footprint>, draggedId: Long?): DropPlan {
        val (stale, others) = split(shown, draggedId) { it.contains(column, row) }
        val hit = others.firstOrNull { it.cells.contains(column, row) }
        val drop = when {
            hit == null -> Drop.Cell(column, row)
            // apps in the dock do not become folders
            hit.kind != Footprint.Kind.WIDGET && !hit.docked && hit.id != null ->
                Drop.Onto(column, row, hit.id, hit.kind == Footprint.Kind.FOLDER)

            else -> Drop.Blocked
        }
        return DropPlan(drop, stale)
    }

    /** A folder let go over [column], [row]; folders stay out of the dock row [dockRow]. */
    fun forFolder(column: Int, row: Int, dockRow: Int, shown: List<Footprint>, draggedId: Long?): DropPlan {
        if (row == dockRow) {
            return DropPlan(Drop.Blocked)
        }
        val (stale, others) = split(shown, draggedId) { it.contains(column, row) }
        val drop = if (others.any { it.cells.contains(column, row) }) {
            Drop.Blocked
        } else {
            Drop.Cell(column, row)
        }
        return DropPlan(drop, stale)
    }

    /** A widget let go so that it would take [cells]. */
    fun forWidget(cells: CellRect, shown: List<Footprint>, draggedId: Long?): DropPlan {
        val (stale, others) = split(shown, draggedId) { it.overlaps(cells) }
        val drop = if (others.any { it.cells.overlaps(cells) }) Drop.Blocked else Drop.Area(cells)
        return DropPlan(drop, stale)
    }

    /**
     * The cells a widget of [width] × [height] cells takes when its center is dragged to
     * [column], [row]: moved inside the grid when it would stick out, and kept out of the
     * dock, which is the last of [rowCount] rows.
     */
    fun widgetCells(column: Int, row: Int, width: Int, height: Int, columnCount: Int, rowCount: Int): CellRect {
        var left = column - (width - 1) / 2
        var top = row
        left = left.coerceAtMost(columnCount - width).coerceAtLeast(0)
        top = top.coerceAtMost(rowCount - 1 - height).coerceAtLeast(0)
        return CellRect(left, top, left + width - 1, top + height - 1)
    }

    /**
     * The first empty cell outside the dock, in reading order, on the first page that has one;
     * else the top left cell of a new page after the last one.
     */
    fun firstEmptyCell(items: List<Footprint>, columnCount: Int, rowCount: Int): PageCell {
        val lastPage = items.maxOfOrNull { it.page } ?: 0
        val cellsInReadingOrder = (0 until rowCount - 1).flatMap { row ->
            (0 until columnCount).map { column -> column to row }
        }
        for (page in 0..lastPage) {
            val onPage = items.filter { it.page == page && !it.docked }
            val free = cellsInReadingOrder.firstOrNull { (column, row) ->
                onPage.none { it.cells.contains(column, row) }
            }
            if (free != null) return PageCell(page, free.first, free.second)
        }
        return PageCell(lastPage + 1, 0, 0)
    }

    private fun split(
        shown: List<Footprint>,
        draggedId: Long?,
        isUnder: (CellRect) -> Boolean,
    ): Pair<List<Long>, List<Footprint>> {
        val others = shown.filter { draggedId == null || it.id != draggedId }
        val stale = others.filter { it.isStaleWidget && isUnder(it.cells) }.mapNotNull { it.id }
        return stale to others.filter { !it.isStaleWidget }
    }
}
