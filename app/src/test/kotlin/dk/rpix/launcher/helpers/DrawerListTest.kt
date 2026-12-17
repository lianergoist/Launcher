package dk.rpix.launcher.helpers

import dk.rpix.launcher.adapters.DrawerEntry
import dk.rpix.launcher.models.AppLauncher
import dk.rpix.launcher.models.PrivateSpace
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerListTest {
    private fun app(title: String, userSerial: Long = OWN_USER) =
        AppLauncher(null, title, "pkg.$title", "Main", 0, 0, userSerial)

    private val mail = app("Mail")
    private val maps = app("Maps")
    private val privateMail = app("Mail", userSerial = 12)
    private val bank = app("Bank", userSerial = 12)

    private fun entries(space: PrivateSpace?, query: String = "") =
        DrawerList.entries(listOf(mail, maps), space, query) { it }

    @Test
    fun withoutAPrivateSpaceTheDrawerHasOnlyItsApps() {
        assertEquals(listOf(DrawerEntry.App(mail), DrawerEntry.App(maps)), entries(null))
    }

    @Test
    fun anUnlockedPrivateSpaceFollowsTheOtherAppsUnderItsHeader() {
        val space = PrivateSpace(locked = false, apps = listOf(bank, privateMail))
        assertEquals(
            listOf(
                DrawerEntry.App(mail),
                DrawerEntry.App(maps),
                DrawerEntry.PrivateSpaceHeader(locked = false),
                DrawerEntry.App(bank),
                DrawerEntry.App(privateMail),
            ),
            entries(space)
        )
    }

    @Test
    fun aLockedPrivateSpaceShowsOnlyItsHeader() {
        // the apps a locked space may still hold in memory must not show
        val space = PrivateSpace(locked = true, apps = listOf(bank))
        assertEquals(
            listOf(DrawerEntry.App(mail), DrawerEntry.App(maps), DrawerEntry.PrivateSpaceHeader(locked = true)),
            entries(space)
        )
    }

    @Test
    fun aSearchFindsNothingOfALockedPrivateSpace() {
        val space = PrivateSpace(locked = true, apps = listOf(bank, privateMail))
        assertEquals(listOf<DrawerEntry>(), entries(space, query = "Bank"))
        assertEquals(listOf<DrawerEntry>(DrawerEntry.App(mail)), entries(space, query = "Mail"))
    }

    @Test
    fun aSearchShowsTheHeaderOnlyAboveMatchingPrivateApps() {
        val space = PrivateSpace(locked = false, apps = listOf(bank, privateMail))
        assertEquals(
            listOf(DrawerEntry.App(mail), DrawerEntry.PrivateSpaceHeader(locked = false), DrawerEntry.App(privateMail)),
            entries(space, query = "mail")
        )
        assertEquals(listOf<DrawerEntry>(DrawerEntry.App(maps)), entries(space, query = "maps"))
    }
}
