package com.pennywiseai.tracker.ui.icons.iconax

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** An undo arrow: back along the way it came (Iconax stroke style, drawn for this app). */
val Iconax.Undo: ImageVector
    get() {
        _Undo?.let { return it }
        return ImageVector.Builder(
            name = "Undo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 192f,
            viewportHeight = 192f
        ).apply {
            path(
                fill = SolidColor(Color(0xFF5E5E5E)),
                fillAlpha = 0f,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 19.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(68f, 40f)
                lineTo(36f, 72f)
                lineTo(68f, 104f)
            }
            path(
                fill = SolidColor(Color(0xFF5E5E5E)),
                fillAlpha = 0f,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 19.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(40f, 72f)
                lineTo(116f, 72f)
                arcTo(40f, 40f, 0f, isMoreThanHalf = false, isPositiveArc = true, 116f, 152f)
                lineTo(68f, 152f)
            }
        }.build().also { _Undo = it }
    }

@Suppress("ObjectPropertyName")
private var _Undo: ImageVector? = null
