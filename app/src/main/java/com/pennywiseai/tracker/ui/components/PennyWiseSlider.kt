package com.pennywiseai.tracker.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.theme.Dimensions

/*
 * The app's slider look: a medium theme-coloured track (a softened `primary` filled,
 * a `secondaryContainer` remainder, no stop dots) and a round handle - a `primary`
 * disc ringed in the surface colour, with a soft shadow - that grows a little while
 * dragged. Material 3 Expressive's thin upright bar read as a stray white (dark) or
 * black (light) line under the monochrome palette, not as something to grab.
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

/**
 * The round handle: a `primary` disc with a surface-coloured ring so it stands off
 * the track, and a soft shadow. It grows slightly while pressed or dragged.
 */
@Composable
fun PennyWiseSliderThumb(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val active = pressed || dragged
    val size by animateDpAsState(
        targetValue = if (active) Dimensions.Component.sliderThumbPressedSize else Dimensions.Component.sliderThumbSize,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "slider_thumb",
    )
    val fill = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Box(
        modifier = modifier
            .size(Dimensions.Component.sliderThumbPressedSize)
            .hoverable(interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .shadow(elevation = if (enabled) 2.dp else 0.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(fill)
                .border(Dimensions.Component.sliderThumbRing, MaterialTheme.colorScheme.surface, CircleShape)
        )
    }
}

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
            PennyWiseSliderThumb(interactionSource = startInteraction, enabled = enabled)
        },
        endThumb = {
            PennyWiseSliderThumb(interactionSource = endInteraction, enabled = enabled)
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
                // The round handle sits on the track; no cut-out gap around it.
                thumbTrackGapSize = 0.dp,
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
            PennyWiseSliderThumb(interactionSource = interaction, enabled = enabled)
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
                // The round handle sits on the track; no cut-out gap around it.
                thumbTrackGapSize = 0.dp,
            )
        },
    )
}
