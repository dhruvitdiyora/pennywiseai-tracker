package com.pennywiseai.tracker.ui.icons.iconax

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Unpair: a chain link cut in two, drawn to match the Iconsax outline set (1.5 strokes, round ends). */
val Iconax.Unlink: ImageVector
    get() {
        _Unlink?.let { return it }
        return ImageVector.Builder(
            name = "Unlink",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            addPath(
                pathData = addPathNodes(
                    "M8.5 17.75H7c-3.17 0-5.75-2.58-5.75-5.75S3.83 6.25 7 6.25h1.5c.41 0 .75.34.75.75s-.34.75-.75.75H7c-2.34 0-4.25 1.91-4.25 4.25s1.91 4.25 4.25 4.25h1.5c.41 0 .75.34.75.75s-.34.75-.75.75Z"
                ),
                fill = SolidColor(Color.White)
            )
            addPath(
                pathData = addPathNodes(
                    "M17 17.75h-1.5c-.41 0-.75-.34-.75-.75s.34-.75.75-.75H17c2.34 0 4.25-1.91 4.25-4.25S19.34 7.75 17 7.75h-1.5c-.41 0-.75-.34-.75-.75s.34-.75.75-.75H17c3.17 0 5.75 2.58 5.75 5.75S20.17 17.75 17 17.75Z"
                ),
                fill = SolidColor(Color.White)
            )
            addPath(
                pathData = addPathNodes(
                    "M9.53 15.26 13.13 8.06A.75.75 0 0 1 14.47 8.74L10.87 15.94A.75.75 0 0 1 9.53 15.26Z"
                ),
                fill = SolidColor(Color.White)
            )
        }.build().also { _Unlink = it }
    }

@Suppress("ObjectPropertyName")
private var _Unlink: ImageVector? = null
