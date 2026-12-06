package com.pennywiseai.tracker.presentation.analytics

import java.time.LocalDate
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.ui.theme.Dimensions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.components.buildHeatmapMonthLabels
import com.pennywiseai.tracker.ui.components.heatLevelColor
import com.pennywiseai.tracker.ui.components.heatLevelFor
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

@Composable
fun SpendingHeatmap(
    data: List<BalancePoint>,
    modifier: Modifier = Modifier,
    /** The picked day (upstream #1617): ringed; a day with spending selects, tapped again clears. */
    selectedDay: LocalDate? = null,
    onSelectDay: ((LocalDate?) -> Unit)? = null,
) {
    if (data.isEmpty()) return

    val maxAmount = remember(data) { data.map { it.balance.toDouble() }.maxOrNull() ?: 1.0 }
    val groupedData = remember(data) {
        data.associate { it.timestamp.toLocalDate() to it.balance.toDouble() }
    }

    val sortedDates = remember(data) { data.map { it.timestamp.toLocalDate() }.distinct().sorted() }
    val startDate = sortedDates.first().with(DayOfWeek.MONDAY)
    val endDate = sortedDates.last()

    val totalWeeks = ChronoUnit.WEEKS.between(startDate, endDate.plusDays(1)).toInt() + 1

    val monthLabels = remember(startDate, endDate) {
        buildHeatmapMonthLabels(startDate, endDate)
    }

    val scrollState = rememberScrollState()

    val locale = LocalConfiguration.current.locales[0]
    val dayLabels = remember(locale) {
        DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, locale) }
    }
    // The grid fades in once, as one piece; data changes repaint cells without re-fading.
    val gridAlpha = remember { Animatable(0f) }
    val gridFade = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(Unit) { gridAlpha.animateTo(1f, gridFade) }

    val gapSize = 4.dp
    val dayLabelColumnWidth = 24.dp
    val minCellSize = 20.dp
    val maxCellSize = 28.dp

    // Transparent: the heatmap sits inside the trend chart's glass card, so a
    // second tonal surface here would read as a card within a card.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent
    ) {
        BoxWithConstraints(
            modifier = Modifier.padding(16.dp)
        ) {
            val availableWidth = maxWidth - dayLabelColumnWidth
            val totalGaps = (totalWeeks - 1).coerceAtLeast(0) * gapSize.value
            val cellSize = ((availableWidth.value - totalGaps) / totalWeeks.coerceAtLeast(1))
                .coerceIn(minCellSize.value, maxCellSize.value).dp

            val gridWidth = totalWeeks * (cellSize + gapSize).value - gapSize.value
            val gridFits = gridWidth <= (availableWidth - gapSize).value

            if (!gridFits) {
                LaunchedEffect(data) {
                    scrollState.scrollTo(scrollState.maxValue)
                }
            }

            Column {
                Row {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(gapSize)
                    ) {
                        dayLabels.forEach { label ->
                            Box(
                                modifier = Modifier.size(cellSize),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(gapSize))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gapSize),
                        modifier = Modifier
                            .graphicsLayer { alpha = gridAlpha.value }
                            .then(
                                if (gridFits) Modifier.padding(bottom = 8.dp)
                                else Modifier.horizontalScroll(scrollState).padding(bottom = 8.dp)
                            )
                    ) {
                        for (w in 0 until totalWeeks) {
                            Column(verticalArrangement = Arrangement.spacedBy(gapSize)) {
                                for (d in 0 until 7) {
                                    val date = startDate.plusWeeks(w.toLong()).plusDays(d.toLong())
                                    val amount = groupedData[date] ?: 0.0
                                    val intensity = if (maxAmount > 0) (amount / maxAmount).toFloat().coerceIn(0f, 1f) else 0f

                                    val color = heatLevelColor(
                                        if (date > endDate || amount == 0.0) 0 else heatLevelFor(intensity)
                                    )

                                    val selectable = onSelectDay != null && date <= endDate && amount > 0.0
                                    val selected = date == selectedDay
                                    val dayLabel = date.format(AppDates.dateFormatter())
                                    Box(
                                        modifier = Modifier
                                            .size(cellSize)
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .background(color)
                                            .then(
                                                if (selected) Modifier.border(
                                                    Dimensions.Component.chartSelectionRing,
                                                    MaterialTheme.colorScheme.onSurface,
                                                    MaterialTheme.shapes.extraSmall
                                                ) else Modifier
                                            )
                                            .then(
                                                if (selectable) Modifier
                                                    .semantics { contentDescription = dayLabel; this.selected = selected }
                                                    .clickable(role = Role.Button) {
                                                        onSelectDay?.invoke(if (selected) null else date)
                                                    }
                                                else Modifier
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = dayLabelColumnWidth)
                ) {
                    monthLabels.forEach { (weekIndex, label) ->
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
}
