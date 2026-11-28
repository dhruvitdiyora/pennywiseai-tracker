package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DistinctSliceColorsTest {

    @Test
    fun `colours already apart are kept as they are`() {
        val colors = listOf(Color(0xFF2E7D32), Color(0xFFC62828), Color(0xFF1565C0))
        assertEquals(colors, distinctSliceColors(colors))
    }

    @Test
    fun `a near-identical green after a larger green slice is turned apart`() {
        val first = Color(0xFF2E7D32)
        val second = Color(0xFF388E3C)
        val result = distinctSliceColors(listOf(first, second))

        // The larger slice keeps its colour; the second no longer matches it.
        assertEquals(first, result[0])
        assertNotEquals(second, result[1])
    }

    @Test
    fun `greys are left alone`() {
        val colors = listOf(Color(0xFF757575), Color(0xFF7A7A7A))
        assertEquals(colors, distinctSliceColors(colors))
    }
}
