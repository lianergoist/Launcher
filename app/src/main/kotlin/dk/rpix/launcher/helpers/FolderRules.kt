package dk.rpix.launcher.helpers

import kotlin.math.ceil
import kotlin.math.sqrt

/** What becomes of a folder after an item left it. */
sealed interface FolderTidy {
    /** Nothing is left in it: the folder goes. */
    data object Remove : FolderTidy

    /** One item is left: it takes the folder's place on the home screen, and the folder goes. */
    data class Dissolve(val childId: Long) : FolderTidy

    /** The folder stays; these items get a new place, so that the places run 0, 1, 2… */
    data class Renumber(val places: Map<Long, Int>) : FolderTidy
}

/** An item in a folder, as far as its order matters: its ID and its place, which is its `left`. */
data class FolderChild(val id: Long, val place: Int)

/**
 * The rules of folders, without Android, so that they can be tested: how many items fit, how
 * they are laid out, where a dropped item goes, and what happens when items leave.
 */
object FolderRules {
    const val CAPACITY = 16

    /** Whether a folder with [childCount] items takes one more; an item already inside only moves. */
    fun canTake(childCount: Int, alreadyInside: Boolean) = alreadyInside || childCount < CAPACITY

    /** The columns of an open folder, and of its icon, with [count] items: as square as can be. */
    fun columns(count: Int) = if (count <= 0) 0 else ceil(sqrt(count.toDouble())).toInt()

    fun rows(count: Int) = if (count <= 0) 0 else ceil(count.toDouble() / columns(count)).toInt()

    /** The column and row of the item at [place] in a folder with [count] items. */
    fun cellOf(place: Int, count: Int): Pair<Int, Int> {
        val columns = columns(count).coerceAtLeast(1)
        return place % columns to place / columns
    }

    /**
     * The order of the folder after [itemId] was put at [place], or at the end when [place] is
     * null. [order] is the folder's items in their order now, with or without [itemId].
     */
    fun reorder(order: List<Long>, itemId: Long, place: Int?): List<Long> {
        val others = order.filter { it != itemId }
        val at = (place ?: others.size).coerceIn(0, others.size)
        return others.take(at) + itemId + others.drop(at)
    }

    /** The places that change when the folder gets [order]; items not in [children] are left out. */
    fun placesFor(order: List<Long>, children: List<FolderChild>): Map<Long, Int> {
        val current = children.associate { it.id to it.place }
        return order.withIndex()
            .filter { (place, id) -> id in current && current[id] != place }
            .associate { (place, id) -> id to place }
    }

    /** What to do with a folder whose items are now [children]. */
    fun tidy(children: List<FolderChild>): FolderTidy = when (children.size) {
        0 -> FolderTidy.Remove
        1 -> FolderTidy.Dissolve(children.single().id)
        else -> FolderTidy.Renumber(
            placesFor(children.sortedWith(compareBy({ it.place }, { it.id })).map { it.id }, children)
        )
    }
}
