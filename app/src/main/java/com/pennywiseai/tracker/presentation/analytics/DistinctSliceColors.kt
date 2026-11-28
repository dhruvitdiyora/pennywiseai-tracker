package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Hues closer than this (degrees) read as the same colour on a thin donut ring. */
private const val MIN_HUE_GAP = 24f

/** How far a clashing slice's hue moves on each try. */
private const val HUE_STEP = 37f

/** Below this saturation a colour is a grey, and its hue says nothing. */
private const val GREY_SATURATION = 0.15f

/**
 * The donut's slice colours, in slice order, with no two coloured slices sharing a
 * near-identical hue. Each category keeps its own colour unless an earlier (larger)
 * slice already uses a hue within [MIN_HUE_GAP]; then its hue is turned in
 * [HUE_STEP] steps until it stands apart, keeping saturation and brightness. The
 * legend reads from the same list, so a row's swatch always matches its slice.
 */
internal fun distinctSliceColors(colors: List<Color>): List<Color> {
    val used = mutableListOf<Float>()
    return colors.map { color ->
        val (hue, saturation, value) = color.toHsv()
        if (saturation < GREY_SATURATION) return@map color
        var candidate = hue
        var tries = 0
        while (used.any { hueDistance(it, candidate) < MIN_HUE_GAP } && tries < MAX_TRIES) {
            candidate = (candidate + HUE_STEP) % 360f
            tries++
        }
        used += candidate
        if (candidate == hue) color else Color.hsv(candidate, saturation, value, color.alpha)
    }
}

/** 360 / [HUE_STEP] rounded up: enough turns to visit every part of the wheel once. */
private const val MAX_TRIES = 10

private fun hueDistance(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
}

/** Hue in degrees [0, 360), saturation and value in [0, 1]. */
private fun Color.toHsv(): Triple<Float, Float, Float> {
    val r = red
    val g = green
    val b = blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val hue = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (maxC == 0f) 0f else delta / maxC
    return Triple(hue, saturation, maxC)
}
