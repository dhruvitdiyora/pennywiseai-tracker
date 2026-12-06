package com.pennywiseai.tracker.presentation.analytics

import com.pennywiseai.tracker.presentation.common.TimePeriod
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.components.PointSpan
import java.math.BigDecimal
import java.time.LocalDate

/**
 * A picked stretch of the Analytics trend (upstream #1617 on our trend card): one day, a
 * month or year bar, or the days one smoothed line point averages. Every chart mode
 * selects the same way, so the readout and its "See transactions" read the same.
 */
internal data class TrendSelection(val start: LocalDate, val end: LocalDate) {
    /** Saved with [scope], the figures it was picked in, so another period or filter drops it. */
    fun encode(scope: String): String = "$scope|$start|$end"

    companion object {
        fun decode(saved: String?, scope: String): TrendSelection? {
            if (saved == null) return null
            val parts = saved.split('|')
            if (parts.size < 3) return null
            if (parts.dropLast(2).joinToString("|") != scope) return null
            return runCatching {
                TrendSelection(LocalDate.parse(parts[parts.size - 2]), LocalDate.parse(parts.last()))
            }.getOrNull()
        }
    }
}

/** What each trend point stands for: daily spend, or monthly or yearly totals. */
internal fun trendSpan(points: List<BalancePoint>): PointSpan = when {
    points.size > 1 && points.all { it.timestamp.dayOfYear == 1 } -> PointSpan.YEAR
    points.size > 1 && points.all { it.timestamp.dayOfMonth == 1 } -> PointSpan.MONTH
    else -> PointSpan.DAY
}

/** The days a bucket starting on [bucket] covers at [granularity], cut to the trend's [span]. */
internal fun trendBucketDays(
    bucket: LocalDate,
    granularity: BarGranularity,
    span: ClosedRange<LocalDate>
): Pair<LocalDate, LocalDate> {
    val last = when (granularity) {
        BarGranularity.DAY -> bucket
        BarGranularity.MONTH -> bucket.plusMonths(1).minusDays(1)
        BarGranularity.YEAR -> bucket.plusYears(1).minusDays(1)
    }
    return maxOf(bucket, span.start) to minOf(last, span.endInclusive)
}

internal fun PointSpan.granularity(): BarGranularity = when (this) {
    PointSpan.DAY -> BarGranularity.DAY
    PointSpan.MONTH -> BarGranularity.MONTH
    PointSpan.YEAR -> BarGranularity.YEAR
}

/** The trend's first and last day, as plotted. */
internal fun trendDays(points: List<BalancePoint>, span: PointSpan): ClosedRange<LocalDate> {
    val first = points.minOf { it.timestamp.toLocalDate() }
    val lastStart = points.maxOf { it.timestamp.toLocalDate() }
    val last = trendBucketDays(lastStart, span.granularity(), lastStart..LocalDate.MAX).second
    return first..last
}

/** What the trend counted on [selection]'s days: the sum of its points there, in its one currency. */
internal fun trendTotal(points: List<BalancePoint>, selection: TrendSelection, span: PointSpan): BigDecimal =
    points.filter { point ->
        val (from, to) = trendBucketDays(point.timestamp.toLocalDate(), span.granularity(), LocalDate.MIN..LocalDate.MAX)
        !to.isBefore(selection.start) && !from.isAfter(selection.end)
    }.fold(BigDecimal.ZERO) { sum, point -> sum + point.balance }

/** A drill-down into [selection]'s days, whatever period Analytics shows. */
internal fun daysDrillDown(selection: TrendSelection) = TransactionsDrillDown(
    period = TimePeriod.CUSTOM.name,
    startDateEpochDay = selection.start.toEpochDay(),
    endDateEpochDay = selection.end.toEpochDay()
)
