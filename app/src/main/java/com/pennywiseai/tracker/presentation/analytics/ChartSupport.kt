package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.theme.GRAPHIC_CONTRAST
import com.pennywiseai.tracker.ui.theme.readableOn
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.DateRangeUtils
import java.time.LocalDate
import kotlin.math.roundToInt

// Upstream's helpers from its period bar chart, which this fork keeps in its own form.
// Insights' income-and-spending chart (#1733) uses them.

/**
 * Where a scroll at [value] over a [viewport] wide must go to show the slot at
 * [slotStart] (from the row's start edge) [slotWidth] wide in full, or null when it does.
 */
internal fun scrollToShow(value: Int, viewport: Float, slotStart: Float, slotWidth: Float): Int? = when {
    slotStart < value -> slotStart.roundToInt()
    slotStart + slotWidth > value + viewport -> (slotStart + slotWidth - viewport).roundToInt()
    else -> null
}

/**
 * A selected period's readout label: its days in full, "1 Oct – 31 Oct", with the year
 * when they aren't this year's.
 */
@Composable
internal fun periodDaysLabel(start: LocalDate, end: LocalDate): String {
    val year = LocalDate.now().year
    val formatter = if (start.year == year && end.year == year) AppDates.dayMonthFormatter() else AppDates.dateFormatter()
    return DateRangeUtils.formatDateRange(start, end, formatter)
}

/**
 * The stub of a period with rows that net to nothing: it can be selected, so it must show
 * (3:1 on [cards]) where an empty one is only a hint. A neutral mark, not an accent: no spend.
 */
internal fun zeroBarColor(outline: Color, cards: List<Color>): Color = outline.readableOn(cards, GRAPHIC_CONTRAST)
