package dk.rpix.launcher.helpers

import android.content.Context
import android.os.Handler
import android.os.Looper
import dk.rpix.launcher.extensions.homeScreenGridItemsDB
import dk.rpix.launcher.interfaces.HomeScreenGridItemsDao
import dk.rpix.launcher.models.HomeScreenGridItem
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * The one way to the home screen items in the database: every read and write runs on a single
 * background thread, in the order it was asked for.
 *
 * Before, each write started a thread of its own, so the writes of one drop (move the item,
 * shift the folder, delete the empty page) could reach the database in any order, and the grid's
 * item list was changed on those threads while the UI thread drew it. Callers now change their
 * in-memory items on the UI thread and hand the database work to this queue; results come back
 * on the UI thread.
 *
 * Step 3.1 of the plan. The immutable snapshot that replaces the grid's mutable list comes next.
 */
class HomeRepository(
    private val dao: HomeScreenGridItemsDao,
    private val worker: Executor,
    private val mainThread: Executor,
) {
    /** Runs [block] on the database thread, after everything asked for before it. */
    fun write(block: HomeScreenGridItemsDao.() -> Unit) {
        worker.execute { dao.block() }
    }

    /** Runs [block] on the database thread, then hands its result to [onResult] on the UI thread. */
    fun <T> read(block: HomeScreenGridItemsDao.() -> T, onResult: (T) -> Unit) {
        worker.execute {
            val result = dao.block()
            mainThread.execute { onResult(result) }
        }
    }

    /**
     * Stores the position of [item] as it is now. The values are read at the call, not when the
     * write runs, so a later change of the item cannot leak into this write.
     */
    fun updatePosition(
        item: HomeScreenGridItem,
        page: Int = item.page,
        docked: Boolean = item.docked,
        parentId: Long? = item.parentId,
    ) {
        val id = item.id ?: return
        val left = item.left
        val top = item.top
        val right = item.right
        val bottom = item.bottom
        write { updateItemPosition(left, top, right, bottom, page, docked, parentId, id) }
    }

    /** Inserts [item] and gives it its new ID, then calls [onInserted] on the UI thread. */
    fun insert(item: HomeScreenGridItem, onInserted: (HomeScreenGridItem) -> Unit) {
        read({ insert(item) }) { newId ->
            item.id = newId
            onInserted(item)
        }
    }

    companion object {
        @Volatile
        private var instance: HomeRepository? = null

        fun getInstance(context: Context): HomeRepository =
            instance ?: synchronized(this) {
                instance ?: HomeRepository(
                    dao = context.applicationContext.homeScreenGridItemsDB,
                    worker = Executors.newSingleThreadExecutor { Thread(it, "home-repository") },
                    mainThread = Handler(Looper.getMainLooper()).let { handler -> Executor { handler.post(it) } },
                ).also { instance = it }
            }
    }
}

val Context.homeRepository: HomeRepository
    get() = HomeRepository.getInstance(this)
