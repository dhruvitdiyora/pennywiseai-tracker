package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.effects.edgeFades
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.isDark
import com.pennywiseai.tracker.utils.CurrencyFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/** Ring thickness at rest, and of the selected slice (it thickens outwards). */
private val RING_WIDTH = 18.dp
private val RING_WIDTH_SELECTED = 28.dp

/** Outer radius of the ring at rest. */
private val RING_RADIUS = 72.dp

/** Height of the chart area; the labels live in the space beside and above/below the ring. */
private val CHART_HEIGHT = 236.dp

/** A surface gap between neighbouring slices. */
private val SLICE_GAP = 2.dp

/** Horizontal swipe distance that moves the selection by one slice. */
private val SWIPE_STEP = 36.dp

/**
 * The Analytics breakdown donut, laid out like Sprouts' category stat: a full-width
 * ring with outside labels on leader lines for the big slices, "All" and the total in
 * the middle, and a legend strip underneath.
 *
 * Tapping a slice (or its legend chip) selects it: the slice thickens, the rest dim,
 * and the middle shows its name, amount and share. Tapping it again, or the middle,
 * goes back to "All". A horizontal swipe across the ring steps the selection from
 * slice to slice, and the legend strip scrolls to keep the selected chip in view.
 * "View transactions" under the strip opens the selected row's transactions.
 *
 * All [entries] are in [currency]; the caller filters to one currency first, so the
 * total is never a sum across currencies.
 */
@Composable
internal fun RankedDonut(
    entries: List<DonutEntry>,
    currency: String,
    label: @Composable (DonutEntry) -> String,
    onViewTransactions: (DonutEntry) -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable (DonutEntry, Color) -> Unit)? = null,
    initialSelection: Int? = null,
    /** The selected row's own details (a category's sheet, upstream #1617); null offers none. */
    onDetails: ((DonutEntry) -> Unit)? = null,
) {
    val slices = remember(entries) { buildDonutSlices(entries) }
    if (slices.isEmpty()) return
    val total = remember(slices) { slices.sumOf { it.amount } }

    var selection by rememberSaveable(entries) { mutableStateOf(DonutSelection.clamp(initialSelection, slices.size)) }
    val dark = MaterialTheme.colorScheme.isDark
    val colors = slices.map { DonutPalette.color(it.slot, dark) }
    val otherLabel = stringResource(R.string.analytics_donut_other)
    val names = slices.map { slice -> slice.entry?.let { label(it) } ?: otherLabel }
    val shares = slices.map { formatDonutShare(it.fraction) }
    val amounts = slices.map { CurrencyFormatter.formatCurrency(it.amount, currency) }

    Column(modifier = modifier.fillMaxWidth()) {
        DonutChart(
            fractions = slices.map { it.fraction },
            colors = colors,
            names = names,
            shares = shares,
            selection = selection,
            onSelect = { selection = it },
            chartDescription = pluralStringResource(
                R.plurals.analytics_donut_chart_description, slices.size, slices.size
            ),
        ) {
            DonutCentre(
                selection = selection,
                allText = stringResource(R.string.analytics_donut_all),
                totalText = CurrencyFormatter.formatCurrency(total, currency),
                names = names,
                amounts = amounts,
                shares = shares,
            )
        }

        Spacer(Modifier.height(Spacing.sm))

        DonutLegendStrip(
            slices = slices,
            colors = colors,
            names = names,
            amounts = amounts,
            shares = shares,
            selection = selection,
            onTap = { selection = DonutSelection.tap(selection, it) },
            icon = icon,
        )

        val selected = selection?.let { slices.getOrNull(it) }
        AnimatedVisibility(
            visible = selected != null && (selected.drillable || selected.isOther),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(top = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                when {
                    selected == null -> Unit
                    selected.isOther -> Text(
                        text = pluralStringResource(
                            R.plurals.analytics_donut_other_note, selected.otherCount, selected.otherCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = Spacing.sm),
                    )
                    else -> {
                        if (onDetails != null) {
                            TextButton(onClick = { selected.entry?.let(onDetails) }) {
                                Text(stringResource(R.string.chart_selection_details))
                            }
                        }
                        TextButton(onClick = { selected.entry?.let(onViewTransactions) }) {
                        Text(stringResource(R.string.analytics_donut_view_transactions, names[selection!!]))
                        Spacer(Modifier.width(Spacing.xs))
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutChart(
    fractions: List<Float>,
    colors: List<Color>,
    names: List<String>,
    shares: List<String>,
    selection: Int?,
    onSelect: (Int?) -> Unit,
    chartDescription: String,
    centre: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val shareStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val leaderColor = MaterialTheme.colorScheme.outline
    val dim by animateFloatAsState(if (selection != null) 1f else 0f, label = "donut_dim")
    // Each slice eases between rest and selected thickness.
    val lift = fractions.indices.map { index ->
        key(index) {
            animateFloatAsState(if (selection == index) 1f else 0f, label = "donut_lift").value
        }
    }
    var swipe by remember { mutableStateOf(0f) }
    val latestSelection by rememberUpdatedState(selection)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(CHART_HEIGHT)
            .testTag("donut_chart")
            .clearAndSetSemantics { contentDescription = chartDescription }
            .pointerInput(fractions) {
                detectTapGestures { offset ->
                    val dx = offset.x - size.width / 2f
                    val dy = offset.y - size.height / 2f
                    val distance = hypot(dx, dy)
                    val outer = RING_RADIUS.toPx()
                    val inner = outer - RING_WIDTH.toPx()
                    when {
                        // The middle clears the selection back to "All".
                        distance < inner - 4.dp.toPx() -> onSelect(null)
                        distance <= outer + 16.dp.toPx() -> {
                            val index = DonutSelection.sliceAt(DonutSelection.angleOf(dx, dy), fractions)
                            if (index != null) onSelect(DonutSelection.tap(latestSelection, index))
                        }
                    }
                }
            }
            .pointerInput(fractions) {
                detectHorizontalDragGestures(
                    onDragStart = { swipe = 0f },
                    onHorizontalDrag = { change, amount ->
                        swipe += amount
                        val step = SWIPE_STEP.toPx()
                        if (abs(swipe) >= step) {
                            val delta = if (swipe > 0) 1 else -1
                            onSelect(DonutSelection.step(latestSelection, delta, fractions.size))
                            swipe -= delta * step
                        }
                        change.consume()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val outer = RING_RADIUS.toPx()
            val restWidth = RING_WIDTH.toPx()
            val selectedWidth = RING_WIDTH_SELECTED.toPx()
            val centre = Offset(size.width / 2f, size.height / 2f)
            val single = fractions.size == 1
            val gapDeg = if (single) 0f else Math.toDegrees((SLICE_GAP.toPx() / (outer - restWidth / 2f)).toDouble()).toFloat()

            var start = -90f
            fractions.forEachIndexed { index, fraction ->
                val sweep = fraction * 360f
                val strokeWidth = restWidth + (selectedWidth - restWidth) * lift[index]
                // Thickens outwards: the inner edge stays put.
                val radius = outer - restWidth + strokeWidth / 2f
                val alpha = 1f - DIM_ALPHA_DROP * dim * (1f - lift[index])
                val drawSweep = (sweep - gapDeg).coerceAtLeast(MIN_SWEEP_DEG)
                drawArc(
                    color = colors[index].copy(alpha = alpha),
                    startAngle = start + (sweep - drawSweep) / 2f,
                    sweepAngle = if (single) 360f else drawSweep,
                    useCenter = false,
                    topLeft = Offset(centre.x - radius, centre.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = strokeWidth),
                )
                start += sweep
            }

            // Outside labels on leader lines: the name, and its share under it. A long
            // name wraps to a second line in the room on its side, and only past that is
            // shortened; a label that still can't fit is left to the legend strip, so
            // nothing overlaps or runs off the card.
            val minNameWidth = with(density) { 36.dp.toPx() }
            val lineGap = with(density) { 1.dp.toPx() }
            val layouts = HashMap<Int, Pair<TextLayoutResult, TextLayoutResult>>()
            val nameHeight = measurer.measure(names.first(), nameStyle, maxLines = 1).size.height.toFloat()
            val shareHeight = measurer.measure(shares.first(), shareStyle, maxLines = 1).size.height.toFloat()
            val liftWidth = selectedWidth - restWidth
            val labelPadding = with(density) { 4.dp.toPx() }
            val placements = layoutDonutLabels(
                fractions = fractions,
                width = size.width,
                height = size.height,
                ringRadius = outer + liftWidth / 2f,
                elbowGap = with(density) { 10.dp.toPx() },
                legLength = with(density) { 12.dp.toPx() },
                labelHeight = nameHeight + lineGap + shareHeight + labelPadding,
            ) { index, maxWidth ->
                if (maxWidth < minNameWidth) return@layoutDonutLabels null
                val share = measurer.measure(shares[index], shareStyle, maxLines = 1)
                val name = measurer.measure(
                    names[index],
                    nameStyle,
                    maxLines = LABEL_NAME_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxWidth.toInt()),
                )
                layouts[index] = name to share
                DonutLabelSize(
                    width = max(name.widestLine(), share.size.width.toFloat()),
                    height = name.size.height + lineGap + shareHeight + labelPadding,
                )
            }
            placements.forEach { p ->
                val (measured, share) = layouts[p.index] ?: return@forEach
                // A wrapped name on the left side lines up on its right edge, by the leader.
                val name = if (p.alignEnd && measured.lineCount > 1) {
                    measurer.measure(
                        measured.layoutInput.text,
                        nameStyle.copy(textAlign = TextAlign.End),
                        maxLines = LABEL_NAME_MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints.fixedWidth(ceil(p.width).toInt()),
                    )
                } else {
                    measured
                }
                val alpha = 1f - DIM_ALPHA_DROP * dim * (if (selection == p.index) 0f else 1f)
                val lineColor = leaderColor.copy(alpha = leaderColor.alpha * alpha)
                val stroke = with(density) { 1.dp.toPx() }
                // The line starts just clear of the slice, which reaches further out when selected.
                val ringRadius = outer + liftWidth / 2f
                val startRadius = outer + liftWidth * lift[p.index] + with(density) { 2.dp.toPx() }
                val ringStart = Offset(
                    centre.x + (p.ringX - centre.x) * startRadius / ringRadius,
                    centre.y + (p.ringY - centre.y) * startRadius / ringRadius,
                )
                drawLine(lineColor, ringStart, Offset(p.elbowX, p.elbowY), stroke)
                drawLine(lineColor, Offset(p.elbowX, p.elbowY), Offset(p.endX, p.elbowY), stroke)
                val top = p.elbowY - (name.size.height + lineGap + shareHeight) / 2f
                val nameX = when {
                    !p.alignEnd -> p.x
                    name !== measured -> p.x + p.width - name.size.width
                    else -> p.x + p.width - name.widestLine()
                }
                val shareX = if (p.alignEnd) p.x + p.width - share.size.width else p.x
                drawText(name, topLeft = Offset(nameX, top), alpha = alpha)
                drawText(share, topLeft = Offset(shareX, top + name.size.height + lineGap), alpha = alpha)
            }
        }
        val holeWidth = (RING_RADIUS - RING_WIDTH) * 2 - Spacing.md
        Box(Modifier.width(holeWidth), contentAlignment = Alignment.Center) { centre() }
    }
}

/** An outside label's name wraps to at most this many lines before it is shortened. */
private const val LABEL_NAME_MAX_LINES = 2

/** The right edge of the widest line, i.e. how wide the text really draws. */
private fun TextLayoutResult.widestLine(): Float = (0 until lineCount).maxOf { getLineRight(it) }

/** How much the unselected slices and labels fade while one is selected. */
private const val DIM_ALPHA_DROP = 0.65f

/** A slice never draws thinner than this, so a tiny share still shows a sliver. */
private const val MIN_SWEEP_DEG = 1.2f

@Composable
private fun DonutCentre(
    selection: Int?,
    allText: String,
    totalText: String,
    names: List<String>,
    amounts: List<String>,
    shares: List<String>,
) {
    Crossfade(targetState = selection, label = "donut_centre") { index ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val amountStyle = PennyWiseText.amountRow
            val autoSize = TextAutoSize.StepBased(
                minFontSize = PennyWiseText.autoSizeFloor,
                maxFontSize = amountStyle.fontSize,
            )
            if (index == null || index !in names.indices) {
                Text(
                    text = allText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = totalText,
                    style = amountStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    autoSize = autoSize,
                )
            } else {
                Text(
                    text = names[index],
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = amounts[index],
                    style = amountStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    autoSize = autoSize,
                )
                Text(
                    text = shares[index],
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The legend as a horizontally scrolling chip strip: one chip per slice, in slice
 * order, each with its slice colour. It follows the selection (the selected chip is
 * scrolled into view) and each chip is a TalkBack stop announcing name, amount and share.
 */
@Composable
private fun DonutLegendStrip(
    slices: List<DonutSlice>,
    colors: List<Color>,
    names: List<String>,
    amounts: List<String>,
    shares: List<String>,
    selection: Int?,
    onTap: (Int) -> Unit,
    icon: (@Composable (DonutEntry, Color) -> Unit)?,
) {
    val state = rememberLazyListState()
    // The strip's scroll is saved with the screen, so coming back (or a new period's
    // data) left the biggest chips hidden past the left edge (#313). On entry and
    // whenever the slices change, start at the selected chip, or at the first one.
    LaunchedEffect(slices) {
        state.scrollToItem(selection?.coerceIn(0, (slices.size - 1).coerceAtLeast(0)) ?: 0)
    }
    LaunchedEffect(selection) {
        val index = selection ?: return@LaunchedEffect
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        val fullyVisible = item != null &&
            item.offset >= info.viewportStartOffset &&
            item.offset + item.size <= info.viewportEndOffset
        if (!fullyVisible) state.animateScrollToItem(index, -Spacing.xl.value.toInt())
    }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        contentPadding = PaddingValues(horizontal = Spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("donut_legend")
            .edgeFades(
                width = Spacing.xl,
                start = state.canScrollBackward,
                end = state.canScrollForward,
            ),
    ) {
        itemsIndexed(slices) { index, slice ->
            val selected = selection == index
            val description = stringResource(
                R.string.analytics_donut_slice_description, names[index], amounts[index], shares[index]
            )
            Surface(
                onClick = { onTap(index) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (selected) BorderStroke(1.5.dp, colors[index]) else null,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                        this.selected = selected
                        role = Role.Tab
                    },
            ) {
                Row(
                    modifier = Modifier.padding(start = Spacing.xs, end = Spacing.smd, top = Spacing.xs, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(colors[index].copy(alpha = 0.18f))
                            .border(1.5.dp, colors[index], CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val entry = slice.entry
                        if (entry != null && icon != null) {
                            icon(entry, colors[index])
                        } else {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors[index])
                            )
                        }
                    }
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = names[index],
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // Long names stay on one line instead of making the chip screen-wide.
                        modifier = Modifier.widthIn(max = 140.dp),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = shares[index],
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
