package dk.rpix.launcher.helpers

/**
 * The timing of folders under a dragged item: a closed folder opens when the item is held
 * over it for [openAfterMs], and the open folder closes when the item is held outside it for
 * [closeAfterMs]. Times are in milliseconds from any fixed point.
 */
class FolderHover(
    private val openAfterMs: Long = 500L,
    private val closeAfterMs: Long = 300L,
) {
    private var folderId: Long? = null
    private var overFolderSince: Long? = null
    private var outsideOpenFolderSince: Long? = null

    /** The item is over the closed folder [id], or over none; true when it should open now. */
    fun overFolder(id: Long?, now: Long): Boolean {
        if (id == null || id != folderId) {
            folderId = id
            overFolderSince = if (id == null) null else now
            return false
        }
        val since = overFolderSince ?: now.also { overFolderSince = it }
        if (now - since > openAfterMs) {
            // a refused or closed folder takes a new hold to try again
            overFolderSince = null
            folderId = null
            return true
        }
        return false
    }

    /** The item is inside the open folder or not; true when the folder should close now. */
    fun openFolder(inside: Boolean, now: Long): Boolean {
        if (inside) {
            outsideOpenFolderSince = null
            return false
        }
        val since = outsideOpenFolderSince ?: now.also { outsideOpenFolderSince = it }
        if (now - since > closeAfterMs) {
            outsideOpenFolderSince = null
            return true
        }
        return false
    }

    fun reset() {
        folderId = null
        overFolderSince = null
        outsideOpenFolderSince = null
    }
}
