package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.toColorInt
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.contrastRatio
import com.pennywiseai.tracker.ui.theme.identityColorFor

/**
 * Colours that mean "the user never picked one": the entity default every new person
 * and category gets. A row carrying one of these is drawn in its name's identity hue,
 * so a list of untouched contacts isn't a column of identical green circles.
 */
private val UNPICKED_COLOURS = setOf("#4CAF50")

/**
 * The one avatar for things with a name but no logo: people, loans, groups, and
 * merchants without a brand mark. Initials on a solid fill in Cashiro's cookie shape.
 *
 * The fill is [colorHex] when the user picked one, else a stable hue hashed from
 * [name] over the theme's identity palette (`identityColor`), so the same name keeps
 * its colour everywhere. The initials are [initialsInk] of the fill, so they always read.
 *
 * @param colorHex a user-chosen colour ("#RRGGBB"); blank, unparsable or the entity
 *   default (#4CAF50) fall back to the name's hue.
 * @param shape the cookie by default; pass `CircleShape` inside a ringed stack.
 */
@Composable
fun IdentityAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = Dimensions.Icon.list,
    colorHex: String? = null,
    shape: Shape = MaterialShapes.Cookie9Sided.toShape(),
    initials: String = identityInitials(name),
) {
    val fill = identityFill(name, colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = initialsStyle(size),
            fontWeight = FontWeight.Bold,
            color = initialsInk(fill),
            maxLines = 1,
        )
    }
}

/**
 * The initials' colour on [fill]: white wherever it clears 3:1 (bold initials are
 * large text), else black. Plain `bestInk()` picked black on the light theme's
 * deep olive, teal, navy and slate fills by a hair, which read as low contrast.
 */
fun initialsInk(fill: Color): Color =
    if (contrastRatio(Color.White, fill) >= INITIALS_MIN_CONTRAST) Color.White else Color.Black

private const val INITIALS_MIN_CONTRAST = 3f

/** [IdentityAvatar]'s fill: the picked colour, else [name]'s identity hue for this theme. */
@Composable
fun identityFill(name: String, colorHex: String? = null): Color {
    val scheme = MaterialTheme.colorScheme
    val picked = remember(colorHex) {
        colorHex?.trim()
            ?.takeIf { it.isNotEmpty() && UNPICKED_COLOURS.none { d -> d.equals(it, ignoreCase = true) } }
            ?.let { hex -> runCatching { Color(hex.toColorInt()) }.getOrNull() }
    }
    return picked ?: remember(name, scheme) { scheme.identityColorFor(name) }
}

/** Up to two initials: first and last word ("Rent Fund" → "RF"), or a single word's first two letters. */
fun identityInitials(name: String): String {
    // Only letters and digits make initials: an emoji or symbol in a name
    // ("Gym" plus an emoji, "* Rent") would otherwise become half of the badge.
    val words = name.trim().split(Regex("\\s+"))
        .map { word ->
            buildString {
                word.codePoints().forEach { if (Character.isLetterOrDigit(it)) appendCodePoint(it) }
            }
        }
        .filter(String::isNotBlank)
    fun firstOf(word: String): String {
        val end = word.offsetByCodePoints(0, 1)
        return word.substring(0, end)
    }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words.first().let { w ->
            if (w.codePointCount(0, w.length) >= 2) w.substring(0, w.offsetByCodePoints(0, 2)) else w
        }.uppercase()
        else -> (firstOf(words.first()) + firstOf(words.last())).uppercase()
    }
}

@Composable
private fun initialsStyle(size: Dp): TextStyle = when {
    size >= Dimensions.Icon.hero -> MaterialTheme.typography.titleLarge
    size >= Dimensions.Icon.avatarLarge -> MaterialTheme.typography.titleMedium
    size >= Dimensions.Icon.list -> MaterialTheme.typography.labelLarge
    else -> MaterialTheme.typography.labelSmall
}
