package com.pennywiseai.tracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/**
 * Upstream's rounded field, for the form sheets taken from it: our borderless
 * tonal field ([tonalTextFieldColors]) with all four corners rounded. Pass
 * [shape] and [colors] together. Outlined fields only need `shape`.
 */
object RoundedField {
    val shape: Shape
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.shapes.large

    @Composable
    fun colors(containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow): TextFieldColors =
        tonalTextFieldColors(containerColor)
}
