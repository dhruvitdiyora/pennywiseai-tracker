package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.tabular

/** An amount never shrinks below this share of its style's size (or [PennyWiseText.autoSizeFloor]). */
private const val AMOUNT_MIN_SCALE = 0.4f

/**
 * A money figure that always fits on one line: it shrinks step by step down to a
 * floor instead of wrapping mid-number or ellipsizing ("₹5,48,9…" reads as a
 * different amount). Figures are tabular, so a column of amounts lines up.
 *
 * Pass already-formatted, currency-tagged text (`CurrencyFormatter.formatCurrency(amount,
 * currency)` or the entity's `formatAmount()` / `formatBalance()`), or the privacy mask.
 * The text needs a bounded width (a weighted or fill-width slot) to shrink into.
 *
 * @param style one of the `PennyWiseText` money styles; its size is the largest step.
 * @param minFontSize the smallest step. Defaults to 40% of [style]'s size, never under
 *   [PennyWiseText.autoSizeFloor]. Past it the figure clips rather than ellipsizes.
 */
@Composable
fun AmountText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    minFontSize: TextUnit = TextUnit.Unspecified,
) {
    val maxSize = style.fontSize
    val floor = when {
        minFontSize.isSpecified -> minFontSize
        maxSize.isSpecified -> maxOf(maxSize.value * AMOUNT_MIN_SCALE, PennyWiseText.autoSizeFloor.value).sp
        else -> PennyWiseText.autoSizeFloor
    }
    Text(
        text = text,
        modifier = modifier,
        color = color.takeIf { it != Color.Unspecified } ?: style.color.takeIf { it != Color.Unspecified }
            ?: LocalContentColor.current,
        style = style.tabular(),
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        autoSize = if (maxSize.isSpecified && maxSize > floor) {
            TextAutoSize.StepBased(minFontSize = floor, maxFontSize = maxSize)
        } else {
            null
        },
    )
}
