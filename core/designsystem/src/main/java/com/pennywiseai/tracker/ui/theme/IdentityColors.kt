package com.pennywiseai.tracker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Identity hues for things that have a name but no logo: people, loans, groups,
 * merchants. Paired by theme — the light tone reads at 3:1+ as a mark on white and on
 * the light page, the dark tone on dark cards — and kept off the money hues' exact
 * values so an avatar never reads as "income" or "spending".
 *
 * Order matters: [identityColor] hashes into it, so appending is fine but reordering
 * re-colours every avatar.
 */
private val identityPairs: List<Pair<Color, Color>> = listOf(
    Color(0xFFC62828) to Color(0xFFE57373), // red
    Color(0xFFAD1457) to Color(0xFFF06292), // pink
    Color(0xFF6A1B9A) to Color(0xFFBA68C8), // purple
    Color(0xFF4527A0) to Color(0xFF9575CD), // deep purple
    Color(0xFF283593) to Color(0xFF7986CB), // indigo
    Color(0xFF1565C0) to Color(0xFF64B5F6), // blue
    Color(0xFF00838F) to Color(0xFF4DD0E1), // cyan
    Color(0xFF00695C) to Color(0xFF4DB6AC), // teal
    Color(0xFF2E7D32) to Color(0xFF81C784), // green
    Color(0xFF827717) to Color(0xFFD4E157), // lime
    Color(0xFFB26A00) to Color(0xFFFFCA28), // amber
    Color(0xFFD84315) to Color(0xFFFFB74D), // orange
    Color(0xFF6D4C41) to Color(0xFFBCAAA4), // brown
    Color(0xFF455A64) to Color(0xFF90A4AE), // blue-grey
)

/** How many identity hues there are. */
val identityPaletteSize: Int get() = identityPairs.size

/** The identity hue at [index] (wrapped) for a light or dark theme. */
fun identityColorAt(index: Int, dark: Boolean): Color {
    val pair = identityPairs[index.mod(identityPairs.size)]
    return if (dark) pair.second else pair.first
}

/**
 * A stable identity colour for [key] (a name): the same name always gets the same hue,
 * in either theme. Case and surrounding spaces don't change it.
 */
fun identityColor(key: String, dark: Boolean): Color =
    identityColorAt(stableHash(key.trim().lowercase()), dark)

/** [identityColor] for this scheme's light/dark mode. */
fun ColorScheme.identityColorFor(key: String): Color = identityColor(key, isDark)

/** FNV-1a: unlike String.hashCode it spreads short names (two initials) across the palette. */
private fun stableHash(s: String): Int {
    var h = 0x811C9DC5.toInt()
    for (c in s) {
        h = h xor c.code
        h *= 0x01000193
    }
    return h and Int.MAX_VALUE
}
