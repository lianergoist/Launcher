package dk.rpix.launcher.helpers

import dk.rpix.launcher.interfaces.HomeScreenGridItemsDao
import dk.rpix.launcher.models.HomeScreenGridItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

class HomeRepositoryTest {
    /** Records each DAO call as "name(arg, arg)"; an insert returns ID 42, a query an empty list. */
    private val calls = mutableListOf<String>()
    private val dao = Proxy.newProxyInstance(
        HomeScreenGridItemsDao::class.java.classLoader,
        arrayOf(HomeScreenGridItemsDao::class.java)
    ) { _, method, args ->
        calls += "${method.name}(${args.orEmpty().joinToString { if (it is HomeScreenGridItem) "item" else "$it" }})"
        when (method.returnType) {
            java.lang.Long.TYPE -> 42L
            Integer.TYPE -> 1
            List::class.java -> emptyList<HomeScreenGridItem>()
            else -> null
        }
    } as HomeScreenGridItemsDao

    /** The database thread and the UI thread, run by hand so the test decides when. */
    private class Queue : Executor {
        val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) {
            tasks.addLast(command)
        }

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    private val worker = Queue()
    private val mainThread = Queue()
    private val repository = HomeRepository(dao, worker, mainThread)

    private fun item(id: Long?) = HomeScreenGridItem(
        id = id, left = 1, top = 2, right = 1, bottom = 2, page = 0, packageName = "org.example.mail",
        activityName = "", title = "Mail", type = ITEM_TYPE_ICON, className = "", widgetId = -1, shortcutId = ""
    )

    @Test
    fun writesReachTheDatabaseInTheOrderTheyWereAskedFor() {
        repository.updatePosition(item(7))
        repository.write { shiftFolderItems(3, 1, -1, 7) }
        repository.write { shiftPage(2, -1) }
        assertEquals(emptyList<String>(), calls)

        worker.runAll()

        assertEquals(
            listOf(
                "updateItemPosition(1, 2, 1, 2, 0, false, null, 7)",
                "shiftFolderItems(3, 1, -1, 7)",
                "shiftPage(2, -1)",
            ),
            calls
        )
    }

    @Test
    fun aPositionIsStoredAsItWasAtTheCall() {
        val item = item(7)
        repository.updatePosition(item)
        // the UI thread goes on changing the item before the write has run
        item.left = 5
        item.page = 3
        worker.runAll()

        assertEquals(listOf("updateItemPosition(1, 2, 1, 2, 0, false, null, 7)"), calls)
    }

    @Test
    fun anItemWithoutAnIdIsNotUpdated() {
        repository.updatePosition(item(null))
        worker.runAll()

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aReadRunsAfterTheWritesBeforeItAndAnswersOnTheUiThread() {
        var answer: List<HomeScreenGridItem>? = null
        repository.write { deleteById(7) }
        repository.read({ getAllItems() }) { answer = it }

        worker.runAll()
        assertEquals(listOf("deleteById(7)", "getAllItems()"), calls)
        assertEquals("the answer waits for the UI thread", null, answer)

        mainThread.runAll()
        assertEquals(emptyList<HomeScreenGridItem>(), answer)
    }

    @Test
    fun anInsertGivesTheItemItsIdOnTheUiThread() {
        val item = item(null)
        var inserted: HomeScreenGridItem? = null
        repository.insert(item) { inserted = it }

        worker.runAll()
        assertEquals(null, item.id)
        mainThread.runAll()

        assertEquals(42L, item.id)
        assertEquals(item, inserted)
    }
}
