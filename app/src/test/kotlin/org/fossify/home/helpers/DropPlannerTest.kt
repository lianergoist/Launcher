package org.fossify.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

class DropPlannerTest {
    private fun icon(id: Long, column: Int, row: Int, docked: Boolean = false, page: Int = 0) =
        Footprint(id, CellRect(column, row, column, row), Footprint.Kind.ICON, docked = docked, page = page)

    private fun folder(id: Long, column: Int, row: Int) =
        Footprint(id, CellRect(column, row, column, row), Footprint.Kind.FOLDER)

    private fun widget(id: Long, cells: CellRect, outOfBounds: Boolean = false, page: Int = 0) =
        Footprint(id, cells, Footprint.Kind.WIDGET, outOfBounds = outOfBounds, page = page)

    @Test
    fun anAppLandsInAnEmptyCell() {
        val plan = DropPlanner.forIcon(2, 3, listOf(icon(1, 0, 0)), draggedId = null)

        assertEquals(DropPlan(Drop.Cell(2, 3)), plan)
    }

    @Test
    fun anAppDroppedOntoAnotherAppOrAFolderGoesIntoAFolder() {
        val shown = listOf(icon(1, 0, 0), folder(2, 1, 0))

        assertEquals(Drop.Onto(0, 0, 1, targetIsFolder = false), DropPlanner.forIcon(0, 0, shown, 9).drop)
        assertEquals(Drop.Onto(1, 0, 2, targetIsFolder = true), DropPlanner.forIcon(1, 0, shown, 9).drop)
    }

    @Test
    fun anAppCannotLandOnAWidgetOrADockedApp() {
        val shown = listOf(widget(1, CellRect(0, 0, 3, 1)), icon(2, 2, 5, docked = true))

        assertEquals(Drop.Blocked, DropPlanner.forIcon(3, 1, shown, 9).drop)
        assertEquals(Drop.Blocked, DropPlanner.forIcon(2, 5, shown, 9).drop)
    }

    @Test
    fun anAppLetGoWhereItStartedStaysThere() {
        assertEquals(Drop.Cell(1, 1), DropPlanner.forIcon(1, 1, listOf(icon(4, 1, 1)), draggedId = 4).drop)
    }

    @Test
    fun aFolderStaysOutOfTheDockAndOffOtherItems() {
        val shown = listOf(icon(1, 0, 0), folder(2, 3, 3))

        assertEquals(Drop.Blocked, DropPlanner.forFolder(2, 5, dockRow = 5, shown, 2).drop)
        assertEquals(Drop.Blocked, DropPlanner.forFolder(0, 0, dockRow = 5, shown, 2).drop)
        assertEquals(Drop.Cell(3, 3), DropPlanner.forFolder(3, 3, dockRow = 5, shown, 2).drop)
        assertEquals(Drop.Cell(1, 2), DropPlanner.forFolder(1, 2, dockRow = 5, shown, 2).drop)
    }

    @Test
    fun aWidgetNeedsAllItsCellsEmpty() {
        val shown = listOf(icon(1, 3, 2))

        assertEquals(Drop.Blocked, DropPlanner.forWidget(CellRect(2, 1, 3, 2), shown, 7).drop)
        assertEquals(Drop.Area(CellRect(0, 0, 1, 1)), DropPlanner.forWidget(CellRect(0, 0, 1, 1), shown, 7).drop)
    }

    @Test
    fun aWidgetThatNoLongerFitsMakesRoomAndIsRemoved() {
        val stale = widget(5, CellRect(0, 0, 4, 6), outOfBounds = true)

        assertEquals(DropPlan(Drop.Cell(1, 1), listOf(5L)), DropPlanner.forIcon(1, 1, listOf(stale), 9))
        assertEquals(DropPlan(Drop.Cell(1, 1), listOf(5L)), DropPlanner.forFolder(1, 1, 5, listOf(stale), 9))
        assertEquals(
            DropPlan(Drop.Area(CellRect(0, 0, 1, 0)), listOf(5L)),
            DropPlanner.forWidget(CellRect(0, 0, 1, 0), listOf(stale), 9)
        )
    }

    @Test
    fun aDraggedWidgetIsCenteredOnTheFingerAndKeptInsideTheGrid() {
        // 5 columns, 6 rows of which the last is the dock
        assertEquals(CellRect(1, 1, 3, 2), DropPlanner.widgetCells(2, 1, 3, 2, 5, 6))
        assertEquals(CellRect(0, 0, 2, 1), DropPlanner.widgetCells(0, 0, 3, 2, 5, 6))
        assertEquals(CellRect(2, 0, 4, 1), DropPlanner.widgetCells(4, 0, 3, 2, 5, 6))
        // never into the dock row
        assertEquals(CellRect(0, 3, 1, 4), DropPlanner.widgetCells(0, 5, 2, 2, 5, 6))
    }

    @Test
    fun aPinnedShortcutGoesToTheFirstEmptyCellOfTheFirstPage() {
        // upstream issue 91: with one page, the shortcut went to a new page
        val items = listOf(icon(1, 0, 0), icon(2, 1, 0), icon(3, 0, 5, docked = true))

        assertEquals(PageCell(0, 2, 0), DropPlanner.firstEmptyCell(items, columnCount = 5, rowCount = 6))
    }

    @Test
    fun aPinnedShortcutGoesBelowAWidgetAtTheTop() {
        // upstream issue 91: a widget across the top row
        val items = listOf(widget(1, CellRect(0, 0, 4, 1)))

        assertEquals(PageCell(0, 0, 2), DropPlanner.firstEmptyCell(items, columnCount = 5, rowCount = 6))
    }

    @Test
    fun aPinnedShortcutGoesToTheLastPageOrANewOne() {
        val fullPage = widget(1, CellRect(0, 0, 4, 4))
        val secondPage = listOf(fullPage, widget(2, CellRect(0, 0, 4, 2), page = 1))

        assertEquals(PageCell(1, 0, 3), DropPlanner.firstEmptyCell(secondPage, 5, 6))
        assertEquals(PageCell(1, 0, 0), DropPlanner.firstEmptyCell(listOf(fullPage), 5, 6))
        assertEquals(PageCell(0, 0, 0), DropPlanner.firstEmptyCell(emptyList(), 5, 6))
    }
}
