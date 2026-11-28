package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** One row going into the donut: a category or tag and its total in the card's one currency. */
internal data class DonutEntry(
    val key: String,
    val amount: Double,
    /** False for rows with no Transactions filter behind them (the "No tag" row). */
    val drillable: Boolean = true,
)

/**
 * One slice on the ring. [entry] is null for the folded "Other" slice, which
 * holds [otherCount] smaller rows. [slot] picks the colour from [DonutPalette].
 */
internal data class DonutSlice(
    val entry: DonutEntry?,
    val amount: Double,
    val fraction: Float,
    val slot: Int,
    val otherCount: Int = 0,
) {
    val isOther: Boolean get() = entry == null
    val drillable: Boolean get() = entry?.drillable == true
}

/**
 * Ranked categorical colours for the Analytics donut, by slice rank rather than by
 * each category's own colour (two own-colour greens side by side read as one slice).
 *
 * The eight hues are the data-viz reference palette, stepped separately for the light
 * and dark card surfaces. A ring has one more neighbour pair than a bar (the last
 * slice touches the first), so [slotOrder] picks, for each slice count, an order in
 * which every touching pair - the wrap-around included - clears the validator's
 * gates in both themes: CVD Delta E >= 8 (protan and deutan, OKLab x100) and
 * normal-vision Delta E >= 15. Past [DONUT_MAX_SLICES] rows the tail folds into a
 * neutral grey "Other" instead of a generated ninth hue.
 */
internal object DonutPalette {
    val light = listOf(
        Color(0xFF2A78D6), // blue
        Color(0xFFEB6834), // orange
        Color(0xFF1BAF7A), // aqua
        Color(0xFFEDA100), // yellow
        Color(0xFFE87BA4), // magenta
        Color(0xFF008300), // green
        Color(0xFF6250D6), // violet
        Color(0xFFE34948), // red
    )
    val dark = listOf(
        Color(0xFF3987E5),
        Color(0xFFD95926),
        Color(0xFF199E70),
        Color(0xFFC98500),
        Color(0xFFD55181),
        Color(0xFF0CA30C),
        Color(0xFF9085E9),
        Color(0xFFE66767),
    )
    val otherLight = Color(0xFF9A9893)
    val otherDark = Color(0xFF77766F)

    /** Slot of "Other" in [color]. */
    const val OTHER_SLOT = -1

    /**
     * Palette slots for [colored] ranked slices, followed by a grey "Other" when
     * [hasOther]. Seven slices without "Other" swap violet for green at the end:
     * violet beside the wrap-around blue fails both gates (Delta E 4.5 CVD).
     */
    fun slotOrder(colored: Int, hasOther: Boolean): List<Int> = when {
        !hasOther && colored == 7 -> listOf(0, 1, 2, 3, 4, 6, 5)
        else -> (0 until colored.coerceAtMost(light.size)).toList()
    }

    fun color(slot: Int, dark: Boolean): Color = when {
        slot == OTHER_SLOT -> if (dark) otherDark else otherLight
        dark -> this.dark[slot]
        else -> light[slot]
    }
}

/** At most this many slices; a longer list keeps the top seven and folds the rest into "Other". */
internal const val DONUT_MAX_SLICES = 8

/** Largest first, zero rows dropped, the tail folded into "Other" past [DONUT_MAX_SLICES]. */
internal fun buildDonutSlices(entries: List<DonutEntry>): List<DonutSlice> {
    val sorted = entries.filter { it.amount > 0.0 }.sortedByDescending { it.amount }
    if (sorted.isEmpty()) return emptyList()
    val total = sorted.sumOf { it.amount }
    val fold = sorted.size > DONUT_MAX_SLICES
    val named = if (fold) sorted.take(DONUT_MAX_SLICES - 1) else sorted
    val rest = if (fold) sorted.drop(DONUT_MAX_SLICES - 1) else emptyList()
    val slots = DonutPalette.slotOrder(named.size, hasOther = fold)
    val slices = named.mapIndexed { index, entry ->
        DonutSlice(entry, entry.amount, (entry.amount / total).toFloat(), slots[index])
    }
    if (!fold) return slices
    val otherAmount = rest.sumOf { it.amount }
    return slices + DonutSlice(
        entry = null,
        amount = otherAmount,
        fraction = (otherAmount / total).toFloat(),
        slot = DonutPalette.OTHER_SLOT,
        otherCount = rest.size,
    )
}

/**
 * The donut's selection rules, kept apart from drawing so they can be tested.
 * A selection is a slice index, or null for "All".
 */
internal object DonutSelection {
    /** Tapping a slice selects it; tapping the selected slice again clears it. */
    fun tap(current: Int?, index: Int): Int? = if (current == index) null else index

    /**
     * Steps the selection by [delta] slices (a swipe across the ring). With nothing
     * selected it starts at the largest slice (or the smallest going back); it stops
     * at either end instead of wrapping.
     */
    fun step(current: Int?, delta: Int, count: Int): Int? {
        if (count <= 0) return null
        if (current == null) return if (delta >= 0) 0 else count - 1
        return (current + delta).coerceIn(0, count - 1)
    }

    /** Drops a selection that no longer points at a slice (the data changed). */
    fun clamp(current: Int?, count: Int): Int? = current?.takeIf { it in 0 until count }

    /**
     * The slice under [angle] degrees, measured clockwise from 12 o'clock, for
     * slices of [fractions] drawn clockwise from 12 o'clock.
     */
    fun sliceAt(angle: Float, fractions: List<Float>): Int? {
        if (fractions.isEmpty()) return null
        val a = ((angle % 360f) + 360f) % 360f
        var start = 0f
        fractions.forEachIndexed { index, fraction ->
            val end = start + fraction * 360f
            if (a < end) return index
            start = end
        }
        return fractions.lastIndex
    }

    /** Clockwise angle from 12 o'clock of the point ([dx], [dy]) from the centre (y down). */
    fun angleOf(dx: Float, dy: Float): Float {
        val deg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 90f
        return ((deg % 360f) + 360f) % 360f
    }
}

/** "33.5%", or "<1%" for a real slice under one percent, in the user's locale. */
internal fun formatDonutShare(fraction: Float, locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getPercentInstance(locale)
    return if (fraction > 0f && fraction < 0.01f) {
        format.maximumFractionDigits = 0
        "<" + format.format(0.01)
    } else {
        format.minimumFractionDigits = 1
        format.maximumFractionDigits = 1
        format.format(fraction.toDouble())
    }
}

/** A measured outside label: its widest line, and its full height. */
internal data class DonutLabelSize(val width: Float, val height: Float)

/** A placed outside label: text box at ([x], [top]) of [width] x [height], and its leader line. */
internal data class DonutLabelPlacement(
    val index: Int,
    val x: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val alignEnd: Boolean,
    /** Leader line: from the ring edge to the elbow, then along to the text. */
    val ringX: Float,
    val ringY: Float,
    val elbowX: Float,
    val elbowY: Float,
    val endX: Float,
)

/**
 * Lays out the outside labels: biggest slices first, each at its slice's angle on
 * the side it points to, nudged up or down to clear labels already placed. A label
 * that can't get a clear spot inside the canvas, or whose slice is under
 * [minFraction], is left out (the legend strip still names it), so labels never
 * overlap each other, the ring or the canvas edge.
 *
 * [measure] returns the label's size when given at most `maxWidth` px (a long name may
 * wrap to a second line, so heights differ), or null when even a shortened name
 * wouldn't be readable there. [labelHeight] is a one-line label's height, the step
 * labels are nudged by.
 */
internal fun layoutDonutLabels(
    fractions: List<Float>,
    width: Float,
    height: Float,
    ringRadius: Float,
    elbowGap: Float,
    legLength: Float,
    labelHeight: Float,
    minFraction: Float = 0.04f,
    measure: (index: Int, maxWidth: Float) -> DonutLabelSize?,
): List<DonutLabelPlacement> {
    val cx = width / 2f
    val cy = height / 2f
    val placed = mutableListOf<DonutLabelPlacement>()
    val mids = FloatArray(fractions.size)
    var start = 0f
    fractions.forEachIndexed { index, fraction ->
        mids[index] = start + fraction * 180f
        start += fraction * 360f
    }
    val order = fractions.indices.sortedByDescending { fractions[it] }
    for (index in order) {
        if (fractions[index] < minFraction) continue
        val theta = Math.toRadians((mids[index] - 90f).toDouble())
        val cosT = cos(theta).toFloat()
        val sinT = sin(theta).toFloat()
        val right = cosT >= 0f
        val ringX = cx + ringRadius * cosT
        val ringY = cy + ringRadius * sinT
        val elbowR = ringRadius + elbowGap
        val baseElbowX = cx + elbowR * cosT
        val baseElbowY = cy + elbowR * sinT
        // Nudges in label-height steps, nearest first.
        val nudges = listOf(0f, -0.6f, 0.6f, -1.2f, 1.2f, -1.8f, 1.8f)
        for (nudge in nudges) {
            val elbowY = baseElbowY + nudge * labelHeight
            // Keep the elbow outside the ring when the nudge pulls it towards the middle.
            val dy = elbowY - cy
            val minDx = if (kotlin.math.abs(dy) < elbowR) {
                kotlin.math.sqrt(max(0f, elbowR * elbowR - dy * dy))
            } else {
                0f
            }
            val elbowX = if (right) max(baseElbowX, cx + minDx) else min(baseElbowX, cx - minDx)
            val endX = if (right) elbowX + legLength else elbowX - legLength
            val textStart = if (right) endX + LABEL_TEXT_GAP_FRACTION * legLength else 0f
            val available = if (right) width - textStart else endX - LABEL_TEXT_GAP_FRACTION * legLength
            if (available <= 0f) continue
            val label = measure(index, available) ?: continue
            val textWidth = label.width
            val top = elbowY - label.height / 2f
            if (top < 0f || top + label.height > height) continue
            val x = if (right) textStart else available - textWidth
            val box = Box(x, top, x + textWidth, top + label.height)
            if (box.left < 0f || box.right > width) continue
            if (box.distanceTo(cx, cy) < elbowR) continue
            if (placed.any { box.overlaps(Box(it.x, it.top, it.x + it.width, it.top + it.height)) }) continue
            placed += DonutLabelPlacement(
                index = index, x = x, top = top, width = textWidth, height = label.height,
                alignEnd = !right, ringX = ringX, ringY = ringY, elbowX = elbowX, elbowY = elbowY,
                endX = endX,
            )
            break
        }
    }
    return placed.sortedBy { it.index }
}

/** Space between the leader line's end and the text, as a share of the leg. */
private const val LABEL_TEXT_GAP_FRACTION = 0.25f

private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun overlaps(other: Box): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    fun distanceTo(x: Float, y: Float): Float {
        val dx = max(max(left - x, 0f), x - right)
        val dy = max(max(top - y, 0f), y - bottom)
        return hypot(dx, dy)
    }
}
