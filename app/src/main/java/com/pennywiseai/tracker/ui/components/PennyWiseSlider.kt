package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import com.pennywiseai.tracker.ui.theme.Dimensions

/*
 * The app's slider look: a medium theme-coloured track (a softened `primary` filled,
 * a `secondaryContainer` remainder, no stop dots) and a tall upright bar handle in
 * full `primary` with a gap either side, so the handles stand out from the track.
 * A solid `primary` track was a white (dark) or black (light) slab under a
 * monochrome palette, with the handles lost against it.
 */

/** How strongly the filled part of the track shows `primary`; the handles keep it whole. */
private const val ACTIVE_TRACK_ALPHA = 0.5f

/** The slider colours: theme-tinted active and inactive track, `primary` handle. */
@Composable
fun pennyWiseSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = ACTIVE_TRACK_ALPHA),
    inactiveTrackColor = MaterialTheme.colorScheme.secondaryContainer,
    activeTickColor = MaterialTheme.colorScheme.onPrimary,
    inactiveTickColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

private val ThumbSize: DpSize
    get() = DpSize(Dimensions.Component.sliderThumbWidth, Dimensions.Component.sliderThumbHeight)

/**
 * A range slider in the app's style (see the top of this file). Same contract as
 * Material's [RangeSlider]; use it for every two-handle range (the Filters amount range).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PennyWiseRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = pennyWiseSliderColors()
    val startInteraction = remember { MutableInteractionSource() }
    val endInteraction = remember { MutableInteractionSource() }
    val state = remember(valueRange, steps) {
        RangeSliderState(value.start, value.endInclusive, steps, valueRange)
    }
    // The caller owns the value: follow it (typed min / max fields move the thumbs).
    SideEffect {
        state.startValue = value.start
        state.endValue = value.endInclusive
    }
    RangeSlider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        startThumbInteractionSource = startInteraction,
        endThumbInteractionSource = endInteraction,
        startThumb = {
            SliderDefaults.Thumb(
                interactionSource = startInteraction,
                colors = colors,
                enabled = enabled,
                thumbSize = ThumbSize,
            )
        },
        endThumb = {
            SliderDefaults.Thumb(
                interactionSource = endInteraction,
                colors = colors,
                enabled = enabled,
                thumbSize = ThumbSize,
            )
        },
        track = { rangeState ->
            SliderDefaults.Track(
                rangeSliderState = rangeState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimensions.Component.sliderTrackHeight),
                enabled = enabled,
                colors = colors,
                drawStopIndicator = null,
                thumbTrackGapSize = Dimensions.Component.sliderThumbGap,
            )
        },
    )
}

/** A single-value slider in the app's style; same contract as Material's [Slider]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PennyWiseSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = pennyWiseSliderColors()
    val interaction = remember { MutableInteractionSource() }
    val state = remember(valueRange, steps) {
        SliderState(value, steps, valueRange)
    }
    SideEffect { state.value = value }
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interaction,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interaction,
                colors = colors,
                enabled = enabled,
                thumbSize = ThumbSize,
            )
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimensions.Component.sliderTrackHeight),
                enabled = enabled,
                colors = colors,
                drawStopIndicator = null,
                thumbTrackGapSize = Dimensions.Component.sliderThumbGap,
            )
        },
    )
}
