package com.pennywiseai.tracker.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.HEAT_LEVELS
import com.pennywiseai.tracker.ui.components.buildHeatmapMonthLabels
import com.pennywiseai.tracker.ui.components.heatLevelColor
import com.pennywiseai.tracker.ui.effects.frostedBlur
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun HeatmapWidget(
    transactionHeatmap: Map<Long, Int>,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = false,
    hazeState: HazeState? = null,
    // Shown inside the card when no section header names it (Home).
    title: String? = null,
    /** The day-by-day view behind the squares: the whole card opens it (upstream #1500). */
    onOpenCalendar: (() -> Unit)? = null,
) {
    val weeksToShow = 26
    val today = LocalDate.now()
    val startDate = today.minusWeeks((weeksToShow - 1).toLong()).with(DayOfWeek.MONDAY)

    val monthLabels = remember(startDate, today) {
        buildHeatmapMonthLabels(startDate, today)
    }

    val scrollState = rememberScrollState()

    // Open on the latest weeks. maxValue is 0 until the grid has been laid
    // out, so key on it: a one-shot effect scrolled nowhere and left the card
    // showing the oldest months with today's weeks off the edge.
    LaunchedEffect(scrollState.maxValue) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        blurEffects = blurEffects,
        hazeState = hazeState,
        onClick = onOpenCalendar
    ) {
        // A caller under an "Activity" SectionHeaderV2 passes no [title], so the
        // word isn't rendered twice; Home has no header and names it here.
        Column {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(bottom = Spacing.sm)
                        .semantics { heading() }
                )
            }
            val cellSize = HEATMAP_CELL_SIZE
            val gapSize = HEATMAP_CELL_GAP
            val dayLabelWidth = HEATMAP_DAY_LABEL_WIDTH

            Column {
                Row {
                    // Day-of-week labels (M, W, F)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(gapSize),
                        modifier = Modifier.width(dayLabelWidth)
                    ) {
                        // Rows: 0=Mon, 1=Tue, 2=Wed, 3=Thu, 4=Fri, 5=Sat, 6=Sun
                        for (d in 0 until 7) {
                            // Narrow weekday initials (M / W / F in English), locale-aware.
                            val label = if (d % 2 == 0 && d <= 4) {
                                java.time.DayOfWeek.of(d + 1).getDisplayName(
                                    java.time.format.TextStyle.NARROW,
                                    java.util.Locale.getDefault()
                                )
                            } else null
                            Box(
                                modifier = Modifier.size(cellSize),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (label != null) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Heatmap grid and its month labels scroll together, so a
                    // label stays over the week it names.
                    Column(modifier = Modifier.horizontalScroll(scrollState)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(gapSize),
                            modifier = Modifier.padding(bottom = Spacing.sm)
                        ) {
                            for (w in 0 until weeksToShow) {
                                Column(verticalArrangement = Arrangement.spacedBy(gapSize)) {
                                    for (d in 0 until 7) {
                                        val date = startDate.plusWeeks(w.toLong()).plusDays(d.toLong())
                                        val epochDay = date.toEpochDay()
                                        val count = transactionHeatmap[epochDay] ?: 0

                                        // 1, 2, 3–4 and 5+ transactions a day.
                                        val level = when {
                                            date > today || count == 0 -> 0
                                            count == 1 -> 1
                                            count == 2 -> 2
                                            count in 3..4 -> 3
                                            else -> 4
                                        }
                                        val color = heatLevelColor(level)

                                        Box(
                                            modifier = Modifier
                                                .size(cellSize)
                                                .clip(MaterialTheme.shapes.extraSmall)
                                                .background(color)
                                        )
                                    }
                                }
                            }
                        }
                        // Month labels
                        Box {
                            monthLabels
                                // A label in the last two weeks would hang past the grid's end.
                                .filter { (weekIndex, _) -> weekIndex <= weeksToShow - MONTH_LABEL_MIN_WEEKS }
                                .forEach { (weekIndex, label) ->
                                    val xOffset = (weekIndex * (cellSize + gapSize).value).dp
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.offset(x = xOffset)
                                    )
                                }
                        }
                    }
                }
            }
            HeatLegend(modifier = Modifier.align(Alignment.End).padding(top = Spacing.sm))
        }
    }
}

/** "Less ■■■■ More": the key to the grid's shades, drawn from the same scale. */
@Composable
private fun HeatLegend(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.calendar_legend_less),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        (0..HEAT_LEVELS).forEach { level ->
            Box(
                Modifier
                    .size(Dimensions.Component.legendDot)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(heatLevelColor(level))
            )
        }
        Text(
            text = stringResource(R.string.calendar_legend_more),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Weeks of grid a month label needs to its right so it isn't cut off. */
private const val MONTH_LABEL_MIN_WEEKS = 2

// Heatmap cell geometry. The grid is 7 rows tall and sized to fit a year of
// weeks across a phone, so these are laid out by hand rather than by a token —
// but they're named so the three of them stay related.
private val HEATMAP_CELL_SIZE = 14.dp
private val HEATMAP_CELL_GAP = Spacing.xs
private val HEATMAP_DAY_LABEL_WIDTH = Dimensions.Icon.inline
