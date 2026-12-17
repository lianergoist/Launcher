package org.fossify.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackFilterTest {
    private fun IconPackFilter.tag(name: String, vararg attributes: Pair<String, String>) =
        addTag(name) { key -> attributes.firstOrNull { it.first == key }?.second }

    @Test
    fun anItemMapsAComponentToADrawable() {
        val filter = IconPackFilter()
        filter.tag(
            "item",
            "component" to "ComponentInfo{com.android.dialer/com.android.dialer.main.Main}",
            "drawable" to "phone"
        )

        assertEquals("phone", filter.drawableFor("com.android.dialer", "com.android.dialer.main.Main"))
        assertNull(filter.drawableFor("com.android.dialer", "com.android.dialer.Other"))
        assertEquals(1, filter.size)
    }

    @Test
    fun aRelativeClassNameIsMadeWhole() {
        assertEquals("org.app/org.app.Main", IconPackFilter.parseComponent("ComponentInfo{org.app/.Main}"))
        assertEquals("org.app/org.app.Main", IconPackFilter.parseComponent(" ComponentInfo{ org.app / org.app.Main } "))
    }

    @Test
    fun whatIsNotAComponentIsIgnored() {
        listOf(":CALENDAR", "ComponentInfo{}", "ComponentInfo{org.app/}", "ComponentInfo{/Main}", "").forEach {
            assertNull(it, IconPackFilter.parseComponent(it))
        }
        val filter = IconPackFilter()
        filter.tag("item", "component" to ":CALENDAR", "drawable" to "calendar")
        filter.tag("item", "component" to "ComponentInfo{a/b.C}")
        assertEquals(0, filter.size)
    }

    @Test
    fun theFirstItemForAComponentWins() {
        val filter = IconPackFilter()
        filter.tag("item", "component" to "ComponentInfo{a/a.Main}", "drawable" to "first")
        filter.tag("item", "component" to "ComponentInfo{a/a.Main}", "drawable" to "second")
        assertEquals("first", filter.drawableFor("a", "a.Main"))
    }

    @Test
    fun aPackWithoutBackgroundsLeavesOtherAppsAlone() {
        val filter = IconPackFilter()
        filter.tag("item", "component" to "ComponentInfo{a/a.Main}", "drawable" to "a")
        assertFalse(filter.themesOthers)
        assertNull(filter.backFor("b", "b.Main"))
    }

    @Test
    fun backgroundsMaskFrontAndScaleAreRead() {
        val filter = IconPackFilter()
        filter.tag("iconback", "img1" to "back1", "img2" to "back2", "img3" to "")
        filter.tag("iconmask", "img1" to "mask")
        filter.tag("iconupon", "img1" to "front")
        filter.tag("scale", "factor" to "0.8")

        assertTrue(filter.themesOthers)
        assertEquals(listOf("back1", "back2"), filter.backs)
        assertEquals("mask", filter.mask)
        assertEquals("front", filter.front)
        assertEquals(0.8f, filter.scale, 0.0001f)
    }

    @Test
    fun anAppAlwaysGetsTheSameBackground() {
        val filter = IconPackFilter()
        filter.tag("iconback", "img1" to "back1", "img2" to "back2", "img3" to "back3")
        val first = filter.backFor("org.app", "org.app.Main")
        repeat(5) { assertEquals(first, filter.backFor("org.app", "org.app.Main")) }
        val used = (1..50).mapNotNull { filter.backFor("org.app$it", "Main") }.toSet()
        assertTrue("$used", used.size > 1)
    }

    @Test
    fun aScaleOutOfRangeIsIgnored() {
        val filter = IconPackFilter()
        listOf("0", "-1", "3", "big").forEach { filter.tag("scale", "factor" to it) }
        assertEquals(1f, filter.scale, 0f)
    }
}
