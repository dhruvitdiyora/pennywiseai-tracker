package com.pennywiseai.tracker.ui.components

import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.animations.rememberAnimationsEnabled
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import ir.ehsannarmani.compose_charts.LineChart
import ir.ehsannarmani.compose_charts.models.AnimationMode
import ir.ehsannarmani.compose_charts.models.DividerProperties
import ir.ehsannarmani.compose_charts.models.DotProperties
import ir.ehsannarmani.compose_charts.models.DrawStyle
import ir.ehsannarmani.compose_charts.models.GridProperties
import ir.ehsannarmani.compose_charts.models.HorizontalIndicatorProperties
import ir.ehsannarmani.compose_charts.models.LabelHelperProperties
import ir.ehsannarmani.compose_charts.models.LabelProperties
import ir.ehsannarmani.compose_charts.models.Line
import ir.ehsannarmani.compose_charts.models.LineProperties
import ir.ehsannarmani.compose_charts.models.PopupProperties
import ir.ehsannarmani.compose_charts.models.StrokeStyle
import ir.ehsannarmani.compose_charts.models.ZeroLineProperties
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

data class BalancePoint(
    val timestamp: LocalDateTime,
    val balance: BigDecimal,
    val currency: String = "INR"
)

/** What one plotted point stands for: a day's figure, or a month's or a year's total. */
enum class PointSpan { DAY, MONTH, YEAR }

/** [history] as it is plotted: sorted by time and thinned by [smoothBalanceData]. */
@Composable
internal fun rememberBalanceBuckets(history: List<BalancePoint>): List<BalanceBucket> =
    remember(history) { smoothBalanceData(history.sortedBy { it.timestamp }) }

/**
 * A balance (or a period total) over time, read point by point: see [ScrubLineChart]. The caller
 * owns the selection, an index into [buckets] (from [rememberBalanceBuckets]), and reads it out.
 *
 * @param span what each point is, for its axis label; balances are always [PointSpan.DAY].
 * @param label names the series in the chart's TalkBack summary.
 */
@Composable
internal fun BalanceScrubChart(
    buckets: List<BalanceBucket>,
    primaryCurrency: String,
    selectedIndex: Int?,
    onSelect: ((Int?) -> Unit)?,
    modifier: Modifier = Modifier,
    span: PointSpan = PointSpan.DAY,
    label: String = stringResource(R.string.balance_chart_label),
    height: Dp = Dimensions.Component.balanceChartHeight,
    /** Fit the axis to the balances, so small moves on a large balance show; spending starts at zero. */
    fitToData: Boolean = false
) {
    if (buckets.isEmpty()) return
    val points = remember(buckets) { buckets.map { it.point } }
    val values = remember(points) { points.map { it.balance.toDouble() } }
    // The balances' own currency, as the readout shows it; the caller's only when they mix.
    val axisCurrency = remember(points, primaryCurrency) {
        points.map { it.currency }.distinct().singleOrNull() ?: primaryCurrency
    }
    val dateStyle = AppDates.dateFormatStyle
    val xLabels = remember(points, span, dateStyle) {
        val spansMultipleYears = points.first().timestamp.year != points.last().timestamp.year
        val format = when (span) {
            PointSpan.YEAR -> AppDates.pattern("yyyy")
            PointSpan.MONTH -> AppDates.pattern(if (spansMultipleYears) "MMM yy" else "MMM")
            PointSpan.DAY -> AppDates.pattern("dd MMM")
        }
        points.map { it.timestamp.format(format) }
    }
    val summary = balanceChartSummary(label, buckets, span)
    val yLabel = remember(values, axisCurrency) { CurrencyFormatter.chartFormatter(axisCurrency, values) }
    ScrubLineChart(
        values = values,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        // Our one compact unit per chart; a balance below zero reads negative.
        yLabel = yLabel,
        xLabel = { xLabels[it] },
        contentDescription = summary,
        modifier = modifier,
        height = height,
        fitToData = fitToData
    )
}

/** "Balance Trend, 1 Nov 2026 to 30 Nov 2026. Highest …, lowest …", each amount in its own currency. */
@Composable
private fun balanceChartSummary(label: String, buckets: List<BalanceBucket>, span: PointSpan): String {
    val high = buckets.maxBy { it.point.balance }.point
    val low = buckets.minBy { it.point.balance }.point
    val dates = AppDates.dateFormatter()
    return stringResource(
        R.string.line_chart_summary,
        label,
        span.readoutDate(buckets.first().from.toLocalDate()) { it.format(dates) },
        span.readoutDate(buckets.last().to.toLocalDate()) { it.format(dates) },
        CurrencyFormatter.formatCurrency(high.balance, high.currency),
        CurrencyFormatter.formatCurrency(low.balance, low.currency)
    )
}

/**
 * A selected point as its readout shows it: its dates, then its value in its own currency,
 * marked as an average when it averages several days. [day] names a single day.
 */
@Composable
internal fun BalanceBucket.readout(span: PointSpan, day: (LocalDate) -> String): Pair<String, String> {
    val resources = LocalResources.current
    val fullDate = AppDates.dateFormatter()
    val dayMonth = AppDates.dayMonthFormatter()
    val dates = readoutDates(
        single = { date -> span.readoutDate(date, day) },
        range = { first, last ->
            resources.getString(
                R.string.balance_chart_date_range,
                span.readoutDate(first) { it.format(if (first.year == last.year) dayMonth else fullDate) },
                span.readoutDate(last) { it.format(fullDate) }
            )
        }
    )
    val amount = CurrencyFormatter.formatCurrency(point.balance, point.currency)
    return dates to if (isAverage) stringResource(R.string.balance_chart_average, amount) else amount
}

internal fun PointSpan.readoutDate(date: LocalDate, day: (LocalDate) -> String): String = when (this) {
    PointSpan.YEAR -> date.format(AppDates.pattern("yyyy"))
    PointSpan.MONTH -> date.format(AppDates.pattern("MMM yyyy"))
    PointSpan.DAY -> day(date)
}

/** The point's own day (or month, or year), or the first and last of the days it averages. */
internal fun BalanceBucket.readoutDates(single: (LocalDate) -> String, range: (LocalDate, LocalDate) -> String): String {
    val first = from.toLocalDate()
    val last = to.toLocalDate()
    return if (first == last) single(first) else range(first, last)
}

/** Which bucket a selection saved by its [BalanceBucket.from] is, if any. */
internal fun List<BalanceBucket>.indexOfKey(key: LocalDateTime?): Int? =
    key?.let { from -> indexOfFirst { it.from == from }.takeIf { it >= 0 } }

/**
 * One plotted point: a single balance, or the average of the [count] balances
 * from [from] to [to] when [smoothBalanceData] thinned the history.
 */
internal data class BalanceBucket(
    val point: BalancePoint,
    val from: LocalDateTime,
    val to: LocalDateTime,
    val count: Int
) {
    val isAverage: Boolean get() = count > 1
}

/**
 * Thins a history sorted by time to about [maxPoints] by averaging the balances
 * in each run of days. A run never spans a currency change: an average of a JOD
 * and a USD balance is not a balance in either.
 */
internal fun smoothBalanceData(
    balanceHistory: List<BalancePoint>,
    maxPoints: Int = 50
): List<BalanceBucket> {
    if (balanceHistory.size <= maxPoints) {
        return balanceHistory.map { BalanceBucket(it, it.timestamp, it.timestamp, 1) }
    }

    val firstDay = balanceHistory.first().timestamp.toLocalDate().toEpochDay()
    val timeSpan = balanceHistory.last().timestamp.toLocalDate().toEpochDay() - firstDay

    val intervalDays = maxOf(1, (timeSpan / maxPoints).toInt())

    val groups = mutableListOf<MutableList<BalancePoint>>()
    var lastKey: Pair<Long, String>? = null
    balanceHistory.forEach { point ->
        val key = (point.timestamp.toLocalDate().toEpochDay() - firstDay) / intervalDays to point.currency
        if (key != lastKey) groups += mutableListOf<BalancePoint>()
        groups.last() += point
        lastKey = key
    }

    // The newest point is never averaged or moved: the line ends at the latest figure (#502).
    val newest = balanceHistory.last()
    val lastGroup = groups.last()
    if (lastGroup.size > 1) {
        lastGroup.removeAt(lastGroup.lastIndex)
        groups += mutableListOf(newest)
    }
    return groups.map { group ->
        // Plain `/` keeps the dividend's scale, so the average of 0 and 1 would be 0.
        val avgBalance = group.sumOf { it.balance }.divide(group.size.toBigDecimal(), MathContext.DECIMAL64)
        val middleIndex = group.size / 2
        val representativePoint = group[middleIndex]

        BalanceBucket(
            point = BalancePoint(
                timestamp = representativePoint.timestamp,
                balance = avgBalance,
                currency = representativePoint.currency
            ),
            from = group.first().timestamp,
            to = group.last().timestamp,
            count = group.size
        )
    }
}

/**
 * Our Cashiro trend chart (Analytics, Net worth): the whole series at a glance, its
 * figures from the same currency-safe smoothing as [BalanceScrubChart].
 */
@Composable
fun BalanceChart(
    primaryCurrency: String,
    balanceHistory: List<BalancePoint>,
    modifier: Modifier = Modifier,
    height: Int = 200,
    seriesLabel: String? = null,
    /** Fits the axis to the data, for a balance whose moves are small beside its size; spending starts at zero. */
    scaleToData: Boolean = false
) {
    if (balanceHistory.isEmpty()) return

    val resolvedSeriesLabel = seriesLabel ?: stringResource(R.string.balance_chart_label)

    val sortedHistory = remember(balanceHistory) {
        balanceHistory.sortedBy { it.timestamp }
    }

    val smoothedHistory = remember(sortedHistory) {
        smoothBalanceData(sortedHistory).map { it.point }
    }

    val themeColors = MaterialTheme.colorScheme
    // One style for every label this chart draws — axis ticks, the value
    // indicator and the legend — so they can't drift apart.
    val chartLabel = PennyWiseText.chartLabel

    val chartValues = remember(smoothedHistory) {
        smoothedHistory.map { it.balance.toDouble() }
    }

    // Every point at zero leaves the chart library no value range, and it draws
    // a stray triangle over the axes instead of a flat line.
    if (!hasValuesToPlot(chartValues)) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height.dp)
                .padding(Spacing.md),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.analytics_empty_headline),
                style = MaterialTheme.typography.bodyMedium,
                color = themeColors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val labels = remember(smoothedHistory) {
        val isYearly = smoothedHistory.size > 1 && smoothedHistory.all { it.timestamp.dayOfYear == 1 }
        val isMonthly = !isYearly && smoothedHistory.all { it.timestamp.dayOfMonth == 1 }
        val spansMultipleYears = if (smoothedHistory.isNotEmpty()) {
            smoothedHistory.first().timestamp.year != smoothedHistory.last().timestamp.year
        } else false

        smoothedHistory.map {
            val date = it.timestamp
            when {
                isYearly -> date.format(DateTimeFormatter.ofPattern("yyyy"))
                isMonthly && spansMultipleYears -> date.format(AppDates.pattern("MMM yy"))
                isMonthly -> date.format(AppDates.pattern("MMM"))
                else -> date.format(AppDates.dayMonthFormatter())
            }
        }.let(::thinAxisLabels)
    }

    // One point is not a trend: the library draws it as a wedge sloping to zero.
    // Say the one figure plainly instead.
    if (chartValues.size == 1) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(
                    R.string.balance_chart_single_point,
                    CurrencyFormatter.formatCurrency(smoothedHistory.first().balance, primaryCurrency),
                    smoothedHistory.first().timestamp.format(AppDates.dateFormatter())
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    // Sparse days (mostly zero spend) curve into needles: draw them straight.
    val curved = chartValues.none { it == 0.0 }
    // A dot on every day crowds a month-long line; dots only on short series.
    val showDots = chartValues.size <= MAX_DOTTED_POINTS
    // A short chart (a card's balance trend) has room for three value labels, not five.
    val valueLabels = if (height < TALL_CHART_HEIGHT) SHORT_CHART_VALUE_LABELS else TALL_CHART_VALUE_LABELS

    val (axisMin, axisMax) = if (scaleToData) dataAxis(chartValues) else zeroAxis(chartValues)
    val compact = CurrencyFormatter.chartFormatter(
        primaryCurrency,
        listOf(axisMin, axisMax),
        step = (axisMax - axisMin) / (valueLabels - 1)
    )

    val animationsEnabled = rememberAnimationsEnabled()
    val axisStyle = chartLabel.copy(color = themeColors.onSurfaceVariant)
    val lastLabelWidth = rememberTextMeasurer().measure(labels.last(), axisStyle, maxLines = 1).size.width
    // Room for the half of the last date that lies past its point.
    val endInset = with(LocalDensity.current) { (lastLabelWidth / 2).toDp() }
    val dateRowHeight = with(LocalDensity.current) { axisStyle.lineHeight.toDp() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .padding(horizontal = Spacing.sm, vertical = Spacing.md)
            .padding(end = endInset),
        horizontalArrangement = Arrangement.spacedBy(Spacing.smd)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(bottom = dateRowHeight + Spacing.smd),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(valueLabels) { tick ->
                Text(
                    text = compact(axisMax - (axisMax - axisMin) * tick / (valueLabels - 1)),
                    style = axisStyle,
                    maxLines = 1
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(Spacing.smd)
        ) {
            LineChart(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                data = listOf(
                    Line(
                        label = resolvedSeriesLabel,
                        values = chartValues,
                        color = SolidColor(themeColors.primary),
                        firstGradientFillColor = themeColors.primary.copy(alpha = 0.3f),
                        secondGradientFillColor = Color.Transparent,
                        strokeAnimationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                        gradientAnimationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                        gradientAnimationDelay = 750,
                        drawStyle = DrawStyle.Stroke(width = 2.dp),
                        curvedEdges = curved,
                        dotProperties = DotProperties(
                            enabled = showDots,
                            color = SolidColor(themeColors.primary),
                            strokeWidth = 3.dp,
                            radius = 4.dp,
                            strokeColor = SolidColor(themeColors.surface)
                        )
                    )
                ),
                dividerProperties = DividerProperties(
                    enabled = true,
                    xAxisProperties = LineProperties(
                        color = SolidColor(themeColors.onSurface.copy(alpha = 0f)),
                        thickness = 0.dp
                    ),
                    yAxisProperties = LineProperties(
                        color = SolidColor(themeColors.onSurface.copy(alpha = 0f)),
                        thickness = 0.dp
                    )
                ),
                // Both axes are drawn around the plot: the library spreads its date labels by
                // their own widths, away from the points they name (#603).
                indicatorProperties = HorizontalIndicatorProperties(enabled = false),
                // No legend: the one series is already named by the card or section
                // title above the chart ("Balance trend", "Trends").
                labelHelperProperties = LabelHelperProperties(
                    enabled = false,
                    textStyle = chartLabel.copy(
                        color = themeColors.onSurface,
                        textAlign = TextAlign.End
                    ),
                ),
                labelProperties = LabelProperties(enabled = false),
                // The library's default popup prints the raw double ("1641.1") at any
                // interpolated touch point. Snap it to real data points and tag it with
                // the chart's currency, on an inverse-surface bubble for contrast.
                popupProperties = PopupProperties(
                    enabled = true,
                    mode = PopupProperties.Mode.PointMode(),
                    textStyle = chartLabel.copy(color = themeColors.inverseOnSurface),
                    containerColor = themeColors.inverseSurface,
                    contentBuilder = { popup ->
                        CurrencyFormatter.formatCurrency(popup.value, primaryCurrency)
                    }
                ),
                zeroLineProperties = ZeroLineProperties(
                    enabled = axisMin <= 0.0,
                    style = StrokeStyle.Dashed(),
                    color = SolidColor(themeColors.onSurface.copy(alpha = 0.1f)),
                ),
                gridProperties = GridProperties(
                    enabled = true,
                    xAxisProperties = GridProperties.AxisProperties(
                        enabled = true,
                        style = StrokeStyle.Dashed(),
                        color = SolidColor(themeColors.onSurface.copy(alpha = 0.1f))
                    ),
                    yAxisProperties = GridProperties.AxisProperties(
                        enabled = true,
                        style = StrokeStyle.Dashed(),
                        color = SolidColor(themeColors.onSurface.copy(alpha = 0.1f))
                    )
                ),
                // The library's coroutine delays ignore Remove animations; None draws it at once.
                minValue = axisMin,
                maxValue = axisMax,
                animationMode = if (animationsEnabled) AnimationMode.Together(delayBuilder = { it * 200L }) else AnimationMode.None,
            )
            PointLabels(labels = labels, style = axisStyle)
        }
    }
}

/**
 * [labels], one per point of the plot above, each centred under its point. Blank ones
 * take no room, and one that would touch the label after it is left out, so the newest
 * date always shows.
 */
@Composable
private fun PointLabels(labels: List<String>, style: TextStyle) {
    val gap = with(LocalDensity.current) { Spacing.xs.roundToPx() }
    Layout(
        content = {
            labels.forEach { Text(text = it, style = style, maxLines = 1, softWrap = false) }
        },
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        layout(width, placeables.maxOf { it.height }) {
            var nextStart = Int.MAX_VALUE
            for (index in placeables.indices.reversed()) {
                if (labels[index].isEmpty()) continue
                val placeable = placeables[index]
                val x = pointLabelStart(index, labels.size, width, placeable.width)
                if (x + placeable.width + gap > nextStart) continue
                placeable.place(x, 0)
                nextStart = x
            }
        }
    }
}

/** Where label [index] of [count] starts so it is centred under its point, the points spread evenly over [plotWidth]. */
internal fun pointLabelStart(index: Int, count: Int, plotWidth: Int, labelWidth: Int): Int =
    plotWidth * index / (count - 1) - labelWidth / 2

/** False when every value is zero, which the line chart can't scale. */
internal fun hasValuesToPlot(values: List<Double>): Boolean = values.any { it != 0.0 }

/** The data's own low and high with 10% headroom, as Home's balance trend; never below zero unless the data is. */
internal fun dataAxis(values: List<Double>): Pair<Double, Double> {
    val low = values.min()
    val high = values.max()
    val pad = (high - low).takeIf { it > 0 }?.times(0.1) ?: maxOf(abs(high) * 0.05, 1.0)
    return (if (low >= 0) maxOf(low - pad, 0.0) else low - pad) to high + pad
}

/** An axis that always includes zero: spending is read against it. */
internal fun zeroAxis(values: List<Double>): Pair<Double, Double> =
    minOf(values.min(), 0.0) to maxOf(values.max(), 0.0)

/** Longest series that still gets a dot on every point. */
private const val MAX_DOTTED_POINTS = 12

/** Charts shorter than this (in dp) get [SHORT_CHART_VALUE_LABELS] value labels. */
private const val TALL_CHART_HEIGHT = 240
private const val SHORT_CHART_VALUE_LABELS = 3
private const val TALL_CHART_VALUE_LABELS = 5

/** Most x-axis labels the trend chart draws, so a flat "dd MMM" row fits a phone width. */
private const val MAX_AXIS_LABELS = 5

/**
 * Blanks all but an evenly spaced subset of [labels] (at most
 * [MAX_AXIS_LABELS]), counted back from the newest point so the latest date is
 * always labelled. The chart still plots every point; only its captions thin.
 */
internal fun thinAxisLabels(labels: List<String>): List<String> {
    if (labels.size <= MAX_AXIS_LABELS) return labels
    val step = (labels.size + MAX_AXIS_LABELS - 1) / MAX_AXIS_LABELS
    val last = labels.lastIndex
    return labels.mapIndexed { index, label -> if ((last - index) % step == 0) label else "" }
}
