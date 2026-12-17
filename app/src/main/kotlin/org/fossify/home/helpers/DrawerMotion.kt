package org.fossify.home.helpers

/** Where a drawer (the app drawer or the widgets list) is. */
sealed interface DrawerState {
    object Closed : DrawerState
    object Open : DrawerState

    /** Under the finger; [openness] goes from 0 (closed) to 1 (open). */
    data class Dragging(val openness: Float) : DrawerState
}

/**
 * The geometry of a drawer that slides up over the home screen, free of Android views so it can
 * be tested on the JVM. The drawer's position is derived from its state and the current height,
 * never stored as a raw y, so it stays right when the height changes, e.g. on rotation.
 *
 * [org.fossify.home.views.DrawerController] uses it.
 */
object DrawerMotion {
    /** A released drawer opens when it is open further than this, and closes otherwise. */
    private const val SETTLE_OPEN_THRESHOLD = 0.5f

    /** The y of the drawer's top edge in [state], for a screen [height] pixels high. */
    fun y(state: DrawerState, height: Int): Float = when (state) {
        DrawerState.Closed -> height.toFloat()
        DrawerState.Open -> 0f
        is DrawerState.Dragging -> (1f - state.openness) * height
    }

    /** How far open a drawer whose top edge is at [y] is, from 0 to 1. */
    fun openness(y: Float, height: Int): Float =
        if (height <= 0) 0f else (1f - y / height).coerceIn(0f, 1f)

    /** The state after the finger moved [dy] pixels (down is positive) from a drawer at [startY]. */
    fun dragged(startY: Float, dy: Float, height: Int): DrawerState.Dragging =
        DrawerState.Dragging(openness(startY + dy, height))

    /** Where a drawer comes to rest when the finger lets go: open past half way, else closed. */
    fun settle(state: DrawerState): DrawerState = when (state) {
        is DrawerState.Dragging -> if (state.openness > SETTLE_OPEN_THRESHOLD) DrawerState.Open else DrawerState.Closed
        else -> state
    }
}
