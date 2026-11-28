package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.accountBrandName
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.identityFill
import com.pennywiseai.tracker.ui.components.initialsInk
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.WalletMinus
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.loan
import com.pennywiseai.tracker.utils.CurrencyFormatter

/*
 * Small pieces shared by the Manage Accounts list, its editor sheets and the
 * Add Account screen, so the accounts screens read as one Cashiro-style family
 * instead of each re-declaring its own avatar, menu and tonal field.
 */

/** Seeds a nameless cash wallet's identity hue, so every such wallet shares one. */
private const val CASH_IDENTITY_SEED = "Cash"

/**
 * The avatar of an account: the icon the user chose for it, else the bank's
 * logo, or a wallet glyph for a manually tracked cash account (which has no
 * bank to show). A loan account whose lender has no logo gets a loan glyph
 * instead of the generic bank fallback.
 */
@Composable
internal fun AccountAvatar(
    account: AccountBalanceEntity,
    modifier: Modifier = Modifier,
    size: Dp = Dimensions.Icon.avatarLarge,
) {
    AccountAvatar(
        bankName = account.bankName,
        isCash = account.getAccountType() == AccountType.CASH,
        isLoan = account.isLoan,
        modifier = modifier,
        size = size,
        icon = account.accountIcon,
    )
}

/** [AccountAvatar] for an account that is not saved yet (the editor's live preview). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccountAvatar(
    bankName: String,
    isCash: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = Dimensions.Icon.avatarLarge,
    isLoan: Boolean = false,
    /** The account's chosen icon ([AccountIcons]); null or unknown falls back. */
    icon: String? = null,
) {
    if (AccountIconAvatar(icon, modifier, size, bankName.ifBlank { null })) return
    // "Shopping Axis" finds the Axis Bank logo, as its sibling "Axis Bank" card does.
    val logoName = accountBrandName(bankName)
    if (isLoan && BrandIcons.getIconResource(logoName) == null) {
        // The same glyph as the Loan type chip, on a tonal circle like cash.
        Box(
            modifier = modifier
                .size(size)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.loan.copy(alpha = Dimensions.Alpha.tonalIconContainer)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Iconax.WalletMinus,
                contentDescription = bankName.ifBlank { null },
                modifier = Modifier.size(Dimensions.Icon.medium),
                // The loan colour, as the loan's outstanding figure and Net worth.
                tint = MaterialTheme.colorScheme.loan,
            )
        }
    } else if (isCash) {
        // The wallet's own identity hue, as the initials avatars around it: the
        // primaryContainer fill was a light-grey disc in dark and a near-black one
        // in light under a monochrome palette, glaring among the coloured avatars.
        val fill = identityFill(bankName.ifBlank { CASH_IDENTITY_SEED })
        Box(
            modifier = modifier
                .size(size)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(fill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Iconax.WalletMoney,
                contentDescription = bankName,
                modifier = Modifier.size(Dimensions.Icon.medium),
                tint = initialsInk(fill),
            )
        }
    } else if (bankName.isNotBlank() && BrandIcons.getIconResource(logoName) == null) {
        // An unknown bank: its own initials, not the generic "Others" glyph.
        IdentityAvatar(
            name = bankName,
            modifier = modifier.semantics { contentDescription = bankName },
            size = size,
        )
    } else {
        BrandIcon(
            merchantName = logoName,
            modifier = modifier,
            size = size,
            showBackground = true,
        )
    }
}

/**
 * The round "more" button that opens an account's action menu. The disc uses
 * the plain surface colour so it stays visible on a `surfaceContainer` card.
 * [content] receives a callback that closes the menu.
 */
@Composable
internal fun AccountMoreMenu(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(closeMenu: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = stringResource(R.string.manage_accounts_more_options),
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
        }
        PennyWiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            content { expanded = false }
        }
    }
}

/** One entry of an [AccountMoreMenu]; [destructive] paints it in the error colour. */
@Composable
internal fun AccountMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.medium),
                tint = if (destructive) scheme.error else scheme.onSurfaceVariant,
            )
        },
        colors = if (destructive) {
            MenuDefaults.itemColors(textColor = scheme.error)
        } else {
            MenuDefaults.itemColors()
        },
    )
}

/**
 * A tonal, rounded row that looks like a field but opens something else (the
 * currency list) or only displays a value (a locked account number). [position]
 * gives it the grouped-list corners so it can sit in a stack of fields.
 */
@Composable
internal fun AccountPickerField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    position: ListItemPosition = ListItemPosition.Single,
    leadingIcon: ImageVector? = null,
    leadingIconDescription: String? = null,
    trailingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = position.toShape(),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    }
                )
                .defaultMinSize(minHeight = Dimensions.Component.listItemMinHeight)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = leadingIconDescription,
                    modifier = Modifier.size(Dimensions.Icon.medium),
                    tint = scheme.onSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    // The unfocused label colour of the text fields it stands beside.
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
            }
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The text shown for a currency in a picker: "INR  ₹". */
internal fun currencyDisplay(code: String): String =
    "$code  ${CurrencyFormatter.getCurrencySymbol(code)}"

/**
 * One selectable row of a pick-one list (currencies, merge targets): tonal when
 * idle, primary container when [selected]. The row itself carries the selected
 * semantics, so assistive tech announces the state on the control that is
 * tapped. [content] receives the title and supporting text colours that read on
 * the row's current container.
 */
@Composable
internal fun AccountChoiceRow(
    selected: Boolean,
    onClick: () -> Unit,
    position: ListItemPosition,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.(titleColor: Color, supportingColor: Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = position.toShape(),
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                content(scheme.onPrimaryContainer, scheme.onPrimaryContainer)
            } else {
                content(scheme.onSurface, scheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A bottom sheet listing every supported currency, with the current one
 * marked. Picking a row reports it and leaves closing the sheet to the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountCurrencySheet(
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currencies = remember { CurrencyFormatter.getSupportedCurrencies().sorted() }

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
            item(key = "title") {
                Text(
                    text = stringResource(R.string.account_editor_currency_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.md),
                )
            }
            itemsIndexed(currencies, key = { _, code -> code }) { index, code ->
                val isSelected = code == selected
                AccountChoiceRow(
                    selected = isSelected,
                    onClick = { onSelect(code) },
                    position = ListItemPosition.from(index, currencies.size),
                ) { titleColor, supportingColor ->
                    Text(
                        text = code,
                        modifier = Modifier.weight(1f),
                        style = PennyWiseText.rowTitle,
                        color = titleColor,
                    )
                    Text(
                        text = CurrencyFormatter.getCurrencySymbol(code),
                        style = MaterialTheme.typography.bodyLarge,
                        color = supportingColor,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.inline),
                            tint = titleColor,
                        )
                    }
                }
            }
        }
    }
}
