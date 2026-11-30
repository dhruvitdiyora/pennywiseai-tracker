package com.pennywiseai.tracker.presentation.insights

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** #413: a runway reads as plain years and months, never "85.6 months". */
class RunwaySpanTest {
    private fun span(months: String) = runwaySpan(BigDecimal(months))

    @Test
    fun longRunwaysAreWholeYears() {
        assertEquals(RunwaySpan(years = 7, months = 0, approximate = true), span("85.6"))
        assertEquals(RunwaySpan(years = 3, months = 0, approximate = false), span("36"))
    }

    @Test
    fun aYearOrTwoKeepsTheMonths() {
        assertEquals(RunwaySpan(years = 1, months = 4, approximate = true), span("15.8"))
        assertEquals(RunwaySpan(years = 1, months = 0, approximate = false), span("12"))
    }

    @Test
    fun underAYearIsWholeMonths() {
        assertEquals(RunwaySpan(years = 0, months = 3, approximate = true), span("2.6"))
        assertEquals(RunwaySpan(years = 0, months = 5, approximate = false), span("5"))
    }
}
