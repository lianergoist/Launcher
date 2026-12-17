package org.fossify.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRulesTest {
    @Test
    fun aFullFolderTakesNoMoreButItsOwnItemsCanMove() {
        assertTrue(FolderRules.canTake(15, alreadyInside = false))
        assertFalse(FolderRules.canTake(16, alreadyInside = false))
        assertTrue(FolderRules.canTake(16, alreadyInside = true))
    }

    @Test
    fun aFolderIsLaidOutAsSquareAsItCanBe() {
        val sizes = (1..16).map { FolderRules.columns(it) to FolderRules.rows(it) }

        assertEquals(1 to 1, sizes[0])
        assertEquals(2 to 1, sizes[1])
        assertEquals(2 to 2, sizes[3])
        assertEquals(3 to 2, sizes[4])
        assertEquals(3 to 3, sizes[8])
        assertEquals(4 to 3, sizes[9])
        assertEquals(4 to 4, sizes[15])
        assertEquals(0 to 0, FolderRules.columns(0) to FolderRules.rows(0))
    }

    @Test
    fun placesFillTheRowsFromTheLeft() {
        assertEquals(0 to 0, FolderRules.cellOf(0, 5))
        assertEquals(2 to 0, FolderRules.cellOf(2, 5))
        assertEquals(0 to 1, FolderRules.cellOf(3, 5))
        assertEquals(1 to 1, FolderRules.cellOf(4, 5))
    }

    @Test
    fun aNewItemGoesToThePlaceAskedForOrToTheEnd() {
        assertEquals(listOf(1L, 9L, 2L, 3L), FolderRules.reorder(listOf(1, 2, 3), 9, 1))
        assertEquals(listOf(1L, 2L, 3L, 9L), FolderRules.reorder(listOf(1, 2, 3), 9, null))
        // a place past the end is the end
        assertEquals(listOf(1L, 2L, 3L, 9L), FolderRules.reorder(listOf(1, 2, 3), 9, 8))
    }

    @Test
    fun anItemMovedInsideItsFolderLeavesNoGap() {
        assertEquals(listOf(2L, 3L, 1L), FolderRules.reorder(listOf(1, 2, 3), 1, 2))
        assertEquals(listOf(3L, 1L, 2L), FolderRules.reorder(listOf(1, 2, 3), 3, 0))
        // dropped onto its own closed folder, it goes to the end
        assertEquals(listOf(1L, 3L, 2L), FolderRules.reorder(listOf(1, 2, 3), 2, null))
    }

    @Test
    fun onlyThePlacesThatChangeAreWritten() {
        val children = listOf(FolderChild(1, 0), FolderChild(2, 1), FolderChild(3, 2))

        assertEquals(mapOf(1L to 2, 2L to 0, 3L to 1), FolderRules.placesFor(listOf(2, 3, 1), children))
        assertEquals(emptyMap<Long, Int>(), FolderRules.placesFor(listOf(1, 2, 3), children))
        // a new item is not stored yet, so it has no place to change
        assertEquals(mapOf(2L to 2, 3L to 3), FolderRules.placesFor(listOf(1, 9, 2, 3), children))
    }

    @Test
    fun anEmptyFolderIsRemoved() {
        assertEquals(FolderTidy.Remove, FolderRules.tidy(emptyList()))
    }

    @Test
    fun aFolderWithOneItemLeftTurnsIntoThatItem() {
        assertEquals(FolderTidy.Dissolve(7), FolderRules.tidy(listOf(FolderChild(7, 3))))
    }

    @Test
    fun aGapLeftByARemovedItemIsClosed() {
        val children = listOf(FolderChild(1, 0), FolderChild(3, 2), FolderChild(4, 3))

        assertEquals(FolderTidy.Renumber(mapOf(3L to 1, 4L to 2)), FolderRules.tidy(children))
    }

    @Test
    fun itemsOnTheSamePlaceAreSpreadOutInAFixedOrder() {
        val children = listOf(FolderChild(5, 1), FolderChild(2, 1), FolderChild(8, 0))

        assertEquals(FolderTidy.Renumber(mapOf(5L to 2)), FolderRules.tidy(children))
    }

    @Test
    fun aTidyFolderIsLeftAlone() {
        val children = listOf(FolderChild(1, 0), FolderChild(2, 1))

        assertEquals(FolderTidy.Renumber(emptyMap()), FolderRules.tidy(children))
    }
}
