package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

class RankedDonutModelTest {

    // --- Colours ---------------------------------------------------------------

    /**
     * Every pair of touching slices - the last and first included, since a ring
     * wraps - clears the data-viz validator's gates in both themes, for every
     * slice count: normal-vision OKLab Delta E >= 15 and protan/deutan Delta E >= 8.
     */
    @Test
    fun `touching slices are always distinct hues, wrap-around included`() {
        for (dark in listOf(false, true)) {
            for (count in 1..14) {
                val entries = (1..count).map { DonutEntry("c$it", (100 - it).toDouble()) }
                val colors = buildDonutSlices(entries).map { DonutPalette.color(it.slot, dark) }
                if (colors.size < 2) continue
                for (i in colors.indices) {
                    val a = colors[i]
                    val b = colors[(i + 1) % colors.size]
                    val normal = deltaE(a, b, null)
                    val cvd = minOf(deltaE(a, b, PROTAN), deltaE(a, b, DEUTAN))
                    assertTrue("count=$count dark=$dark pair $i normal $normal", normal >= 15.0)
                    assertTrue("count=$count dark=$dark pair $i cvd $cvd", cvd >= 8.0)
                }
            }
        }
    }

    @Test
    fun `colour follows rank, not the category`() {
        val slices = buildDonutSlices(
            listOf(DonutEntry("Small", 10.0), DonutEntry("Big", 90.0))
        )
        assertEquals("Big", slices[0].entry?.key)
        assertEquals(0, slices[0].slot)
        assertEquals(1, slices[1].slot)
    }

    @Test
    fun `more than eight rows fold the tail into a grey Other`() {
        val entries = (1..11).map { DonutEntry("c$it", (200 - it * 10).toDouble()) }
        val slices = buildDonutSlices(entries)
        assertEquals(DONUT_MAX_SLICES, slices.size)
        val other = slices.last()
        assertTrue(other.isOther)
        assertEquals(DonutPalette.OTHER_SLOT, other.slot)
        assertEquals(4, other.otherCount)
        assertEquals(entries.drop(7).sumOf { it.amount }, other.amount, 0.001)
        assertEquals(1f, slices.sumOf { it.fraction.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun `eight rows stay eight named slices and zero rows are dropped`() {
        val entries = (1..8).map { DonutEntry("c$it", it.toDouble()) } + DonutEntry("zero", 0.0)
        val slices = buildDonutSlices(entries)
        assertEquals(8, slices.size)
        assertTrue(slices.none { it.isOther })
    }

    // --- Selection -------------------------------------------------------------

    @Test
    fun `tapping selects, tapping again clears, tapping another moves`() {
        assertEquals(2, DonutSelection.tap(null, 2))
        assertNull(DonutSelection.tap(2, 2))
        assertEquals(3, DonutSelection.tap(2, 3))
    }

    @Test
    fun `stepping moves slice to slice and stops at the ends`() {
        assertEquals(0, DonutSelection.step(null, 1, 5))
        assertEquals(4, DonutSelection.step(null, -1, 5))
        assertEquals(3, DonutSelection.step(2, 1, 5))
        assertEquals(4, DonutSelection.step(4, 1, 5))
        assertEquals(0, DonutSelection.step(0, -1, 5))
        assertNull(DonutSelection.step(null, 1, 0))
    }

    @Test
    fun `a selection past the end is dropped`() {
        assertEquals(1, DonutSelection.clamp(1, 3))
        assertNull(DonutSelection.clamp(3, 3))
        assertNull(DonutSelection.clamp(null, 3))
    }

    @Test
    fun `angles map to the slice under them, clockwise from twelve`() {
        val fractions = listOf(0.5f, 0.25f, 0.25f)
        assertEquals(0, DonutSelection.sliceAt(10f, fractions))
        assertEquals(1, DonutSelection.sliceAt(200f, fractions))
        assertEquals(2, DonutSelection.sliceAt(300f, fractions))
        assertEquals(2, DonutSelection.sliceAt(-10f, fractions))
        // Right of centre is 3 o'clock (90 degrees); below is 6 o'clock.
        assertEquals(90f, DonutSelection.angleOf(10f, 0f), 0.01f)
        assertEquals(180f, DonutSelection.angleOf(0f, 10f), 0.01f)
        assertEquals(0f, DonutSelection.angleOf(0f, -10f), 0.01f)
    }

    // --- Labels ----------------------------------------------------------------

    @Test
    fun `outside labels never overlap each other or leave the canvas`() {
        val fractions = listOf(0.30f, 0.22f, 0.15f, 0.10f, 0.08f, 0.06f, 0.05f, 0.04f)
        val width = 900f
        val height = 650f
        val placed = layoutDonutLabels(
            fractions = fractions,
            width = width,
            height = height,
            ringRadius = 200f,
            elbowGap = 28f,
            legLength = 38f,
            labelHeight = 50f,
        ) { index, maxWidth ->
            // Every other label wraps to two lines, so heights differ.
            minOf(maxWidth, 260f).takeIf { it >= 120f }
                ?.let { DonutLabelSize(it, if (index % 2 == 0) 50f else 80f) }
        }
        assertTrue(placed.isNotEmpty())
        placed.forEach { p ->
            assertTrue(p.x >= 0f && p.x + p.width <= width)
            assertTrue(p.top >= 0f && p.top + p.height <= height)
        }
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                val a = placed[i]
                val b = placed[j]
                val overlap = a.x < b.x + b.width && b.x < a.x + a.width &&
                    a.top < b.top + b.height && b.top < a.top + a.height
                assertTrue("labels ${a.index} and ${b.index} overlap", !overlap)
            }
        }
    }

    @Test
    fun `slices under four percent get no outside label`() {
        val placed = layoutDonutLabels(
            fractions = listOf(0.97f, 0.03f),
            width = 900f,
            height = 650f,
            ringRadius = 200f,
            elbowGap = 28f,
            legLength = 38f,
            labelHeight = 50f,
        ) { _, maxWidth -> DonutLabelSize(minOf(maxWidth, 200f), 50f) }
        assertEquals(listOf(0), placed.map { it.index })
    }

    @Test
    fun `shares read with one decimal, and a sliver reads under one percent`() {
        assertEquals("33.5%", formatDonutShare(0.335f, Locale.US))
        assertEquals("<1%", formatDonutShare(0.004f, Locale.US))
    }

    // --- OKLab Delta E, ported from the data-viz skill's validate_palette.js ----

    private fun deltaE(a: Color, b: Color, matrix: Array<DoubleArray>?): Double {
        val la = oklab(simulate(a, matrix))
        val lb = oklab(simulate(b, matrix))
        return 100 * sqrt((la[0] - lb[0]).pow(2) + (la[1] - lb[1]).pow(2) + (la[2] - lb[2]).pow(2))
    }

    private fun linear(c: Float): Double {
        val s = c.toDouble()
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun simulate(color: Color, m: Array<DoubleArray>?): DoubleArray {
        val rgb = doubleArrayOf(linear(color.red), linear(color.green), linear(color.blue))
        if (m == null) return rgb
        return DoubleArray(3) { row ->
            (m[row][0] * rgb[0] + m[row][1] * rgb[1] + m[row][2] * rgb[2]).coerceIn(0.0, 1.0)
        }
    }

    private fun oklab(rgb: DoubleArray): DoubleArray {
        val (r, g, b) = Triple(rgb[0], rgb[1], rgb[2])
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    private companion object {
        // Machado, Oliveira & Fernandes (2009), severity 1.0, linear RGB.
        val PROTAN = arrayOf(
            doubleArrayOf(0.152286, 1.052583, -0.204868),
            doubleArrayOf(0.114503, 0.786281, 0.099216),
            doubleArrayOf(-0.003882, -0.048116, 1.051998),
        )
        val DEUTAN = arrayOf(
            doubleArrayOf(0.367322, 0.860646, -0.227968),
            doubleArrayOf(0.280085, 0.672501, 0.047413),
            doubleArrayOf(-0.011820, 0.042940, 0.968881),
        )
    }
}
