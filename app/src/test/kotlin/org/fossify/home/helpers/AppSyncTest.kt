package org.fossify.home.helpers

import org.fossify.home.models.AppLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSyncTest {
    private fun app(
        packageName: String,
        activity: String = "Main",
        title: String = packageName,
        userSerial: Long = OWN_USER,
    ) =
        AppLauncher(null, title, packageName, "$packageName.$activity", 0, 0, userSerial)

    private val mail = app("org.example.mail")
    private val notes = app("org.example.notes")
    private val maps = app("org.example.maps")
    private val drawer = listOf(mail, notes, maps)

    private fun List<AppLauncher>.ids() = map { it.getLauncherIdentifier() }.sorted()

    @Test
    fun anInstallAddsTheAppToTheDrawer() {
        val camera = app("org.example.camera")
        val changes = AppSync.packagesChanged(drawer, setOf(camera.packageUser), listOf(camera))

        assertEquals((drawer + camera).ids(), changes.launchers.ids())
        assertTrue(changes.removedFromDrawer.isEmpty())
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun anUpdateReplacesTheAppAndNeverDeletes() {
        val updatedMail = app(mail.packageName, title = "Mail 2")
        val changes = AppSync.packagesChanged(drawer, setOf(mail.packageUser), listOf(updatedMail))

        assertEquals(drawer.ids(), changes.launchers.ids())
        assertEquals("Mail 2", changes.launchers.single { it.packageName == mail.packageName }.title)
        assertTrue(changes.removedFromDrawer.isEmpty())
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun anUpdateCanChangeTheLauncherActivitiesOfAnApp() {
        val current = drawer + app(mail.packageName, "Compose")
        val changes = AppSync.packagesChanged(current, setOf(mail.packageUser), listOf(app(mail.packageName, "Inbox")))

        assertEquals(
            listOf("org.example.mail/org.example.mail.Inbox"),
            changes.launchers.filter { it.packageName == mail.packageName }.map { it.getLauncherIdentifier() }
        )
        assertTrue(changes.removedFromDrawer.isEmpty())
    }

    @Test
    fun anUnmountedOrDisabledAppLeavesTheDrawerButKeepsItsHomeScreenItems() {
        val changes = AppSync.packagesChanged(drawer, setOf(maps.packageUser), reloaded = emptyList())

        assertEquals(listOf(mail, notes).ids(), changes.launchers.ids())
        assertEquals(setOf(maps.packageUser), changes.removedFromDrawer)
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun aRemountedAppComesBack() {
        val withoutMaps = listOf(mail, notes)
        val changes = AppSync.packagesChanged(withoutMaps, setOf(maps.packageUser), listOf(maps))

        assertEquals(drawer.ids(), changes.launchers.ids())
    }

    @Test
    fun aRemovedPackageThatIsStillInstalledIsOnlyReloaded() {
        assertNull(AppSync.packageRemoved(drawer, mail.packageUser, isInstalled = true))
    }

    @Test
    fun anUninstallDeletesTheAppAndItsHomeScreenItemsOnly() {
        val changes = AppSync.packageRemoved(drawer, mail.packageUser, isInstalled = false)!!

        assertEquals(listOf(notes, maps).ids(), changes.launchers.ids())
        assertEquals(setOf(mail.packageUser), changes.removedFromDrawer)
        assertEquals(setOf(mail.packageUser), changes.homeItemsToDelete)
    }

    @Test
    fun aFullRefreshKeepsTheHomeScreenItemsOfAppsThatAreStillInstalled() {
        val installed =
            setOf(mail.packageUser, notes.packageUser, maps.packageUser, PackageUser("org.example.widgetonly"))
        val changes = AppSync.fullRefresh(
            previous = drawer,
            // maps is disabled or on an unmounted SD card
            loaded = listOf(mail, notes),
            homePackages = listOf(mail.packageUser, maps.packageUser, PackageUser("org.example.widgetonly")),
            isInstalled = { it in installed },
        )

        assertEquals(listOf(mail, notes).ids(), changes.launchers.ids())
        assertEquals(setOf(maps.packageUser), changes.removedFromDrawer)
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun aFullRefreshDeletesTheHomeScreenItemsOfAppsUninstalledWhileTheLauncherWasNotRunning() {
        val changes = AppSync.fullRefresh(
            previous = drawer,
            loaded = listOf(mail, notes),
            homePackages = listOf(mail.packageUser, maps.packageUser, maps.packageUser),
            isInstalled = { it != maps.packageUser },
        )

        assertEquals(setOf(maps.packageUser), changes.removedFromDrawer)
        assertEquals(setOf(maps.packageUser), changes.homeItemsToDelete)
    }

    @Test
    fun aFullRefreshAsksOncePerPackageAndNeverForItemsWithoutAPackage() {
        val asked = mutableListOf<PackageUser>()
        val gone = PackageUser("org.example.gone")
        AppSync.fullRefresh(
            previous = emptyList(),
            loaded = listOf(mail),
            // a folder has an empty package name; the same app can be on the home screen twice
            homePackages = listOf(PackageUser(""), mail.packageUser, gone, gone, PackageUser("")),
            isInstalled = { asked += it; false },
        )

        assertEquals(listOf(gone), asked)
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

    private val workSerial = 12L
    private val workMail = app("org.example.mail", userSerial = workSerial)

    @Test
    fun theSameAppInAWorkProfileIsAnotherApp() {
        assertNotEquals(mail.getLauncherIdentifier(), workMail.getLauncherIdentifier())
        assertNotEquals(mail, workMail)
        assertEquals("org.example.mail/org.example.mail.Main@12", workMail.getLauncherIdentifier())
    }

    @Test
    fun anUninstallFromTheWorkProfileLeavesThePersonalAppAlone() {
        val changes = AppSync.packageRemoved(drawer + workMail, workMail.packageUser, isInstalled = false)!!

        assertEquals(drawer.ids(), changes.launchers.ids())
        assertEquals(setOf(PackageUser("org.example.mail", workSerial)), changes.homeItemsToDelete)
    }

    @Test
    fun anUpdateInTheWorkProfileReloadsOnlyTheWorkApp() {
        val changes = AppSync.packagesChanged(drawer + workMail, setOf(workMail.packageUser), reloaded = emptyList())

        assertEquals(drawer.ids(), changes.launchers.ids())
        assertEquals(setOf(workMail.packageUser), changes.removedFromDrawer)
        assertTrue(changes.homeItemsToDelete.isEmpty())
    }

    @Test
    fun aRemovedWorkProfileDeletesOnlyItsOwnHomeScreenItems() {
        val changes = AppSync.fullRefresh(
            previous = drawer + workMail,
            loaded = drawer,
            homePackages = listOf(mail.packageUser, workMail.packageUser),
            // the profile is gone, so nothing is installed in it any more
            isInstalled = { it.userSerial == OWN_USER },
        )

        assertEquals(setOf(workMail.packageUser), changes.removedFromDrawer)
        assertEquals(setOf(workMail.packageUser), changes.homeItemsToDelete)
    }
}
