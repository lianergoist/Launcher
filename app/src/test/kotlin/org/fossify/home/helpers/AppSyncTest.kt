package org.fossify.home.helpers

import org.fossify.home.models.AppLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSyncTest {
    private fun app(packageName: String, activity: String = "Main", title: String = packageName) =
        AppLauncher(null, title, packageName, "$packageName.$activity", 0, 0)

    private val mail = app("org.example.mail")
    private val notes = app("org.example.notes")
    private val maps = app("org.example.maps")
    private val drawer = listOf(mail, notes, maps)

    private fun List<AppLauncher>.ids() = map { it.getLauncherIdentifier() }.sorted()

    @Test
    fun anInstallAddsTheAppToTheDrawer() {
        val camera = app("org.example.camera")
        val changes = AppSync.packagesChanged(drawer, setOf(camera.packageName), listOf(camera))

        assertEquals((drawer + camera).ids(), changes.launchers.ids())
        assertTrue(changes.removedFromDrawer.isEmpty())
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun anUpdateReplacesTheAppAndNeverDeletes() {
        val updatedMail = app(mail.packageName, title = "Mail 2")
        val changes = AppSync.packagesChanged(drawer, setOf(mail.packageName), listOf(updatedMail))

        assertEquals(drawer.ids(), changes.launchers.ids())
        assertEquals("Mail 2", changes.launchers.single { it.packageName == mail.packageName }.title)
        assertTrue(changes.removedFromDrawer.isEmpty())
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun anUpdateCanChangeTheLauncherActivitiesOfAnApp() {
        val current = drawer + app(mail.packageName, "Compose")
        val changes = AppSync.packagesChanged(current, setOf(mail.packageName), listOf(app(mail.packageName, "Inbox")))

        assertEquals(
            listOf("org.example.mail/org.example.mail.Inbox"),
            changes.launchers.filter { it.packageName == mail.packageName }.map { it.getLauncherIdentifier() }
        )
        assertTrue(changes.removedFromDrawer.isEmpty())
    }

    @Test
    fun anUnmountedOrDisabledAppLeavesTheDrawerButKeepsItsHomeScreenItems() {
        val changes = AppSync.packagesChanged(drawer, setOf(maps.packageName), reloaded = emptyList())

        assertEquals(listOf(mail, notes).ids(), changes.launchers.ids())
        assertEquals(setOf(maps.packageName), changes.removedFromDrawer)
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun aRemountedAppComesBack() {
        val withoutMaps = listOf(mail, notes)
        val changes = AppSync.packagesChanged(withoutMaps, setOf(maps.packageName), listOf(maps))

        assertEquals(drawer.ids(), changes.launchers.ids())
    }

    @Test
    fun aRemovedPackageThatIsStillInstalledIsOnlyReloaded() {
        assertNull(AppSync.packageRemoved(drawer, mail.packageName, isInstalled = true))
    }

    @Test
    fun anUninstallDeletesTheAppAndItsHomeScreenItemsOnly() {
        val changes = AppSync.packageRemoved(drawer, mail.packageName, isInstalled = false)!!

        assertEquals(listOf(notes, maps).ids(), changes.launchers.ids())
        assertEquals(setOf(mail.packageName), changes.removedFromDrawer)
        assertEquals(setOf(mail.packageName), changes.homeItemsToDelete)
    }

    @Test
    fun aFullRefreshKeepsTheHomeScreenItemsOfAppsThatAreStillInstalled() {
        val installed = setOf(mail.packageName, notes.packageName, maps.packageName, "org.example.widgetonly")
        val changes = AppSync.fullRefresh(
            previous = drawer,
            // maps is disabled or on an unmounted SD card
            loaded = listOf(mail, notes),
            homePackages = listOf(mail.packageName, maps.packageName, "org.example.widgetonly"),
            isInstalled = { it in installed },
        )

        assertEquals(listOf(mail, notes).ids(), changes.launchers.ids())
        assertEquals(setOf(maps.packageName), changes.removedFromDrawer)
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun aFullRefreshDeletesTheHomeScreenItemsOfAppsUninstalledWhileTheLauncherWasNotRunning() {
        val changes = AppSync.fullRefresh(
            previous = drawer,
            loaded = listOf(mail, notes),
            homePackages = listOf(mail.packageName, maps.packageName, maps.packageName),
            isInstalled = { it != maps.packageName },
        )

        assertEquals(setOf(maps.packageName), changes.removedFromDrawer)
        assertEquals(setOf(maps.packageName), changes.homeItemsToDelete)
    }

    @Test
    fun aFullRefreshAsksOncePerPackageAndNeverForItemsWithoutAPackage() {
        val asked = mutableListOf<String>()
        AppSync.fullRefresh(
            previous = emptyList(),
            loaded = listOf(mail),
            // a folder has an empty package name; the same app can be on the home screen twice
            homePackages = listOf("", mail.packageName, "org.example.gone", "org.example.gone", ""),
            isInstalled = { asked += it; false },
        )

        assertEquals(listOf("org.example.gone"), asked)
    }

    @Test
    fun theFirstFullRefreshDeletesNothing() {
        val changes = AppSync.fullRefresh(
            previous = emptyList(),
            loaded = drawer,
            homePackages = emptyList(),
            isInstalled = { true },
        )

        assertEquals(drawer.ids(), changes.launchers.ids())
        assertTrue(changes.removedFromDrawer.isEmpty())
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }
}
