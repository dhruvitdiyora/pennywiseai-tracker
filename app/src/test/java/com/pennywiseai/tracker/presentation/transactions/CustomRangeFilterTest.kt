package com.pennywiseai.tracker.presentation.transactions

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.utils.DateRangeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** A drill-down's date range (an Analytics bar's month) shows as a removable chip. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CustomRangeFilterTest {
    @Test
    fun `a custom range is a removable chip naming its dates`() {
        var removed = false
        val november = LocalDate.of(2026, 11, 1) to LocalDate.of(2026, 11, 30)
        val chip = customRangeFilter(
            november,
            kind = "Custom range",
            onRemove = { removed = true }
        )
        assertNotNull(chip)
        assertEquals("range", chip!!.key)
        assertEquals("Custom range", chip.kind)
        assertEquals(DateRangeUtils.formatDateRange(november), chip.label)
        assertTrue(chip.label.contains("–"))
        chip.onRemove()
        assertEquals(true, removed)
    }

    @Test
    fun `no range, no chip`() {
        assertNull(customRangeFilter(null, kind = "Custom range", onRemove = {}))
    }
}
