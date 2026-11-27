package com.pennywiseai.tracker.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Identity hues (IdentityAvatar, name-hashed colours) are marks: each tone clears 3:1 on
 * the cards and pages of its own theme, and a name always maps to the same hue.
 */
class IdentityColorsTest {

    private val lightSurfaces = listOf(Color.White, Color(0xFFE2E2E9))
    private val darkSurfaces = listOf(Color(0xFF1E1F25), Color(0xFF111318))

    @Test
    fun everyTone_clearsTheMarkFloor_inItsTheme() {
        val failures = (0 until identityPaletteSize).flatMap { i ->
            lightSurfaces.mapNotNull { bg ->
                val r = contrastRatio(identityColorAt(i, dark = false), bg)
                if (r < 3f) "light #$i on $bg = $r" else null
            } + darkSurfaces.mapNotNull { bg ->
                val r = contrastRatio(identityColorAt(i, dark = true), bg)
                if (r < 3f) "dark #$i on $bg = $r" else null
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun aName_alwaysGetsTheSameHue_ignoringCaseAndSpaces() {
        assertEquals(identityColor("Alpha", dark = false), identityColor("  alpha ", dark = false))
        assertEquals(identityColor("Alpha", dark = true), identityColor("ALPHA", dark = true))
    }

    @Test
    fun names_spreadAcrossThePalette() {
        val names = listOf("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel", "India", "Juliet")
        val hues = names.map { identityColor(it, dark = false) }.toSet()
        assertTrue("only ${hues.size} hues for ${names.size} names", hues.size >= 5)
    }
}
