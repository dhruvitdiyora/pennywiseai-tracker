package com.pennywiseai.tracker.ui.components.cards

import com.pennywiseai.tracker.data.ledger.TransferRows
import com.pennywiseai.tracker.data.ledger.countedAmount
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import android.content.res.Resources
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.contacts.LocalMerchantDisplay
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.formatAmount
import com.pennywiseai.tracker.ui.LocalNavAnimatedVisibilityScope
import com.pennywiseai.tracker.ui.LocalSharedTransitionScope
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.LocalAccountAliases
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.TINTED_CONTAINER_ALPHA
import com.pennywiseai.tracker.ui.components.legibleOn
import com.pennywiseai.tracker.ui.components.transferLegName
import com.pennywiseai.tracker.ui.effects.LocalBlurEffects
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Clock
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Graph
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.RefreshArrow01
import com.pennywiseai.tracker.ui.icons.iconax.RefreshCircle
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.sharedElementIcon
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.icons.isValidCategoryOverride
import com.pennywiseai.tracker.ui.theme.spending
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.MerchantDisplayName
import java.math.BigDecimal

/**
 * A transaction row: a 48dp leading avatar, the merchant, a line of tinted
 * metadata chips, and a trailing trend icon beside the coloured amount.
 *
 * The chip line reads `[calendar Oct 1] • [Category] [Recurring] ...`: a date
 * chip, a `•`, the category named in its own colour, then any further tags
 * (type, Business, Excluded, balance, note) as neutral-text chips. The chip
 * line never wraps (Cashiro-style one-line rows): recurring is a small icon
 * beside the category, and lower-priority chips that do not fit are dropped
 * whole rather than pushed onto a second line. A merchant with no
 * brand logo gets its category colour at low alpha with the category icon in
 * that colour. The accessible description keeps its own `·`-joined sentence
 * ("date · category · Recurring · Business · Excluded · Bal …") so the contract
 * asserted by `TransactionItemScreenshotTest` does not depend on how the chips
 * are drawn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionItem(
    transaction: TransactionEntity,
    /** The shown amount in [displayCurrency]: with [splitShare], the share converted, not the whole row. */
    convertedAmount: BigDecimal? = null,
    /** The part of a split row shown in a category-filtered list (#1192); shown instead of its amount. */
    splitShare: BigDecimal? = null,
    /** How many category splits the row has; a row in Others that is split is filed, not unsorted. */
    splitCount: Int = 0,
    displayCurrency: String? = null,
    showDate: Boolean = true,
    showTypeLabel: Boolean = true,
    listItemPosition: ListItemPosition = ListItemPosition.Single,
    profileAccountKeys: Map<Long, Set<String>> = emptyMap(),
    /** Account aliases by `accountAliasKey`, to name a transfer's other account. */
    accountAliases: Map<String, String> = LocalAccountAliases.current,
    /** The account the list is filtered to (`"${bankName}_${accountLast4}"`), if any: signs a transfer by its direction. */
    viewedAccountKey: String? = null,
    onClick: () -> Unit = {},
    /** Optional long-press handler — used for bulk-edit selection entry. */
    onLongClick: (() -> Unit)? = null,
    /** Overrides the row's container colour (e.g. for selected state). */
    containerColor: androidx.compose.ui.graphics.Color? = null,
    /**
     * Bulk-selection mode: the brand logo is swapped for a selection
     * indicator reflecting [isSelected]. Tapping still goes through [onClick].
     */
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    /**
     * Cashiro's denser Home row: a 40dp logo and 16 x 12dp insets instead of
     * the 48dp logo and 12dp insets used by the full transaction lists.
     */
    dense: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val amountColor = when (transaction.transactionType) {
        TransactionType.INCOME -> colorScheme.income
        TransactionType.EXPENSE -> containerColor
            ?.let { colorScheme.contentColorFor(it) }
            ?.takeIf { it.isSpecified }
            ?: colorScheme.spending
        TransactionType.CREDIT -> colorScheme.credit
        TransactionType.TRANSFER -> colorScheme.transfer
        TransactionType.INVESTMENT -> colorScheme.investment
    }

    // Accessibility sentence: the full date (and time) in the app's long-standing format.
    val dateTimeFormatter = remember(showDate) {
        if (showDate) AppDates.dayMonthTimeFormatter() else AppDates.pattern("h:mm a")
    }
    val dateTimeText = remember(transaction.dateTime, dateTimeFormatter) {
        transaction.dateTime.format(dateTimeFormatter)
    }
    // Date chip: a short, locale-ordered date ("Oct 1"); only the time when the
    // surrounding list already shows the day (showDate = false).
    val chipDateFormatter = remember(showDate) {
        if (showDate) AppDates.dayMonthFormatter() else AppDates.pattern("h:mm a")
    }
    val dateChipText = remember(transaction.dateTime, chipDateFormatter) {
        transaction.dateTime.format(chipDateFormatter)
    }
    // A neutral tonal chip: money hues on a date would make an income row carry a
    // red "expense" chip, and red means a problem (docs/design.md, What colour means).
    val dateChipTint = colorScheme.onSurfaceVariant

    val isEffectivelyBusiness = remember(transaction, profileAccountKeys) {
        val effectiveProfileId = transaction.profileId ?: run {
            if (transaction.bankName != null && transaction.accountNumber != null) {
                val key = "${transaction.bankName}_${transaction.accountNumber}"
                profileAccountKeys.entries.firstOrNull { (_, keys) -> keys.contains(key) }?.key
            } else null
        }
        effectiveProfileId == ProfileEntity.BUSINESS_ID
    }

    val description = transaction.description?.takeIf { it.isNotBlank() }?.let(CurrencyFormatter::maskAmountsIn)
    val resources = LocalContext.current.resources
    val unsorted = transaction.needsCategory(splitCount)
    val categoryText = when {
        unsorted -> resources.getString(R.string.home_section_unsorted)
        splitCount > 0 && isUnsortedCategory(transaction.category) ->
            resources.getQuantityString(R.plurals.txn_detail_split_categories, splitCount, splitCount)
        else -> categoryLabel(transaction.category)
    }
    val transferTitle = remember(transaction, accountAliases) {
        transferTitleOverride(transaction, resources, accountAliases)
    }
    // The part of a split row shown in a category-filtered list (#1192), named first.
    val splitLabel = splitShare?.let { stringResource(R.string.txn_item_tag_split_of, transaction.formatAmount()) }
    val creditLabel = stringResource(R.string.txn_item_tag_credit)
    val transferLabel = stringResource(R.string.txn_item_tag_transfer)
    val investmentLabel = stringResource(R.string.txn_item_tag_investment)
    val recurringLabel = stringResource(R.string.txn_item_tag_recurring)
    val businessLabel = stringResource(R.string.txn_item_tag_business)
    // Mark rows the user excluded from analytics so it's visible in the
    // list which ones are skipped by spending stats (#451).
    val excludedLabel = stringResource(R.string.txn_item_tag_excluded)
    val reimbursementLabel = when (transaction.reimbursementStatus) {
        ReimbursementStatus.PENDING -> stringResource(R.string.txn_item_tag_reimbursable)
        ReimbursementStatus.REIMBURSED -> stringResource(R.string.txn_item_tag_reimbursed)
        null -> null
    }
    // A refund listed among a category's spending says why an income row is there.
    val refundLabel = if (
        transaction.transactionType == TransactionType.INCOME &&
        transaction.budgetImpactType == BudgetImpactType.DEDUCT_SPENT
    ) {
        stringResource(R.string.txn_detail_budget_impact_refund)
    } else {
        null
    }
    val typeLabel = if (showTypeLabel) {
        when (transaction.transactionType) {
            TransactionType.CREDIT -> creditLabel
            TransactionType.TRANSFER -> transferLabel.takeIf { transferTitle == null }
            TransactionType.INVESTMENT -> investmentLabel
            TransactionType.INCOME, TransactionType.EXPENSE -> null
        }
    } else {
        null
    }
    // The SMS's stated balance is its own account's: not shown in the other side's list (#1598).
    val balanceAfterText = transaction.balanceAfter?.takeIf { TransferRows.balanceAfterBelongsTo(transaction, viewedAccountKey) }?.let { balance ->
        stringResource(
            R.string.txn_item_balance_after,
            CurrencyFormatter.formatCurrency(balance, transaction.currency),
        )
    }

    // Accessibility sentence (also the contract the screenshot test asserts).
    // It mirrors, in order, the chips drawn below.
    val subtitle = buildList {
        splitLabel?.let(::add)
        add(dateTimeText)
        add(categoryText)
        typeLabel?.let(::add)
        refundLabel?.let(::add)
        if (transaction.isRecurring) add(recurringLabel)
        if (isEffectivelyBusiness) add(businessLabel)
        if (transaction.excludedFromAnalytics) add(excludedLabel)
        reimbursementLabel?.let(::add)
        balanceAfterText?.let(::add)
        description?.let(::add)
    }.joinToString(" · ")

    val colors = MaterialTheme.colorScheme
    // The category colour (the user's own if they set one) names the category on
    // its chip; nudged only when it would not read on the row's own background.
    val rowBackground = containerColor ?: colors.surfaceContainerLow
    val categoryColor = CategoryMapping.colorFor(transaction.category)
    // Measured against the chip as drawn (its tint composited over the row).
    val categoryTextColor = remember(categoryColor, rowBackground, colors.onSurface) {
        categoryColor.legibleOn(
            background = categoryColor.copy(alpha = TINTED_CONTAINER_ALPHA).compositeOver(rowBackground),
            towards = colors.onSurface,
            minContrast = CHIP_TEXT_MIN_CONTRAST,
        )
    }
    // Neutral chip text is measured against the chip as actually drawn (its
    // tint washed over the row). On a selected row the container is a tonal
    // primary, so the default onSurfaceVariant can sink into a same-hue chip;
    // nudge it toward the container's own content colour until it reads.
    val chipTextTowards = if (containerColor != null) {
        contentColorFor(rowBackground).takeIf { it != Color.Unspecified } ?: colors.onSurface
    } else {
        colors.onSurface
    }
    fun chipText(tint: Color): Color =
        colors.onSurfaceVariant.legibleOn(
            background = tint.copy(alpha = TINTED_CONTAINER_ALPHA).compositeOver(rowBackground),
            towards = chipTextTowards,
            minContrast = CHIP_TEXT_MIN_CONTRAST,
        )
    val dateChipTextColor = remember(dateChipTint, rowBackground, chipTextTowards, colors.onSurfaceVariant) {
        chipText(dateChipTint)
    }

    val amountPrefix = remember(transaction, viewedAccountKey) {
        when (transaction.transactionType) {
            TransactionType.INCOME -> "+"
            TransactionType.EXPENSE, TransactionType.CREDIT, TransactionType.INVESTMENT -> "-"
            TransactionType.TRANSFER -> TransferRows.transferSign(transaction, viewedAccountKey)
        }
    }

    val nativeAmount = splitShare?.let { CurrencyFormatter.formatCurrency(it, transaction.currency) }
        ?: transaction.formatAmount()
    val formattedAmount = if (convertedAmount != null && displayCurrency != null) {
        CurrencyFormatter.formatCurrency(convertedAmount, displayCurrency)
    } else {
        nativeAmount
    }

    // Money back (#1525), in the row's own currency; not on a split share. A purchase shows what it
    // comes to once its money back comes off; money received shows what of it still counts as income.
    val afterMoneyBack = when {
        splitShare != null -> null
        transaction.transactionType == TransactionType.INCOME -> transaction.refundLinkedTotal?.let {
            stringResource(
                R.string.money_back_left_as_income,
                CurrencyFormatter.signed("+", CurrencyFormatter.formatCurrency((transaction.amount - it).max(BigDecimal.ZERO), transaction.currency))
            )
        }
        else -> transaction.refundedTotal?.let {
            stringResource(
                R.string.money_back_after_refunds,
                CurrencyFormatter.formatCurrency((transaction.amount - it).max(BigDecimal.ZERO), transaction.currency)
            )
        }
    }

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalNavAnimatedVisibilityScope.current
    val merchantDisplay = LocalMerchantDisplay.current

    // Some parsers capture SMS boilerplate ("Not you? Call ...") as the
    // merchant; show the bank or a neutral label instead (display only).
    val unknownMerchantLabel = stringResource(R.string.txn_item_unknown_merchant)
    val merchantTitle = if (
        transaction.merchantName.isBlank() ||
        MerchantDisplayName.looksLikeSmsBody(transaction.merchantName)
    ) {
        MerchantDisplayName.titleFor(transaction.merchantName, transaction.bankName, unknownMerchantLabel)
    } else {
        merchantDisplay(transaction.merchantName) ?: transaction.merchantName
    }

    // Cashiro's frosted-glass material (GlassCard.kt) on every row; a selected
    // row keeps its tonal tint as the glass fill.
    val rowShape = listItemPosition.toShape()

    // For a paired self-transfer row, the event ("Transfer → 9999" /
    // "Transfer from 1234") is more informative than the merchant name (often
    // the user's own contact name), and stops the two legs from looking like
    // duplicate rows in the list. Falls back to merchant otherwise.
    ListItemCardV2(
        title = transferTitle ?: merchantTitle,
        subtitle = subtitle,
        subtitleContent = {
            // One line only: with maxLines = 1 FlowRow drops whole chips that do
            // not fit instead of wrapping the row onto a second line. Chips are
            // ordered by priority; the accessible subtitle still lists them all.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
                maxLines = 1,
            ) {
                // Why the amount is not the whole payment's: first, so it is never dropped,
                // and instead of the row's own category, which isn't the one filtered by.
                splitLabel?.let {
                    SubtitleTag(text = it, color = colors.onSurfaceVariant, textColor = chipText(colors.onSurfaceVariant))
                }
                // Date, category and the recurring glyph travel together so they
                // are never dropped and the dot is never stranded.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    SubtitleTag(
                        text = dateChipText,
                        color = dateChipTint,
                        textColor = dateChipTextColor,
                        icon = if (showDate) Iconax.Calendar else Iconax.Clock,
                    )
                    if (splitLabel == null) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            // Full-strength muted role: an alpha on onSurfaceVariant
                            // drops the separator below the contrast floor.
                            color = colors.onSurfaceVariant,
                        )
                        // A grey category colour ("Others") only dulled the text: such a
                        // chip takes the date chip's neutral look, which reads clearly.
                        val neutralCategory = unsorted || maxOf(categoryColor.red, categoryColor.green, categoryColor.blue) -
                            minOf(categoryColor.red, categoryColor.green, categoryColor.blue) < GREY_CHROMA
                        SubtitleTag(
                            text = categoryText,
                            color = if (neutralCategory) dateChipTint else categoryColor,
                            textColor = if (neutralCategory) dateChipTextColor else categoryTextColor,
                        )
                    }
                    if (transaction.isRecurring) {
                        RecurringGlyph(tint = colors.primary)
                    }
                }
                // Credit is already marked by the card icon beside the amount, so
                // its chip is left out to keep the row on one line (Cashiro-style);
                // the accessible subtitle still says it.
                typeLabel
                    ?.takeIf { transaction.transactionType != TransactionType.CREDIT }
                    ?.let { SubtitleTag(text = it, color = amountColor, textColor = chipText(amountColor)) }
                refundLabel?.let { SubtitleTag(text = it, color = amountColor, textColor = chipText(amountColor)) }
                if (isEffectivelyBusiness) {
                    SubtitleTag(
                        text = businessLabel,
                        color = colors.tertiary,
                        textColor = chipText(colors.tertiary),
                    )
                }
                if (transaction.excludedFromAnalytics) {
                    SubtitleTag(
                        text = excludedLabel,
                        color = colors.onSurfaceVariant,
                        textColor = chipText(colors.onSurfaceVariant),
                    )
                }
                reimbursementLabel?.let {
                    SubtitleTag(text = it, color = colors.tertiary, textColor = chipText(colors.tertiary))
                }
                balanceAfterText?.let {
                    SubtitleTag(text = it, color = colors.secondary, textColor = chipText(colors.secondary))
                }
                description?.let {
                    SubtitleTag(
                        text = it,
                        color = colors.onSurfaceVariant,
                        textColor = chipText(colors.onSurfaceVariant),
                        icon = Iconax.DocumentText2,
                    )
                }
            }
        },
        amount = CurrencyFormatter.signed(amountPrefix, formattedAmount),
        amountColor = amountColor,
        shape = rowShape,
        contentPadding = Dimensions.Padding.cardCompact,
        contentPaddingValues = if (dense) DenseRowPadding else null,
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        onLongClick = onLongClick,
        // The glass surface below paints the row (solid fill); the card
        // itself stays clear so its ripple lands on the glass.
        containerColor = Color.Transparent,
        modifier = modifier.glassSurface(
            shape = rowShape,
            blurEffects = LocalBlurEffects.current,
            tint = rowBackground,
        ).then(
            // The grey fill alone is hard to tell from the other glass rows.
            if (isSelected) Modifier.border(Dimensions.Glass.selectedRimWidth, MaterialTheme.colorScheme.primary, rowShape) else Modifier
        ),
        leadingContent = {
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .size(if (dense) Dimensions.Icon.list else Dimensions.Icon.avatarLarge)
                        .semantics { selected = isSelected },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isSelected) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.medium),
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    )
                }
            } else {
                val iconModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                    with(sharedTransitionScope) {
                        sharedElementIcon(
                            key = "brand_icon_${transaction.id}",
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                } else {
                    Modifier
                }
                val avatarSize = if (dense) Dimensions.Icon.list else Dimensions.Icon.avatarLarge
                // BrandIcon decides logo vs category icon vs the user's emoji: a real
                // brand logo on its brand-coloured cookie, every other merchant on the
                // shared category tile, the same avatar the rest of the app draws.
                BrandIcon(
                    merchantName = transaction.merchantName,
                    modifier = iconModifier,
                    size = avatarSize,
                    showBackground = true,
                    category = transaction.category
                )
            }
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                // Decorative: the sign, colour and type label already carry the
                // direction, so the glyph adds no announcement of its own.
                Icon(
                    imageVector = transactionTypeIcon(transaction.transactionType),
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                    tint = amountColor,
                )
                if (convertedAmount != null && displayCurrency != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        AmountText(
                            text = CurrencyFormatter.signed(amountPrefix, CurrencyFormatter.formatCurrency(convertedAmount, displayCurrency)),
                            style = PennyWiseText.amountRow,
                            color = amountColor,
                            minFontSize = PennyWiseText.amountSmall.fontSize
                        )
                        AmountText(
                            text = "($nativeAmount)",
                            style = PennyWiseText.amountSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        afterMoneyBack?.let { MoneyBackChip(it) }
                    }
                } else if (afterMoneyBack != null) {
                    // Money back (#1525): the amount, struck through and greyed, over what it comes to now.
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        AmountText(
                            text = CurrencyFormatter.signed(amountPrefix, formattedAmount),
                            style = PennyWiseText.amountRow.copy(textDecoration = TextDecoration.LineThrough),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minFontSize = PennyWiseText.amountSmall.fontSize
                        )
                        MoneyBackChip(afterMoneyBack)
                    }
                } else {
                    AmountText(
                        text = CurrencyFormatter.signed(amountPrefix, formattedAmount),
                        style = PennyWiseText.amountRow,
                        color = amountColor,
                        minFontSize = PennyWiseText.amountSmall.fontSize
                    )
                }
            }
        }
    )
}

/**
 * Compact recurring marker: a tiny repeat glyph in a tinted circle, used in place
 * of a "Recurring" text chip so the row stays on one line. Decorative — the row's
 * accessible subtitle already says "Recurring".
 */
@Composable
private fun RecurringGlyph(tint: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = TINTED_CONTAINER_ALPHA))
            .padding(Spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Iconax.RefreshCircle,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.tiny),
            tint = tint,
        )
    }
}

/** WCAG AA for small text: chip labels are labelSmall. */
private const val CHIP_TEXT_MIN_CONTRAST = 4.5f

/** Channel spread under which a category colour reads as grey. */
private const val GREY_CHROMA = 0.08f

/** The glyph shown beside a row's amount, by transaction type. */
private fun transactionTypeIcon(type: TransactionType): ImageVector = when (type) {
    TransactionType.INCOME -> Iconax.ImportArrow01
    TransactionType.EXPENSE -> Iconax.ExportArrow01
    TransactionType.CREDIT -> Iconax.Card
    TransactionType.TRANSFER -> Iconax.Transfer
    TransactionType.INVESTMENT -> Iconax.Graph
}

/**
 * For TRANSFER rows that have `fromAccount` and `toAccount` populated,
 * synthesise a title that describes the event (which leg + the other
 * account's name) rather than the merchant. Returns null for any other
 * row, in which case the default merchant-as-title rendering wins.
 */
private fun transferTitleOverride(
    transaction: TransactionEntity,
    resources: Resources,
    aliases: Map<String, String>,
): String? {
    if (transaction.transactionType != TransactionType.TRANSFER) return null
    val mine = transaction.accountNumber
    val from = transaction.fromAccount
    val to = transaction.toAccount
    // Name the other account as the user does: its alias, else bank and real digits.
    // A placeholder code ("S025") is never shown as digits; with nothing to name,
    // the row keeps its merchant title.
    val toLabel = transferLegName(transaction.toBankName, to, aliases)
    val fromLabel = transferLegName(transaction.fromBankName, from, aliases)
    fun towards(label: String?) = label?.let { resources.getString(R.string.txn_item_transfer_to, it) }
    fun awayFrom(label: String?) = label?.let { resources.getString(R.string.txn_item_transfer_from, it) }
    return when {
        from != null && to != null && mine == from -> towards(toLabel)
        from != null && to != null && mine == to -> awayFrom(fromLabel)
        to != null && mine != to -> towards(toLabel)
        from != null && mine != from -> awayFrom(fromLabel)
        else -> null
    }
}

/** Cashiro's Home row insets (`ListItem`: 16dp horizontal, 12dp vertical). */
private val DenseRowPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.smd)

/**
 * [isUnsortedCategory] for a whole row. One that counts for nothing (kept out of totals,
 * or lent or borrowed in full) isn't asked about, as on Home's "Needs a category" card.
 */
fun TransactionEntity.needsCategory(splitCount: Int = 0): Boolean =
    splitCount == 0 && isUnsortedCategory(category) && countedAmount().signum() > 0

/**
 * Whether the row still needs a category: blank, the legacy "Uncategorized" sentinel
 * ([isValidCategoryOverride]), or Others, where SMS rows land when nothing matched.
 * Others is the set Home's "Needs a category" count walks, so the row says the same
 * (upstream #1370).
 * ponytail: matches Others by its built-in name; a user who renamed Others keeps the
 * count on Home but not this label.
 */
fun isUnsortedCategory(category: String): Boolean =
    !category.isValidCategoryOverride() || category.equals("Others", ignoreCase = true)

/** "↩ ₹550 after refunds", or "↩ +₹150 left as income" on money received (#1525). */
@Composable
private fun MoneyBackChip(label: String) {
    // Our neutral tag colours (as the date tag), readable in both themes.
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.material3.Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Icon(
                imageVector = Iconax.RefreshArrow01,
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.tiny),
                tint = ink
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
