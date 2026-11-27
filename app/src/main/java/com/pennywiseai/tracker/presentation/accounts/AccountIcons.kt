package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.iconax.Bag
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.Box2
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.DollarCircle
import com.pennywiseai.tracker.ui.icons.iconax.Graph
import com.pennywiseai.tracker.ui.icons.iconax.Home
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.icons.iconax.SecuritySafe
import com.pennywiseai.tracker.ui.icons.iconax.Shop
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * An account's own icon, chosen in the editor. Stored as text on the account:
 * "brand:<name>" for a bundled logo (looked up like a bank name) or
 * "glyph:<key>" for one of [AccountIcons.glyphs]. Anything else is no icon.
 */
internal sealed interface AccountIcon {
    data class Brand(val name: String) : AccountIcon
    data class Glyph(val key: String, val vector: ImageVector) : AccountIcon
}

internal object AccountIcons {
    const val BRAND_PREFIX = "brand:"
    const val GLYPH_PREFIX = "glyph:"

    /** The small glyph set, by stored key. */
    val glyphs: List<Pair<String, ImageVector>> = listOf(
        "wallet" to Iconax.WalletMoney,
        "card" to Iconax.Card,
        "safe" to Iconax.SecuritySafe,
        "growth" to Iconax.StatusUp,
        "chart" to Iconax.Graph,
        "home" to Iconax.Home,
        "coin" to Iconax.DollarCircle,
        "balance" to Iconax.Balance,
        "shop" to Iconax.Shop,
        "bag" to Iconax.Bag,
        "medal" to Iconax.MedalStar,
        "box" to Iconax.Box2,
    )

    /** Bank, wallet and investment brands offered; only those with a bundled logo are shown. */
    val brandNames: List<String> = listOf(
        "HDFC Bank", "ICICI Bank", "SBI", "Axis Bank", "Kotak Mahindra Bank", "IDFC First Bank",
        "IndusInd Bank", "Yes Bank", "Federal Bank", "AU Bank", "Bank of Baroda", "Canara Bank",
        "Punjab National Bank", "Union Bank of India", "India Post Payments Bank", "HSBC", "Citibank",
        "American Express", "Paytm", "PhonePe", "Amazon Pay", "CRED", "Slice", "Jupiter",
        "Zerodha", "Groww", "Upstox", "Kuvera", "Paytm Money", "LIC", "ICICI Prudential",
        "HDFC Life", "SBI Life",
    )

    fun brand(name: String): String = BRAND_PREFIX + name
    fun glyph(key: String): String = GLYPH_PREFIX + key

    /** The stored value read back; null for none or anything unknown. */
    fun parse(stored: String?): AccountIcon? {
        val value = stored?.trim().orEmpty()
        return when {
            value.startsWith(BRAND_PREFIX) ->
                value.removePrefix(BRAND_PREFIX).trim().takeIf { it.isNotEmpty() }?.let { AccountIcon.Brand(it) }
            value.startsWith(GLYPH_PREFIX) -> {
                val key = value.removePrefix(GLYPH_PREFIX).trim()
                glyphs.firstOrNull { it.first == key }?.let { AccountIcon.Glyph(key, it.second) }
            }
            else -> null
        }
    }
}

/**
 * Draws [icon] as an account avatar, or returns false (drawing nothing) when
 * there is no usable icon, so the caller falls back to the bank's logo.
 */
@Composable
internal fun AccountIconAvatar(icon: String?, modifier: Modifier, size: Dp, description: String?): Boolean {
    when (val parsed = AccountIcons.parse(icon)) {
        is AccountIcon.Brand -> BrandIcon(
            merchantName = parsed.name,
            modifier = modifier,
            size = size,
            showBackground = true,
        )
        is AccountIcon.Glyph -> GlyphCircle(parsed.vector, modifier, size, description)
        null -> return false
    }
    return true
}

@Composable
private fun GlyphCircle(vector: ImageVector, modifier: Modifier, size: Dp, description: String?) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = vector,
            contentDescription = description,
            modifier = Modifier.size(Dimensions.Icon.medium),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * Picks an account's icon: the bank's own logo (no override), a brand logo, or
 * a glyph. Picking reports the stored value (null for the default) and leaves
 * closing to the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountIconSheet(
    bankName: String,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val brands = remember { AccountIcons.brandNames.filter { BrandIcons.getIconResource(it) != null } }
    val current = AccountIcons.parse(selected)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glassSheetContainerColor(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = Dimensions.Icon.avatarLarge + Spacing.md),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.dialog,
                end = Dimensions.Padding.dialog,
                bottom = Spacing.lg,
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                SheetTitle(stringResource(R.string.account_options_icon_sheet_title))
            }
            item(key = "default") {
                IconChoice(selected = current == null, onClick = { onSelect(null) }) {
                    AccountAvatar(bankName = bankName, isCash = false, size = Dimensions.Icon.avatarLarge)
                }
            }
            items(AccountIcons.glyphs, key = { "glyph-${it.first}" }) { (key, vector) ->
                IconChoice(
                    selected = (current as? AccountIcon.Glyph)?.key == key,
                    onClick = { onSelect(AccountIcons.glyph(key)) },
                ) {
                    GlyphCircle(vector, Modifier, Dimensions.Icon.avatarLarge, null)
                }
            }
            items(brands, key = { "brand-$it" }) { name ->
                IconChoice(
                    selected = (current as? AccountIcon.Brand)?.name.equals(name, ignoreCase = true),
                    onClick = { onSelect(AccountIcons.brand(name)) },
                ) {
                    BrandIcon(merchantName = name, size = Dimensions.Icon.avatarLarge, showBackground = true)
                }
            }
        }
    }
}

@Composable
private fun IconChoice(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.md),
    )
}

/**
 * Picks an account's group: none, one in use, or a new one typed in place.
 * Picking reports the name (null for none) and leaves closing to the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountGroupSheet(
    groups: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newName by remember { mutableStateOf("") }
    val choices: List<String?> = listOf<String?>(null) + groups
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glassSheetContainerColor(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.dialog,
                end = Dimensions.Padding.dialog,
                bottom = Spacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        ) {
            item(key = "title") { SheetTitle(stringResource(R.string.account_options_group_sheet_title)) }
            itemsIndexed(choices, key = { _, name -> name ?: "\u0000none" }) { index, name ->
                val isSelected = name.equals(selected?.trim()?.takeIf { it.isNotEmpty() }, ignoreCase = true)
                AccountChoiceRow(
                    selected = isSelected,
                    onClick = { onSelect(name) },
                    position = ListItemPosition.from(index, choices.size),
                ) { titleColor, _ ->
                    Text(
                        text = name ?: stringResource(R.string.account_options_group_none),
                        modifier = Modifier.weight(1f),
                        style = PennyWiseText.rowTitle,
                        color = titleColor,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.inline),
                            tint = titleColor,
                        )
                    }
                }
            }
            item(key = "new") {
                Column(
                    modifier = Modifier.padding(top = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    TonalTextField(
                        value = newName,
                        onValueChange = { newName = it.take(MAX_GROUP_NAME) },
                        label = stringResource(R.string.account_options_group_new_label),
                    )
                    FilledTonalButton(
                        onClick = { onSelect(newName.trim()) },
                        enabled = newName.isNotBlank(),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                        Text(
                            text = stringResource(R.string.account_options_group_create),
                            modifier = Modifier.padding(start = Spacing.xs),
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_GROUP_NAME = 40
