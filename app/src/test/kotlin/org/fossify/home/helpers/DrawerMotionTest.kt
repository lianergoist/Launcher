package org.fossify.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerMotionTest {
    private val height = 2000

    @Test
    fun aClosedDrawerSitsBelowTheScreenAndAnOpenOneAtTheTop() {
        assertEquals(2000f, DrawerMotion.y(DrawerState.Closed, height))
        assertEquals(0f, DrawerMotion.y(DrawerState.Open, height))
    }

    @Test
    fun aDraggedDrawerFollowsTheFinger() {
        // from closed, the finger moves 500 px up: a quarter open
        val state = DrawerMotion.dragged(startY = 2000f, dy = -500f, height = height)

        assertEquals(0.25f, state.openness, 0.0001f)
        assertEquals(1500f, DrawerMotion.y(state, height))
    }

    @Test
    fun aDragStopsAtTheScreenEdges() {
        assertEquals(1f, DrawerMotion.dragged(0f, -300f, height).openness)
        assertEquals(0f, DrawerMotion.dragged(2000f, 300f, height).openness)
    }

    @Test
    fun aDrawerLetGoPastHalfWayOpensAndOtherwiseCloses() {
        assertEquals(DrawerState.Open, DrawerMotion.settle(DrawerState.Dragging(0.6f)))
        assertEquals(DrawerState.Closed, DrawerMotion.settle(DrawerState.Dragging(0.4f)))
        assertEquals(DrawerState.Closed, DrawerMotion.settle(DrawerState.Dragging(0.5f)))
    }

    @Test
    fun aDrawerAtRestStaysWhereItIs() {
        assertEquals(DrawerState.Open, DrawerMotion.settle(DrawerState.Open))
        assertEquals(DrawerState.Closed, DrawerMotion.settle(DrawerState.Closed))
    }

    @Test
    fun theStateKeepsItsPlaceWhenTheHeightChanges() {
        // on rotation the drawer stays closed, open or as far open as it was
        val dragging = DrawerState.Dragging(0.25f)

        assertEquals(1200f, DrawerMotion.y(DrawerState.Closed, 1200))
        assertEquals(0f, DrawerMotion.y(DrawerState.Open, 1200))
        assertEquals(900f, DrawerMotion.y(dragging, 1200))
    }

    @Test
    fun opennessIsReadBackFromAPosition() {
        assertEquals(0.5f, DrawerMotion.openness(1000f, height))
        assertEquals(0f, DrawerMotion.openness(2500f, height))
        assertEquals(0f, DrawerMotion.openness(100f, 0))
    }
}
