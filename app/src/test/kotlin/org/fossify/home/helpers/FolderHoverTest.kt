package org.fossify.home.helpers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderHoverTest {
    private val hover = FolderHover(openAfterMs = 500, closeAfterMs = 300)

    @Test
    fun aFolderOpensWhenTheItemIsHeldOverIt() {
        assertFalse(hover.overFolder(7, now = 1000))
        assertFalse(hover.overFolder(7, now = 1400))
        assertTrue(hover.overFolder(7, now = 1501))
    }

    @Test
    fun movingToAnotherFolderStartsTheHoldAgain() {
        hover.overFolder(7, now = 1000)
        assertFalse(hover.overFolder(8, now = 1400))
        assertFalse(hover.overFolder(8, now = 1800))
        assertTrue(hover.overFolder(8, now = 1901))
    }

    @Test
    fun leavingTheFolderStartsTheHoldAgain() {
        hover.overFolder(7, now = 1000)
        hover.overFolder(null, now = 1400)
        assertFalse(hover.overFolder(7, now = 1450))
        assertFalse(hover.overFolder(7, now = 1900))
        assertTrue(hover.overFolder(7, now = 1951))
    }

    @Test
    fun afterOpeningItTakesANewHoldToOpenAgain() {
        hover.overFolder(7, now = 0)
        assertTrue(hover.overFolder(7, now = 501))
        assertFalse(hover.overFolder(7, now = 600))
        assertFalse(hover.overFolder(7, now = 1000))
        assertTrue(hover.overFolder(7, now = 1101))
    }

    @Test
    fun theOpenFolderClosesWhenTheItemIsHeldOutsideIt() {
        assertFalse(hover.openFolder(inside = false, now = 0))
        assertFalse(hover.openFolder(inside = false, now = 300))
        assertTrue(hover.openFolder(inside = false, now = 301))
    }

    @Test
    fun goingBackIntoTheOpenFolderKeepsItOpen() {
        hover.openFolder(inside = false, now = 0)
        hover.openFolder(inside = true, now = 200)
        assertFalse(hover.openFolder(inside = false, now = 400))
        assertFalse(hover.openFolder(inside = false, now = 700))
        assertTrue(hover.openFolder(inside = false, now = 701))
    }
}
