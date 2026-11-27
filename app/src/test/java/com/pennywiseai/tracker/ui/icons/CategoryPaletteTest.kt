package com.pennywiseai.tracker.ui.icons

import androidx.compose.ui.graphics.Color
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CategoryPaletteTest {

    @Test
    fun hueIsStableForTheSameName() {
        assertEquals(CategoryPalette.hueIndex("Kirana"), CategoryPalette.hueIndex("Kirana"))
        assertEquals(CategoryPalette.hueIndex("Kirana"), CategoryPalette.hueIndex("  kirana "))
        // Pinned, so a change to the hash (which would recolour everyone's categories) is noticed.
        assertEquals(Math.floorMod(CategoryPalette.stableHash("kirana"), 14), CategoryPalette.hueIndex("Kirana"))
        assertEquals(0x811C9DC5.toInt(), CategoryPalette.stableHash(""))
    }

    @Test
    fun namesSpreadOverTheHues() {
        val names = listOf("Rent", "Kirana", "Petrol", "Chai", "Salary", "EMI", "Gym", "Pets", "Gifts", "Kids", "Movies", "Books")
        val used = names.map(CategoryPalette::hueIndex).toSet()
        assertTrue(used.size >= 6, "12 names landed on only ${used.size} hues")
    }

    @Test
    fun assignGivesSiblingsDistinctHuesUntilThePaletteIsUsedUp() {
        val names = (1..14).map { "Imported $it" }
        val hues = CategoryPalette.assign(names)
        assertEquals(14, hues.values.toSet().size)
        // Order-independent.
        assertEquals(hues, CategoryPalette.assign(names.reversed()))
        // The 15th wraps to a new round instead of failing.
        assertEquals(15, CategoryPalette.assign(names + "Imported 15").size)
    }

    @Test
    fun legacyDefaultAndBlankAreUnchosen() {
        assertTrue(CategoryPalette.isUnchosen("#4CAF50"))
        assertTrue(CategoryPalette.isUnchosen("#4caf50"))
        assertTrue(CategoryPalette.isUnchosen(""))
        assertTrue(CategoryPalette.isUnchosen(null))
        assertTrue(CategoryPalette.isUnchosen("not a colour"))
        assertFalse(CategoryPalette.isUnchosen("#E53935"))
    }

    @Test
    fun hexRoundTrips() {
        assertEquals(Color(0xFFC62828), CategoryPalette.parseHex("#C62828"))
        assertEquals("#C62828", CategoryPalette.toHex(Color(0xFFC62828)))
        assertEquals(CategoryPalette.toHex(CategoryPalette.hues[CategoryPalette.hueIndex("Gym")].light), CategoryPalette.defaultHexFor("Gym"))
    }

    @Test
    fun colorForGivesImportedDefaultGreenCategoriesDistinctThemeAwareColours() {
        try {
            listOf("Kirana", "Petrol", "Chai").forEach {
                CategoryMapping.userStyles[it] = CategoryMapping.UserStyle("#4CAF50", null)
            }
            val light = listOf("Kirana", "Petrol", "Chai").map { CategoryMapping.colorFor(it, "#4CAF50") }
            assertEquals(3, light.toSet().size, "auto colours should differ: $light")
            assertTrue(light.none { it == Color(0xFF4CAF50) })
            val dark = CategoryMapping.colorFor("Kirana", "#4CAF50", dark = true)
            assertNotEquals(light[0], dark)
            assertTrue(CategoryPalette.hues.any { it.light == light[0] && it.dark == dark })

            // A real choice is kept.
            CategoryMapping.userStyles["Gym"] = CategoryMapping.UserStyle("#E53935", null)
            assertEquals(Color(0xFFE53935), CategoryMapping.colorFor("Gym", "#E53935"))

            // The editor's default skips a hue another category already wears.
            val taken = CategoryMapping.defaultColorHexFor("Kirana")
            CategoryMapping.userStyles["Other"] = CategoryMapping.UserStyle(taken, null)
            assertNotEquals(taken, CategoryMapping.defaultColorHexFor("Kirana"))
        } finally {
            CategoryMapping.userStyles.clear()
        }
    }
}
