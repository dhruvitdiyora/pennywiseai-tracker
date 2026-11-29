package com.pennywiseai.tracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * The one set of switch colours for the app (#303): every `Switch` passes these.
 *
 * Material's default fills an on switch's track with `primary`. In the grey palettes
 * (Dynamic on a grey wallpaper, Monochrome) that is solid black in light and solid
 * white in dark, a slab that shouts louder than the row it sits on. Here an on track
 * is a tonal step of the accent over the raised container (a mid grey in grey
 * palettes, a pastel in coloured ones) with a light thumb carrying a check, so on
 * still reads clearly as on without the glare. Off keeps an outlined track, in a soft mid-tone.
 */
@Composable
fun pennyWiseSwitchColors(): SwitchColors {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val track = lerp(scheme.surfaceContainerHighest, scheme.primary, if (dark) TRACK_MIX_DARK else TRACK_MIX_LIGHT)
    val thumb = if (dark) lerp(scheme.onSurface, Color.White, 0.2f) else Color.White
    val check = if (dark) lerp(track, Color.Black, 0.35f) else lerp(track, scheme.onSurface, 0.6f)
    // Off: a soft mid-tone outline and thumb rather than `outline`, which is solid
    // black (or white) in the grey palettes.
    val offInk = lerp(scheme.surfaceContainerHighest, scheme.onSurface, OFF_INK_MIX)
    return SwitchDefaults.colors(
        checkedThumbColor = thumb,
        checkedTrackColor = track,
        checkedBorderColor = track,
        checkedIconColor = check,
        uncheckedThumbColor = offInk,
        uncheckedTrackColor = scheme.surfaceContainerHighest,
        uncheckedBorderColor = offInk,
        uncheckedIconColor = scheme.surfaceContainerHighest,
    )
}

/** How far an on track moves from the raised container toward the accent. */
private const val TRACK_MIX_LIGHT = 0.38f
private const val TRACK_MIX_DARK = 0.34f

/** How far an off switch's thumb and outline move from the track toward the text colour. */
private const val OFF_INK_MIX = 0.45f
