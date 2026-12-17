package dk.rpix.launcher.helpers

/**
 * The rows and columns of the home screen for one orientation (step 5.2 of the plan). The dock
 * is the last row.
 *
 * Both orientations share the positions of the items: an item that does not fit the grid of
 * the current orientation is kept and not shown, and shows again in the other one.
 */
data class GridProfile(val rows: Int, val columns: Int)
