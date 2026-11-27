package com.pennywiseai.tracker.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Automatic category colours: 14 identity hues, each a light-theme and a
 * dark-theme tone that clear 3:1 on the Cashiro card and page surfaces.
 *
 * A category that was created or imported with the editor's old default
 * (#4CAF50) or with no colour gets one of these, picked from a hash of its
 * name, so imported sets stop being a column of identical green tiles. It is
 * decided at render time, so existing rows improve without a migration, and
 * the same name always lands on the same hue.
 */
object CategoryPalette {

    /** One hue: [light] is drawn in the light theme, [dark] in the dark theme. */
    data class Hue(val light: Color, val dark: Color) {
        fun forTheme(dark: Boolean): Color = if (dark) this.dark else light
    }

    val hues: List<Hue> = listOf(
        Hue(Color(0xFFC62828), Color(0xFFE57373)), // red
        Hue(Color(0xFFAD1457), Color(0xFFF06292)), // pink
        Hue(Color(0xFF6A1B9A), Color(0xFFBA68C8)), // purple
        Hue(Color(0xFF4527A0), Color(0xFF9575CD)), // deep purple
        Hue(Color(0xFF283593), Color(0xFF7986CB)), // indigo
        Hue(Color(0xFF1565C0), Color(0xFF64B5F6)), // blue
        Hue(Color(0xFF00838F), Color(0xFF4DD0E1)), // cyan
        Hue(Color(0xFF00695C), Color(0xFF4DB6AC)), // teal
        Hue(Color(0xFF2E7D32), Color(0xFF81C784)), // green
        Hue(Color(0xFF827717), Color(0xFFD4E157)), // lime
        Hue(Color(0xFFB26A00), Color(0xFFFFCA28)), // amber
        Hue(Color(0xFFD84315), Color(0xFFFFB74D)), // orange
        Hue(Color(0xFF6D4C41), Color(0xFFBCAAA4)), // brown
        Hue(Color(0xFF455A64), Color(0xFF90A4AE)), // blue-grey
    )

    /** The colour every creation path used to default to; treated as "no choice". */
    const val LEGACY_DEFAULT_HEX = "#4CAF50"

    /** True when [hex] is not a real choice: blank, unparseable or the old default. */
    fun isUnchosen(hex: String?): Boolean {
        val h = hex?.trim().orEmpty()
        if (h.isEmpty() || h.equals(LEGACY_DEFAULT_HEX, ignoreCase = true)) return true
        return parseHex(h) == null
    }

    /** Index into [hues] for [name], from a stable hash of its normalised form. */
    fun hueIndex(name: String): Int = Math.floorMod(stableHash(normalise(name)), hues.size)

    /**
     * Hue indices for [names], each starting at its own [hueIndex] and moving to
     * the next free hue when an earlier name already took it, until all 14 are
     * used — then the next round starts afresh. Names are taken in sorted order,
     * so the result does not depend on the order the caller passes them in.
     */
    fun assign(names: Collection<String>): Map<String, Int> {
        val used = BooleanArray(hues.size)
        var usedCount = 0
        val result = LinkedHashMap<String, Int>()
        for (name in names.distinct().sortedBy(::normalise)) {
            if (usedCount == hues.size) {
                used.fill(false)
                usedCount = 0
            }
            var i = hueIndex(name)
            while (used[i]) i = (i + 1) % hues.size
            used[i] = true
            usedCount++
            result[name] = i
        }
        return result
    }

    /** The light-theme hex for [name] — what a new category is saved with. */
    fun defaultHexFor(name: String): String = toHex(hues[hueIndex(name)].light)

    fun toHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

    /** "#RRGGBB" / "#AARRGGBB" without android.graphics, so it runs in unit tests. */
    fun parseHex(hex: String): Color? {
        val h = hex.trim().removePrefix("#")
        val v = h.toLongOrNull(16) ?: return null
        return when (h.length) {
            6 -> Color(0xFF000000L or v)
            8 -> Color(v)
            else -> null
        }
    }

    internal fun normalise(name: String): String = name.trim().lowercase()

    /** FNV-1a over UTF-16 units: stable across runs, devices and JVMs. */
    internal fun stableHash(s: String): Int {
        var h = 0x811C9DC5.toInt()
        for (c in s) {
            h = h xor c.code
            h *= 0x01000193
        }
        return h
    }
}
