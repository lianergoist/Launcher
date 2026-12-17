package dk.rpix.launcher.helpers

import dk.rpix.launcher.models.HomeScreenGridItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSyncTest {
    private fun widget(id: Long, widgetId: Int, className: String = "Clock") = HomeScreenGridItem(
        id = id, left = 0, top = 0, right = 1, bottom = 0, page = 0, packageName = "org.example",
        activityName = "", title = "", type = ITEM_TYPE_WIDGET, className = className,
        widgetId = widgetId, shortcutId = ""
    )

    private fun icon(id: Long) = HomeScreenGridItem(
        id = id, left = 0, top = 1, right = 0, bottom = 1, page = 0, packageName = "org.example",
        activityName = "Main", title = "App", type = ITEM_TYPE_ICON, className = "",
        widgetId = -1, shortcutId = ""
    )

    private fun plan(
        shownIds: Set<Int>,
        items: List<HomeScreenGridItem>,
        notPlaceable: Set<Long> = emptySet(),
        withoutProvider: Set<Long> = emptySet(),
        unbound: Set<Int> = emptySet(),
        rebinding: Set<Long> = emptySet(),
    ) = WidgetSync.plan(
        shownIds = shownIds,
        items = items,
        isPlaceable = { it.id !in notPlaceable },
        hasProvider = { it.id !in withoutProvider },
        isBound = { it.widgetId !in unbound },
        rebinding = rebinding,
    )

    private fun List<HomeScreenGridItem>.ids() = map { it.id }

    @Test
    fun aBoundWidgetWithoutAViewGetsOne() {
        val result = plan(emptySet(), listOf(widget(1, 30), icon(2)))

        assertEquals(listOf(1L), result.create.ids())
        assertTrue(result.move.isEmpty())
        assertTrue(result.rebind.isEmpty())
        assertTrue(result.remove.isEmpty())
    }

    @Test
    fun aShownWidgetIsOnlyMovedNeverCreatedAgain() {
        // #320: a second pass must not stack a second view on the first
        val result = plan(setOf(30), listOf(widget(1, 30)))

        assertEquals(listOf(1L), result.move.ids())
        assertTrue(result.create.isEmpty())
    }

    @Test
    fun theViewOfARemovedWidgetIsRemoved() {
        // #64: the widget is gone from the database, e.g. with its app
        val result = plan(setOf(30, 31), listOf(widget(1, 30)))

        assertEquals(setOf(31), result.remove)
    }

    @Test
    fun aWidgetWhoseAppIsMissingIsHiddenButNotDeleted() {
        val result = plan(setOf(30), listOf(widget(1, 30)), withoutProvider = setOf(1))

        // the view goes, but nothing asks for the row or the ID to be deleted
        assertEquals(setOf(30), result.remove)
        assertTrue(result.create.isEmpty())
        assertTrue(result.rebind.isEmpty())
    }

    @Test
    fun aWidgetThatDoesNotFitTheGridIsHidden() {
        val result = plan(setOf(30), listOf(widget(1, 30)), notPlaceable = setOf(1))

        assertEquals(setOf(30), result.remove)
        assertTrue(result.move.isEmpty())
    }

    @Test
    fun aStaleIdIsBoundAgainOnce() {
        // #146: after a restore the stored ID is not bound to the provider
        val first = plan(emptySet(), listOf(widget(1, 30)), unbound = setOf(30))
        assertEquals(listOf(1L), first.rebind.ids())

        // while the binding runs, the next snapshots leave it alone
        val second = plan(emptySet(), listOf(widget(1, 30)), unbound = setOf(30), rebinding = setOf(1))
        assertTrue(second.rebind.isEmpty())
        assertTrue(second.create.isEmpty())
    }

    @Test
    fun aWidgetWithoutAnIdIsBoundOnce() {
        val result = plan(emptySet(), listOf(widget(1, -1)), unbound = setOf(-1))

        assertEquals(listOf(1L), result.rebind.ids())
        assertTrue(result.create.isEmpty())
    }

    @Test
    fun twoItemsWithTheSameIdGetOneView() {
        val result = plan(emptySet(), listOf(widget(1, 30), widget(2, 30)))

        assertEquals(listOf(1L), result.create.ids())
        assertEquals("the second gets an ID of its own", listOf(2L), result.rebind.ids())
    }

    @Test
    fun onlyWidgetsAreConsidered() {
        val result = plan(emptySet(), listOf(icon(2)))

        assertTrue(result.create.isEmpty())
        assertTrue(result.move.isEmpty())
        assertTrue(result.rebind.isEmpty())
        assertTrue(result.remove.isEmpty())
    }
}
