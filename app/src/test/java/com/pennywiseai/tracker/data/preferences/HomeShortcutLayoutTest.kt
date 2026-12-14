package com.pennywiseai.tracker.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeShortcutLayoutTest {

    @Test
    fun `absent is the default row, empty is the user's empty row`() {
        assertEquals(HomeShortcutLayout.DEFAULT, HomeShortcutLayout.decode(null))
        assertEquals(emptyList<HomeShortcut>(), HomeShortcutLayout.decode(""))
    }

    @Test
    fun `round-trips in order, dropping unknown names and repeats, at most four`() {
        val picked = listOf(HomeShortcut.CALENDAR, HomeShortcut.UNSORTED, HomeShortcut.GOALS)
        assertEquals(picked, HomeShortcutLayout.decode(HomeShortcutLayout.encode(picked)))
        assertEquals(
            listOf(HomeShortcut.BILLS, HomeShortcut.SEARCH),
            HomeShortcutLayout.decode("BILLS, GONE,BILLS,SEARCH")
        )
        assertEquals(
            HomeShortcutLayout.MAX,
            HomeShortcutLayout.decode(HomeShortcut.entries.joinToString(",") { it.name }).size
        )
    }

    @Test
    fun `add goes at the end, and never pushes one out of a full row`() {
        val three = listOf(HomeShortcut.UNSORTED, HomeShortcut.SEARCH, HomeShortcut.BILLS)
        assertEquals(three + HomeShortcut.GOALS, HomeShortcutLayout.add(three, HomeShortcut.GOALS))
        assertEquals(three, HomeShortcutLayout.add(three, HomeShortcut.BILLS))
        val full = HomeShortcutLayout.DEFAULT
        assertEquals(full, HomeShortcutLayout.add(full, HomeShortcut.GOALS))
    }

    @Test
    fun `replace keeps the place, move stops at the ends`() {
        val row = listOf(HomeShortcut.UNSORTED, HomeShortcut.SEARCH, HomeShortcut.BILLS)
        assertEquals(
            listOf(HomeShortcut.UNSORTED, HomeShortcut.GOALS, HomeShortcut.BILLS),
            HomeShortcutLayout.replace(row, HomeShortcut.SEARCH, HomeShortcut.GOALS)
        )
        assertEquals(row, HomeShortcutLayout.replace(row, HomeShortcut.SEARCH, HomeShortcut.BILLS))
        assertEquals(
            listOf(HomeShortcut.SEARCH, HomeShortcut.BILLS, HomeShortcut.UNSORTED),
            HomeShortcutLayout.move(row, HomeShortcut.UNSORTED, 2)
        )
        assertEquals(row, HomeShortcutLayout.move(row, HomeShortcut.UNSORTED, -1))
        assertEquals(row, HomeShortcutLayout.move(row, HomeShortcut.BILLS, 1))
        assertEquals(row, HomeShortcutLayout.move(row, HomeShortcut.GOALS, 1))
    }

    @Test
    fun `an upgrader's saved sections gain the shortcut row right under the hero`() {
        val decoded = HomeSectionLayout.decode("SAFE_TO_SPEND,BUDGETS,!GROUPS,ACTIVITY")
        assertEquals(HomeSection.SHORTCUTS to true, decoded[1])
    }
}
