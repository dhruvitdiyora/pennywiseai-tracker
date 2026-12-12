package com.pennywiseai.tracker.ui.icons.iconax

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Sign out: an arrow leaving an open frame, drawn to match the Iconsax outline set (1.5 strokes, round ends). */
val Iconax.Logout: ImageVector
    get() {
        _Logout?.let { return it }
        return ImageVector.Builder(
            name = "Logout",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            addPath(
                pathData = addPathNodes(
                    "M15.24 22.27h-.13c-4.44 0-6.58-1.75-6.95-5.67a.75.75 0 0 1 .68-.82.75.75 0 0 1 .82.68c.29 3.14 1.77 4.31 5.46 4.31h.13c4.07 0 5.51-1.44 5.51-5.51V8.74c0-4.07-1.44-5.51-5.51-5.51h-.13c-3.71 0-5.19 1.19-5.46 4.39a.76.76 0 0 1-.82.68.75.75 0 0 1-.69-.81c.34-3.98 2.49-5.76 6.96-5.76h.13c4.91 0 7.01 2.1 7.01 7.01v6.52c0 4.91-2.1 7.01-7.01 7.01Z"
                ),
                fill = SolidColor(Color.White)
            )
            addPath(
                pathData = addPathNodes(
                    "M15 12.75H3.62a.75.75 0 0 1-.75-.75.75.75 0 0 1 .75-.75H15a.75.75 0 0 1 .75.75.75.75 0 0 1-.75.75Z"
                ),
                fill = SolidColor(Color.White)
            )
            addPath(
                pathData = addPathNodes(
                    "M5.85 16.1a.74.74 0 0 1-.53-.22l-3.35-3.35a.754.754 0 0 1 0-1.06l3.35-3.35a.754.754 0 0 1 1.06 0c.29.29.29.77 0 1.06L3.56 12l2.82 2.82c.29.29.29.77 0 1.06-.14.15-.34.22-.53.22Z"
                ),
                fill = SolidColor(Color.White)
            )
        }.build().also { _Logout = it }
    }

@Suppress("ObjectPropertyName")
private var _Logout: ImageVector? = null
