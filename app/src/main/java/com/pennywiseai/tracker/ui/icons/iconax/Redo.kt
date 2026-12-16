package com.pennywiseai.tracker.ui.icons.iconax

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A redo arrow: the undo arrow mirrored (Iconax stroke style, drawn for this app). */
val Iconax.Redo: ImageVector
    get() {
        _Redo?.let { return it }
        return ImageVector.Builder(
            name = "Redo",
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
                moveTo(124f, 40f)
                lineTo(156f, 72f)
                lineTo(124f, 104f)
            }
            path(
                fill = SolidColor(Color(0xFF5E5E5E)),
                fillAlpha = 0f,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 19.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(152f, 72f)
                lineTo(76f, 72f)
                arcTo(40f, 40f, 0f, isMoreThanHalf = false, isPositiveArc = false, 76f, 152f)
                lineTo(124f, 152f)
            }
        }.build().also { _Redo = it }
    }

@Suppress("ObjectPropertyName")
private var _Redo: ImageVector? = null
