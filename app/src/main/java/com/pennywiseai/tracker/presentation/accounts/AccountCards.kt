package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.domain.spending.CardDueStatus
import com.pennywiseai.tracker.presentation.accounts.rewards.CardTileRewardsArea
import com.pennywiseai.tracker.presentation.accounts.rewards.UtilisationRing
import com.pennywiseai.tracker.presentation.accounts.rewards.networkDisplayName
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.accountBrandName
import com.pennywiseai.tracker.ui.components.accountBrandTint
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.icons.iconax.ArchiveBook
import com.pennywiseai.tracker.ui.icons.iconax.Bag
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.Briefcase
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Eye
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Link
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.NotificationBing
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.User
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.loan
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

/**
 * The account identity card shared by bank accounts, credit cards and the live
 * preview in the editor: a tinted top zone (label, headline amount, optional
 * action menu), then a strip with the account's name,
 * masked number and avatar, then an optional [footer] zone for details and the
 * primary action.
 *
 * [isAlert] swaps the top zone for the error container (a low-balance warning);
 * [isHidden] recesses the whole card so ignored accounts read as set aside.
 * [amount] arrives already formatted in the account's own currency, so nothing
 * here ever adds amounts across currencies.
 */
@Composable
internal fun AccountCardShell(
    merchantName: String,
    label: String,
    amount: String,
    title: String,
    avatar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isHidden: Boolean = false,
    isAlert: Boolean = false,
    amountColor: Color? = null,
    menu: (@Composable () -> Unit)? = null,
    titleBadges: (@Composable RowScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val topColor = when {
        isAlert -> scheme.errorContainer
        isHidden -> scheme.surfaceContainerLow
        else -> accountBrandTint(merchantName, scheme.surfaceContainer)
    }
    val onTopColor = if (isAlert) scheme.onErrorContainer else scheme.onSurface
    val labelColor = if (isAlert) scheme.onErrorContainer else scheme.onSurfaceVariant
    val hasMenu = menu != null

    GlassCard(
        // An account whose SMS are no longer tracked steps back from the live ones,
        // as Cashiro dims a disabled row (its menu still works, to track it again).
        modifier = modifier
            .fillMaxWidth()
            .then(if (isHidden) Modifier.alpha(Dimensions.Alpha.surface) else Modifier),
        shape = MaterialTheme.shapes.extraLarge,
        tint = topColor,
        solidFillAlpha = if (isAlert) GLASS_TINTED_ALPHA else Dimensions.Glass.fillAlphaSolid,
        // Full-bleed layers: the strip reaches the card edge.
        contentPadding = Dimensions.Padding.none,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // No logo backdrop: the tiled marks sat behind the headline figure. The
            // logo avatar beside the name already says which bank (127).
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = Spacing.md,
                            end = if (hasMenu) Spacing.sm else Spacing.md,
                            top = if (hasMenu) Spacing.sm else Spacing.md,
                        )
                        .then(
                            if (hasMenu) {
                                Modifier.defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
                            } else {
                                Modifier
                            }
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isAlert) FontWeight.Medium else null,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    menu?.invoke()
                }

                // A headline, not the screen's one hero number: a list of these cards
                // in hero type made every card very tall.
                AmountText(
                    text = amount,
                    style = PennyWiseText.amountHeadline,
                    color = amountColor ?: onTopColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md),
                )

                Spacer(modifier = Modifier.height(Spacing.sm))

                // Identity strip, on the card's own fill: a second strip colour only
                // drew a seam across the card.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // Ellipsize a long name instead of pushing the badges
                                    // (and the masked number below) off-screen.
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                titleBadges?.invoke(this)
                            }
                            // The masked number sits on its own line below the name:
                            // inlining it next to a long bank name squeezed it into a
                            // per-character vertical stack. (#465)
                            // An alias equal to the bank name would repeat the title.
                            if (!subtitle.isNullOrBlank() && !subtitle.trim().equals(title.trim(), ignoreCase = true)) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    // Two lines: a card's number, product and network cut mid-word in one.
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        avatar()
                    }
                }

                if (footer != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.smd),
                        content = footer,
                    )
                }
            }
        }
    }
}

/** The small "Business" tag beside an account's name. */
@Composable
private fun BusinessBadge() {
    SubtitleTag(
        text = stringResource(R.string.manage_accounts_business_badge),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = Iconax.Briefcase,
    )
}

/**
 * The account options an account's menu offers besides its own
 * actions: net worth, hide, archive, and for a credit card its bills and annual
 * fee. Null callbacks leave their entry out.
 */
internal class AccountMenuOptions(
    val onToggleNetWorth: () -> Unit,
    val onHide: () -> Unit,
    val onArchive: () -> Unit,
    val onOpenBills: (() -> Unit)? = null,
    val onAnnualFee: (() -> Unit)? = null,
    /** Brings a hidden or archived account back; takes the place of Hide and Archive on one. */
    val onRestore: (() -> Unit)? = null,
)

/** The [AccountMenuOptions] entries, in the order every account menu shows them. */
@Composable
private fun AccountOptionMenuItems(account: AccountBalanceEntity, options: AccountMenuOptions, closeMenu: () -> Unit) {
    options.onOpenBills?.let { open ->
        AccountMenuItem(
            text = stringResource(R.string.account_options_menu_card_bills),
            icon = Iconax.Receipt1,
            onClick = {
                closeMenu()
                open()
            },
        )
    }
    options.onAnnualFee?.let { open ->
        AccountMenuItem(
            text = stringResource(R.string.account_options_menu_annual_fee),
            icon = Iconax.MedalStar,
            onClick = {
                closeMenu()
                open()
            },
        )
    }
    AccountMenuItem(
        text = stringResource(
            if (account.includeInNetWorth) R.string.account_options_menu_exclude_net_worth
            else R.string.account_options_menu_include_net_worth
        ),
        icon = Iconax.Chart2,
        onClick = {
            closeMenu()
            options.onToggleNetWorth()
        },
    )
    val restore = options.onRestore.takeUnless { account.isListed }
    if (restore != null) {
        AccountMenuItem(
            text = stringResource(R.string.account_options_restore),
            icon = Iconax.Eye,
            onClick = {
                closeMenu()
                restore()
            },
        )
        return
    }
    AccountMenuItem(
        text = stringResource(R.string.account_options_menu_hide),
        icon = Iconax.EyeSlash,
        onClick = {
            closeMenu()
            options.onHide()
        },
    )
    AccountMenuItem(
        text = stringResource(R.string.account_options_menu_archive),
        icon = Iconax.ArchiveBook,
        onClick = {
            closeMenu()
            options.onArchive()
        },
    )
}

/**
 * Every action on a bank account, wallet or loan account: the one list behind its card's
 * menu on Manage accounts and the menu on its own page. [onEdit] and [onUpdateBalance]
 * are null where a button of their own already does it.
 */
@Composable
internal fun BankAccountMenuItems(
    account: AccountBalanceEntity,
    isIgnored: Boolean,
    closeMenu: () -> Unit,
    onEdit: (() -> Unit)?,
    onViewHistory: () -> Unit,
    onToggleVisibility: () -> Unit,
    options: AccountMenuOptions?,
    onSetProfile: (Long) -> Unit,
    onRename: () -> Unit,
    onLowBalanceAlert: () -> Unit,
    onDelete: () -> Unit,
    onUpdateBalance: (() -> Unit)? = null,
) {
    val alias = account.alias?.takeIf { it.isNotBlank() }
    val isBusiness = account.profileId == ProfileEntity.BUSINESS_ID
    onEdit?.let { edit ->
        AccountMenuItem(
            text = stringResource(R.string.manage_accounts_action_edit),
            icon = Iconax.Edit2,
            onClick = {
                closeMenu()
                edit()
            },
        )
    }
    onUpdateBalance?.let { update ->
        AccountMenuItem(
            text = stringResource(R.string.manage_accounts_update_balance),
            icon = Iconax.Balance,
            onClick = {
                closeMenu()
                update()
            },
        )
    }
    AccountMenuItem(
        text = stringResource(R.string.manage_accounts_menu_history),
        icon = Iconax.History,
        onClick = {
            closeMenu()
            onViewHistory()
        },
    )
    AccountMenuItem(
        text = stringResource(
            if (isIgnored) R.string.manage_accounts_menu_show else R.string.manage_accounts_menu_hide
        ),
        icon = Iconax.Messages,
        onClick = {
            closeMenu()
            onToggleVisibility()
        },
    )
    options?.let { AccountOptionMenuItems(account, it, closeMenu) }
    AccountMenuItem(
        text = stringResource(
            if (isBusiness) {
                R.string.manage_accounts_menu_mark_personal
            } else {
                R.string.manage_accounts_menu_mark_business
            }
        ),
        icon = if (isBusiness) Iconax.User else Iconax.Briefcase,
        onClick = {
            closeMenu()
            onSetProfile(
                if (isBusiness) ProfileEntity.PERSONAL_ID else ProfileEntity.BUSINESS_ID
            )
        },
    )
    AccountMenuItem(
        text = stringResource(
            if (alias == null) {
                R.string.manage_accounts_menu_set_alias
            } else {
                R.string.manage_accounts_menu_rename
            }
        ),
        icon = Iconax.Edit2,
        onClick = {
            closeMenu()
            onRename()
        },
    )
    // Only non-credit accounts — credit cards' "low" concept is
    // available limit, not balance, so the alert (and this entry)
    // don't apply (matches the isLowBalance exclusion above). Same
    // for loans, whose balance is owed.
    if (!account.isLiability) {
        AccountMenuItem(
            text = stringResource(
                if (account.lowBalanceThreshold == null) {
                    R.string.manage_accounts_low_balance_alert
                } else {
                    R.string.manage_accounts_menu_edit_low_balance_alert
                }
            ),
            icon = Iconax.NotificationBing,
            onClick = {
                closeMenu()
                onLowBalanceAlert()
            },
        )
    }
    AccountMenuItem(
        text = stringResource(R.string.accounts_action_delete),
        icon = Iconax.Bag,
        destructive = true,
        onClick = {
            closeMenu()
            onDelete()
        },
    )
}

/** [BankAccountMenuItems] for a credit card. */
@Composable
internal fun CreditCardMenuItems(
    card: AccountBalanceEntity,
    isIgnored: Boolean,
    closeMenu: () -> Unit,
    onEdit: (() -> Unit)?,
    onViewHistory: () -> Unit,
    onToggleVisibility: () -> Unit,
    options: AccountMenuOptions?,
    onPickRewardsCard: () -> Unit,
    onStatementDay: () -> Unit,
    onDelete: () -> Unit,
    onUpdateBalance: (() -> Unit)? = null,
) {
    onEdit?.let { edit ->
        AccountMenuItem(
            text = stringResource(R.string.manage_accounts_action_edit),
            icon = Iconax.Edit2,
            onClick = {
                closeMenu()
                edit()
            },
        )
    }
    onUpdateBalance?.let { update ->
        AccountMenuItem(
            text = stringResource(R.string.manage_accounts_update_balance),
            icon = Iconax.Balance,
            onClick = {
                closeMenu()
                update()
            },
        )
    }
    AccountMenuItem(
        text = stringResource(R.string.manage_accounts_menu_history),
        icon = Iconax.History,
        onClick = {
            closeMenu()
            onViewHistory()
        },
    )
    AccountMenuItem(
        text = stringResource(
            if (isIgnored) R.string.manage_accounts_menu_show else R.string.manage_accounts_menu_hide
        ),
        icon = Iconax.Messages,
        onClick = {
            closeMenu()
            onToggleVisibility()
        },
    )
    options?.let { AccountOptionMenuItems(card, it, closeMenu) }
    AccountMenuItem(
        text = stringResource(R.string.card_picker_menu),
        icon = Iconax.Card,
        onClick = {
            closeMenu()
            onPickRewardsCard()
        },
    )
    AccountMenuItem(
        text = if (card.statementDay != null) {
            stringResource(R.string.manage_accounts_menu_statement_date, card.statementDay)
        } else {
            stringResource(R.string.manage_accounts_menu_set_statement_date)
        },
        icon = Iconax.CalendarEdit,
        onClick = {
            closeMenu()
            onStatementDay()
        },
    )
    AccountMenuItem(
        text = stringResource(R.string.accounts_action_delete),
        icon = Iconax.Bag,
        destructive = true,
        onClick = {
            closeMenu()
            onDelete()
        },
    )
}

/** The small "Not counted" tag beside the name of an account left out of net worth. */
@Composable
private fun NotCountedBadge() {
    SubtitleTag(
        text = stringResource(R.string.account_options_not_counted_badge),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The account's note under its card's identity strip, one line. */
@Composable
private fun AccountNoteLine(note: String) {
    Text(
        text = note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The eye-slash glyph that marks an ignored (hidden) account. */
@Composable
private fun IgnoredMarker() {
    Icon(
        imageVector = Iconax.EyeSlash,
        contentDescription = stringResource(R.string.manage_accounts_hidden_badge),
        modifier = Modifier.size(Dimensions.Icon.small),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun AccountItem(
    account: AccountBalanceEntity,
    linkedCards: List<CardEntity> = emptyList(),
    isHidden: Boolean,
    isUnanchored: Boolean = false,
    onToggleVisibility: () -> Unit,
    onUpdateBalance: () -> Unit,
    onViewHistory: () -> Unit,
    onUnlinkCard: (cardId: Long) -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onEditAccount: () -> Unit = {},
    onSetProfile: (Long) -> Unit = {},
    onSetAlias: (String?) -> Unit = {},
    onSetLowBalanceThreshold: (BigDecimal?) -> Unit = {},
    modifier: Modifier = Modifier,
    options: AccountMenuOptions? = null,
) {
    val isManualAccount = account.sourceType == "MANUAL"
    var showAliasDialog by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    // Low-balance alert: only for non-credit accounts with a threshold set, when the
    // current balance has fallen at or below it. (Credit cards invert this — their
    // "low" concept is available limit, not balance — so they're excluded.)
    val isLowBalance = !account.isLiability &&
        account.lowBalanceThreshold != null &&
        account.balance <= account.lowBalanceThreshold
    val alias = account.alias?.takeIf { it.isNotBlank() }
    val isBusiness = account.profileId == ProfileEntity.BUSINESS_ID
    // Resolve so the list matches Account Detail — SMS-tracked non-INR accounts
    // show their parser currency, not stored INR.
    val currencyCode = CurrencyFormatter.resolveAccountCurrency(
        sourceType = account.sourceType,
        storedCurrency = account.currency,
        bankName = account.bankName,
    )

    AccountCardShell(
        merchantName = accountBrandName(account.bankName),
        label = stringResource(
            when {
                isLowBalance -> R.string.manage_accounts_low_balance
                // A loan account's balance is what's owed (#792).
                account.isLoan -> R.string.manage_accounts_outstanding
                else -> R.string.manage_accounts_balance
            }
        ),
        amount = CurrencyFormatter.formatCurrency(account.balance, currencyCode),
        title = alias ?: account.bankName,
        subtitle = if (alias != null) {
            AccountBalanceEntity.accountLabel(account.bankName, account.accountLast4)
        } else {
            AccountBalanceEntity.accountLabel("", account.accountLast4).trim()
        },
        avatar = { AccountAvatar(account = account) },
        modifier = modifier,
        isHidden = isHidden,
        isAlert = isLowBalance,
        // What a loan still owes reads in the debt colour, as on Net worth and Loans.
        // The loan role, as Net worth's Loans figure and bar segment (212).
        amountColor = if (account.isLoan && !isLowBalance) MaterialTheme.colorScheme.loan else null,
        menu = {
            AccountMoreMenu { closeMenu ->
                BankAccountMenuItems(
                    account = account,
                    isIgnored = isHidden,
                    closeMenu = closeMenu,
                    // SMS-tracked accounts reach the edit sheet (name, currency, type)
                    // from here; manual ones have it as the primary button (#792).
                    onEdit = onEditAccount.takeUnless { isManualAccount },
                    onViewHistory = onViewHistory,
                    onToggleVisibility = onToggleVisibility,
                    options = options,
                    onSetProfile = onSetProfile,
                    onRename = { showAliasDialog = true },
                    onLowBalanceAlert = { showThresholdDialog = true },
                    onDelete = onDeleteAccount,
                )
            }
        },
        titleBadges = {
            if (isBusiness) BusinessBadge()
            if (!account.includeInNetWorth) NotCountedBadge()
            if (isHidden) IgnoredMarker()
        },
        footer = {
            account.accountNote?.takeIf { it.isNotBlank() }?.let { AccountNoteLine(it) }
            // No SMS for this account ever stated a balance, so the figure is
            // 0 ± its transactions. Point at Update Balance; it goes once set (#982).
            if (isUnanchored && !account.isLiability) {
                Surface(
                    onClick = onUpdateBalance,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.large
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Iconax.Information,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.small),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.manage_accounts_estimated_balance_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            if (linkedCards.isNotEmpty()) {
                LinkedCardsSection(linkedCards = linkedCards, onUnlinkCard = onUnlinkCard)
            }
            FilledTonalButton(onClick = if (isManualAccount) onEditAccount else onUpdateBalance) {
                Icon(
                    imageVector = if (isManualAccount) Iconax.Edit2 else Iconax.Balance,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    stringResource(
                        if (isManualAccount) {
                            R.string.manage_accounts_action_edit
                        } else {
                            R.string.manage_accounts_update_balance
                        }
                    )
                )
            }
        },
    )

    if (showAliasDialog) {
        AccountAliasDialog(
            currentAlias = account.alias,
            accountLabel = AccountBalanceEntity.accountLabel(account.bankName, account.accountLast4),
            onDismiss = { showAliasDialog = false },
            onConfirm = { newAlias ->
                onSetAlias(newAlias)
                showAliasDialog = false
            },
        )
    }

    if (showThresholdDialog) {
        LowBalanceThresholdDialog(
            currentThreshold = account.lowBalanceThreshold,
            accountLabel = AccountBalanceEntity.accountLabel(account.bankName, account.accountLast4),
            currency = currencyCode,
            currentBalance = account.balance,
            onDismiss = { showThresholdDialog = false },
            onConfirm = { threshold ->
                onSetLowBalanceThreshold(threshold)
                showThresholdDialog = false
            },
        )
    }
}

/** The debit cards tied to a bank account, as a connected block of rows. */
@Composable
private fun LinkedCardsSection(
    linkedCards: List<CardEntity>,
    onUnlinkCard: (cardId: Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = stringResource(R.string.manage_accounts_linked_cards),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
        )
        GroupedList {
            linkedCards.forEachIndexed { index, card ->
                GroupedRow(
                    position = ListItemPosition.from(index, linkedCards.size),
                    containerColor = scheme.surfaceContainer,
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.xs,
                        top = Spacing.xs,
                        bottom = Spacing.xs,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                ) {
                    Icon(
                        imageVector = Iconax.Card,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                        tint = scheme.onSurfaceVariant,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = stringResource(R.string.manage_accounts_masked_number, card.cardLast4),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                            )
                            if (!card.isActive) {
                                Text(
                                    text = stringResource(R.string.manage_accounts_card_inactive),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.error,
                                )
                            }
                        }
                        // The last time this card moved the balance, when known.
                        card.lastBalanceDate?.let { updatedAt ->
                            Text(
                                text = stringResource(
                                    R.string.manage_accounts_card_updated,
                                    updatedAt.format(AppDates.dayMonthFormatter()),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { onUnlinkCard(card.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = stringResource(R.string.manage_accounts_unlink_card),
                            modifier = Modifier.size(Dimensions.Icon.inline),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CreditCardItem(
    card: AccountBalanceEntity,
    isHidden: Boolean,
    onToggleVisibility: () -> Unit,
    onUpdateBalance: () -> Unit,
    onViewHistory: () -> Unit,
    onDeleteAccount: () -> Unit,
    onEditAccount: () -> Unit = {},
    onSetStatementDay: (Int?) -> Unit = {},
    modifier: Modifier = Modifier,
    onPickRewardsCard: () -> Unit = {},
    /** The card's reward figures, or null when it isn't linked to a rewards program. */
    rewards: CardRewards? = null,
    options: AccountMenuOptions? = null,
    /** Where the card's bill stands, as Card bills works it out. */
    dueStatus: CardDueStatus = CardDueStatus.NothingToPay,
) {
    var showStatementDayDialog by remember { mutableStateOf(false) }
    val catalogCard = rewards?.catalogCard
    val isManualAccount = card.sourceType == "MANUAL"
    val creditLimit = card.creditLimit
    val available = (creditLimit ?: BigDecimal.ZERO) - card.balance
    val utilization = if (creditLimit != null && creditLimit > BigDecimal.ZERO) {
        ((card.balance.toDouble() / creditLimit.toDouble()) * 100).toInt()
    } else {
        0
    }
    val scheme = MaterialTheme.colorScheme
    val utilizationColor = when {
        utilization > 70 -> scheme.error
        utilization > 30 -> scheme.warning
        else -> scheme.success
    }

    AccountCardShell(
        merchantName = accountBrandName(card.bankName),
        label = stringResource(R.string.manage_accounts_outstanding),
        amount = CurrencyFormatter.formatCurrency(card.balance, card.currency),
        title = card.bankName,
        // Masked card number on its own line below the name (#465), with the
        // catalog card's name and network once it is picked for rewards. The
        // digits lead, so a long product name can't push them off the end, and
        // the name drops the bank (the title) and a network it already spells out.
        subtitle = run {
            val network = catalogCard?.networks?.firstOrNull()?.let(::networkDisplayName)
            val productName = catalogCard?.name
                ?.removePrefix(card.bankName)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            listOfNotNull(
                maskedAccountDigits(card.accountLast4),
                productName,
                network?.takeUnless { productName?.contains(it, ignoreCase = true) == true },
            )
        }.joinToString(" \u00b7 "),
        avatar = { AccountAvatar(account = card) },
        modifier = modifier,
        isHidden = isHidden,
        // An outstanding balance reads in the debt colour, like a loan's; red only
        // once it is over the limit. Nothing owed stays plain.
        amountColor = when {
            creditLimit != null && card.balance > creditLimit -> scheme.error
            card.balance.signum() > 0 -> scheme.debt
            else -> null
        },
        menu = {
            AccountMoreMenu { closeMenu ->
                CreditCardMenuItems(
                    card = card,
                    isIgnored = isHidden,
                    closeMenu = closeMenu,
                    // SMS-tracked accounts reach the edit sheet (name, currency, type)
                    // from here; manual ones have it as the primary button (#792).
                    onEdit = onEditAccount.takeUnless { isManualAccount },
                    onViewHistory = onViewHistory,
                    onToggleVisibility = onToggleVisibility,
                    options = options,
                    onPickRewardsCard = onPickRewardsCard,
                    onStatementDay = { showStatementDayDialog = true },
                    onDelete = onDeleteAccount,
                )
            }
        },
        titleBadges = {
            if (!card.includeInNetWorth) NotCountedBadge()
            if (isHidden) IgnoredMarker()
        },
        footer = {
            card.accountNote?.takeIf { it.isNotBlank() }?.let { AccountNoteLine(it) }
            if (creditLimit != null) {
                // How much of the limit is in use, at a glance: a ring beside the figures.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UtilisationRing(percent = utilization, color = utilizationColor)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        // Available Credit
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.manage_accounts_available),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = Spacing.sm),
                            )
                            Text(
                                text = CurrencyFormatter.formatCurrency(available, card.currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.success,
                            )
                        }
                        // Credit Limit with Utilization
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = stringResource(R.string.manage_accounts_credit_limit),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = CurrencyFormatter.formatCurrency(creditLimit, card.currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.manage_accounts_credit_limit_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            CardTileRewardsArea(
                statementDay = card.statementDay,
                onSetStatementDay = { showStatementDayDialog = true },
                dueDay = card.cardDueDay,
                dueStatus = dueStatus,
                rewards = rewards,
                onSetUp = onPickRewardsCard,
            )

            FilledTonalButton(onClick = if (isManualAccount) onEditAccount else onUpdateBalance) {
                Icon(
                    imageVector = if (isManualAccount) Iconax.Edit2 else Iconax.Balance,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    stringResource(
                        if (isManualAccount) {
                            R.string.manage_accounts_action_edit
                        } else {
                            R.string.manage_accounts_update_balance
                        }
                    )
                )
            }
        },
    )

    if (showStatementDayDialog) {
        StatementDayPickerDialog(
            currentDay = card.statementDay,
            onDismiss = { showStatementDayDialog = false },
            onConfirm = { day ->
                onSetStatementDay(day)
                showStatementDayDialog = false
            },
        )
    }
}

/**
 * A debit card seen in SMS that is not yet tied to an account: the card's
 * identity, last known balance and the message that revealed it, with Link as
 * the primary action and Edit / Delete in the overflow menu.
 */
@Composable
internal fun OrphanedCardItem(
    card: CardEntity,
    accounts: List<AccountBalanceEntity>,
    onLinkToAccount: (String) -> Unit,
    onDeleteCard: (Long) -> Unit,
    onUpdateCard: (
        bankName: String,
        cardType: CardType,
        nickname: String?
    ) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    var showLinkDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var expandedSource by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        onClick = { expandedSource = !expandedSource },
        contentPadding = Dimensions.Padding.card,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(
                    icon = Iconax.Card,
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Text(
                        text = stringResource(
                            R.string.manage_accounts_card_identity,
                            card.bankName,
                            card.cardLast4,
                        ),
                        style = PennyWiseText.rowTitle,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (card.cardType == CardType.CREDIT) {
                                R.string.manage_accounts_unlinked_credit_card
                            } else {
                                R.string.manage_accounts_unlinked_debit_card
                            }
                        ),
                        style = PennyWiseText.rowSubtitle,
                        color = scheme.onSurfaceVariant,
                    )
                    // Show last known balance if available
                    card.lastBalance?.let { lastBalance ->
                        Text(
                            text = stringResource(
                                R.string.manage_accounts_last_balance,
                                CurrencyFormatter.formatCurrency(lastBalance, card.currency),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.primary,
                        )
                    }
                }
                AccountMoreMenu { closeMenu ->
                    AccountMenuItem(
                        text = stringResource(R.string.manage_accounts_action_edit),
                        icon = Iconax.Edit2,
                        onClick = {
                            closeMenu()
                            showEditDialog = true
                        },
                    )
                    AccountMenuItem(
                        text = stringResource(R.string.accounts_action_delete),
                        icon = Iconax.Bag,
                        destructive = true,
                        onClick = {
                            closeMenu()
                            onDeleteCard(card.id)
                        },
                    )
                }
            }

            // Show source SMS that triggered card detection
            card.lastBalanceSource?.let { source ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.surfaceContainer,
                ) {
                    Text(
                        text = if (expandedSource) {
                            stringResource(R.string.manage_accounts_card_sms, source)
                        } else {
                            stringResource(R.string.manage_accounts_card_sms_truncated, source.take(SMS_PREVIEW_CHARS))
                        },
                        modifier = Modifier.padding(Spacing.smd),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (expandedSource) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FilledTonalButton(onClick = { showLinkDialog = true }) {
                Icon(
                    imageVector = Iconax.Link,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(stringResource(R.string.manage_accounts_action_link))
            }
        }
    }

    if (showLinkDialog) {
        LinkCardDialog(
            card = card,
            accounts = accounts.filter { it.bankName == card.bankName },
            onDismiss = { showLinkDialog = false },
            onConfirm = { accountLast4 ->
                onLinkToAccount(accountLast4)
                showLinkDialog = false
            },
        )
    }

    if (showEditDialog) {
        EditCardDialog(
            card = card,
            onDismiss = { showEditDialog = false },
            onConfirm = { bankName, cardType, nickname ->
                onUpdateCard(bankName, cardType, nickname)
                showEditDialog = false
            },
        )
    }
}

/** How much of the source SMS the collapsed orphaned-card row previews. */
private const val SMS_PREVIEW_CHARS = 80
