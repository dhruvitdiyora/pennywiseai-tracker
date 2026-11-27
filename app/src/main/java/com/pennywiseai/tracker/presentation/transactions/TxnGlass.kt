package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.core.graphics.toColorInt
import com.pennywiseai.tracker.ui.components.cards.glassSurface
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet

/*
 * Glass helpers for the transaction / add / share / statement screens.
 *
 * Every surface here takes the app-wide frosted-glass recipe from
 * `GlassCard.kt` (Cashiro-matching solid/blur fill, no rim); these wrappers only pin the arguments the
 * screens in this area share, so a sheet, a field and a chip can't drift apart.
 * Surfaces that live inside a screen's `hazeSource` can't blur themselves, so
 * they are solid glass (no `hazeState`) — the recipe still follows the user's
 * blur setting through [LocalBlurEffects].
 */

/** The glass recipe on any surface in this area, with the screen's blur setting. */
@Composable
internal fun Modifier.txnGlass(
    shape: Shape,
    tint: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    rimColor: Color? = null,
): Modifier = glassSurface(
    shape = shape,
    blurEffects = LocalBlurEffects.current,
    tint = tint,
    rimColor = rimColor,
)

/**
 * This area's sheet: [PennyWiseBottomSheet] (the app's one sheet) opening fully
 * expanded, with content padded above the navigation bar so no strip of scrim
 * shows below it. Kept as a thin wrapper so existing call sites don't change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TxnGlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    PennyWiseBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        showDragHandle = showDragHandle,
        contentWindowInsets = { WindowInsets.navigationBars },
        content = content,
    )
}

/**
 * The bank's brand colour, when we know it — used to tint an account chip or
 * card. `null` for an unknown bank, so callers fall back to a neutral role.
 */
internal fun bankBrandColor(bankName: String?): Color? {
    if (bankName.isNullOrBlank()) return null
    val hex = BrandIcons.getBrandColor(bankName) ?: return null
    return runCatching { Color(hex.toColorInt()) }.getOrNull()
}
