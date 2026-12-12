package com.pennywiseai.tracker.presentation.transactions

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.formatAmount
import com.pennywiseai.tracker.data.ledger.BalanceDiscrepancy
import com.pennywiseai.tracker.domain.loan.LoanMath
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.components.CategoryMenuItems
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PreferenceSwitch
import com.pennywiseai.tracker.ui.components.SelectedCategoryIcon
import com.pennywiseai.tracker.ui.components.SplitItem
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.cards.GroupedColumn
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.legibleOn
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.BrandIcons
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.icons.iconax.RefreshCircle
import com.pennywiseai.tracker.ui.icons.iconax.Share
import com.pennywiseai.tracker.ui.icons.iconax.Shop
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.icons.iconax.User
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.ui.theme.loan
import com.pennywiseai.tracker.ui.theme.spending
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

/*
 * The read-only body of the Transaction Detail screen, Cashiro-style: one
 * receipt card holding every detail as a dotted-leader row (plus tags, notes
 * and the collapsible original SMS), then the balance-mismatch card, the loan /
 * analytics switches, the receipt attachment, the split breakdown, and Share.
 */

@Composable
internal fun TxnDetailReadOnlyBody(
    transaction: TransactionEntity,
    settled: Boolean,
    primaryCurrency: String,
    convertedAmount: BigDecimal?,
    viewModel: TransactionDetailViewModel,
    splits: List<SplitItem>,
    hasSplits: Boolean,
    loan: LoanEntity?,
    /** False for a bill somebody else paid, and until that's known. */
    canMarkAsLoan: Boolean,
    onNavigateToLoanDetail: (Long) -> Unit,
    onUnmarkLoanClick: () -> Unit,
    accountProfileId: Long?,
    modifier: Modifier = Modifier,
    towardGoals: @Composable () -> Unit = {},
    splitWith: @Composable () -> Unit = {},
    whatWasThis: @Composable () -> Unit = {},
    /** The category chip: the picker, or the editor for a split row; null while unknown. */
    onCategoryClick: (() -> Unit)? = null,
) {
    val currentAlias by viewModel.currentMerchantAlias.collectAsStateWithLifecycle()
    val ruleSuggestion by viewModel.ruleSuggestion.collectAsStateWithLifecycle()
    val receiptMissing by viewModel.receiptMissing.collectAsStateWithLifecycle()
    // The reported balance is in the account's currency, which can differ from the
    // transaction's (e.g. a USD card purchase on an INR account).
    val accountCurrency by viewModel.accountCurrency.collectAsStateWithLifecycle()
    val detailTags by viewModel.transactionTags.collectAsStateWithLifecycle()
    val discrepancy by viewModel.balanceDiscrepancy.collectAsStateWithLifecycle()
    val addingAdjustment by viewModel.isAddingAdjustment.collectAsStateWithLifecycle()
    val receiptUri by viewModel.receiptUri.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val merchantTitle = txnDetailMerchantTitle(transaction, currentAlias)
    val isSplit = hasSplits && splits.isNotEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        TxnDetailReceipt(
            transaction = transaction,
            merchantTitle = merchantTitle,
            primaryCurrency = primaryCurrency,
            convertedAmount = convertedAmount,
            settled = settled
        ) {
            TxnDetailReceiptRows(
                transaction = transaction,
                primaryCurrency = primaryCurrency,
                splitCount = if (isSplit) splits.size else 0,
                tags = detailTags,
                accountProfileId = accountProfileId,
                balanceCurrency = accountCurrency ?: transaction.currency,
                onCategoryClick = onCategoryClick
            )
        }

        // After a category pick, the offer to remember it for the merchant takes the
        // slot (upstream #1370); otherwise "What was this?" asks an unclassified row.
        val suggested = ruleSuggestion
        if (suggested != null) {
            RememberCategoryRow(
                // The raw merchant: that is what the saved category is keyed on.
                text = stringResource(R.string.txn_detail_remember_prompt, transaction.merchantName, categoryLabel(suggested)),
                onRemember = viewModel::acceptRuleSuggestion,
                onNotNow = viewModel::dismissRuleSuggestion
            )
        } else {
            whatWasThis()
        }

        // Goals this transaction counts toward (#914) and who it's split with (#346).
        towardGoals()
        splitWith()

        // Bank balance vs. ledger prediction (#734/#135): surface the gap and
        // offer to record it as an untracked transaction.
        discrepancy?.let { gap ->
            var showAdjustmentSheet by rememberSaveable { mutableStateOf(false) }
            if (showAdjustmentSheet) {
                BalanceAdjustmentSheet(
                    discrepancy = gap,
                    viewModel = viewModel,
                    onDismiss = { showAdjustmentSheet = false }
                )
            }
            TxnDetailMismatchCard(
                discrepancy = gap,
                adding = addingAdjustment,
                onAdd = { showAdjustmentSheet = true }
            )
        }

        // A split bill (#346) is already on Loans, one share per person, so it
        // can't also be marked as a loan; nor can a bill somebody else paid, which
        // says "Paid by …" above.
        val showLoanRow = loan != null || (canMarkAsLoan && transaction.lentSharesTotal == null)
        // Each its own card with the page's gap, like "What was this?" above: as a
        // grouped pair they nearly touched under a wider gap.
        if (showLoanRow) {
            TxnDetailLoanRow(
                transaction = transaction,
                position = ListItemPosition.Single,
                loan = loan,
                onMark = { viewModel.showMarkAsLoanSheet() },
                onOpen = onNavigateToLoanDetail,
                onUnmark = onUnmarkLoanClick
            )
        }
        // Exclude from analytics (#451). The switch carries its own
        // semantics; the row tap is the single toggle handler.
        PreferenceSwitch(
            title = stringResource(R.string.txn_detail_exclude_analytics_title),
            subtitle = stringResource(R.string.txn_detail_exclude_analytics_subtitle),
            checked = transaction.excludedFromAnalytics,
            onCheckedChange = { viewModel.setExcludedFromAnalytics(it) },
            position = ListItemPosition.Single,
            leadingIcon = { TxnDetailIcon(Iconax.Chart2) }
        )

        receiptUri?.let { uri ->
            // A PDF opens in the phone's PDF viewer; a photo opens full screen here. With no
            // PDF viewer installed there's nothing to tap through to, so the card says so.
            val pdfIntent = remember(uri) { viewModel.pdfReceiptViewIntent() }
            var canOpen by remember(pdfIntent) { mutableStateOf(true) }
            // Asked again on each return, so a viewer installed meanwhile is picked up.
            LifecycleResumeEffect(pdfIntent) {
                canOpen = pdfIntent == null || pdfIntent.resolveActivity(context.packageManager) != null
                onPauseOrDispose { }
            }
            ReceiptAttachmentCard(
                model = uri,
                canOpen = canOpen,
                onView = {
                    if (pdfIntent == null) {
                        viewModel.showFullScreenReceipt()
                    } else {
                        try {
                            context.startActivity(pdfIntent)
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(context, R.string.txn_detail_receipt_no_pdf_app, Toast.LENGTH_SHORT).show()
                        } catch (_: SecurityException) {
                            // A viewer whose activity needs a permission we don't hold.
                            Toast.makeText(context, R.string.txn_detail_receipt_no_pdf_app, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onShare = {
                    val shareUri = viewModel.getReceiptShareUri()
                    if (shareUri == null) {
                        Toast.makeText(context, R.string.receipt_unavailable, Toast.LENGTH_SHORT).show()
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    buildReceiptShareIntent(shareUri, transaction.merchantName),
                                    context.getString(R.string.share_receipt),
                                )
                            )
                        }.onFailure {
                            Toast.makeText(context, R.string.receipt_share_failed, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        // Restored from a backup made without photos (#839): say so instead of
        // silently showing nothing.
        if (receiptUri == null && receiptMissing) {
            GroupedList {
                GroupedRow(position = ListItemPosition.Single) {
                    TxnDetailIcon(Iconax.Receipt1)
                    RowLabels(title = stringResource(R.string.txn_detail_receipt_missing), titleMaxLines = 3)
                }
            }
        }

        if (isSplit) {
            TxnDetailSplitBreakdown(splits = splits, currency = transaction.currency)
        }

        // Share a plain-text summary: merchant, amount, date and category only —
        // never account numbers or the SMS body.
        Button(
            colors = pennyWiseWideButtonColors(),
            onClick = {
                val text = context.getString(
                    R.string.txn_detail_share_text,
                    merchantTitle,
                    transaction.formatAmount(),
                    transaction.dateTime.format(AppDates.dateTimeFormatter()),
                    transaction.category
                )
                runCatching {
                    context.startActivity(
                        Intent.createChooser(
                            buildTransactionShareIntent(text, merchantTitle),
                            context.getString(R.string.txn_detail_share_chooser)
                        )
                    )
                }.onFailure {
                    Toast.makeText(context, R.string.receipt_share_failed, Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.Component.minTouchTarget)
        ) {
            Icon(
                imageVector = Iconax.Share,
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.small)
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(stringResource(R.string.txn_detail_share))
        }
    }
}

/** A plain-text ACTION_SEND for the transaction summary. */
internal fun buildTransactionShareIntent(text: String, subject: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }

// ── Receipt rows ──────────────────────────────────────────────────────────

private fun maskAccount(value: String): String =
    if (value.length > 4) "*".repeat(value.length - 4) + value.takeLast(4) else value

/** A leg on an account without a number (a Cash account is ("Cash", "")) shows its name (#913). */
private fun maskedLeg(account: String, bank: String?): String =
    if (account.isBlank()) bank ?: account else maskAccount(account)

/** Every detail of the transaction, as the receipt's dotted-leader rows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TxnDetailReceiptRows(
    transaction: TransactionEntity,
    primaryCurrency: String,
    splitCount: Int,
    tags: List<String>,
    accountProfileId: Long?,
    balanceCurrency: String = primaryCurrency,
    onCategoryClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val bankName = transaction.bankName
    val changeCategoryLabel = stringResource(R.string.txn_list_change_category)
    val fromAccount = transaction.fromAccount
    val toAccount = transaction.toAccount
    val accountNumber = transaction.accountNumber
    val balanceAfter = transaction.balanceAfter
    val reference = transaction.reference
    val smsSender = transaction.smsSender
    val description = transaction.description?.let(CurrencyFormatter::maskAmountsIn)
    val smsBody = transaction.smsBody?.let(CurrencyFormatter::maskAmountsIn)
    val effectiveProfileId = transaction.profileId ?: accountProfileId
    val isBusiness = effectiveProfileId == ProfileEntity.BUSINESS_ID

    // Type, in its semantic colour.
    val typeColor = txnDetailTypeColor(transaction.transactionType)
    val chipBackground = scheme.surfaceContainerLow
    val onSurface = scheme.onSurface
    val typeTextColor = remember(typeColor, chipBackground, onSurface) {
        typeColor.legibleOn(background = chipBackground, towards = onSurface)
    }
    TxnReceiptRow(label = stringResource(R.string.txn_detail_receipt_type)) {
        TxnReceiptChip(
            text = stringResource(transactionTypeLabel(transaction.transactionType)),
            container = typeColor.copy(alpha = Dimensions.Alpha.tonalIconContainer),
            content = typeTextColor,
            leading = { TxnReceiptChipIcon(txnDetailTypeIcon(transaction.transactionType), typeTextColor) }
        )
    }

    // Category (or the number of categories a split spreads over).
    TxnReceiptRow(label = stringResource(R.string.txn_detail_label_category)) {
        if (splitCount > 0) {
            TxnReceiptChip(
                text = pluralStringResource(R.plurals.txn_detail_split_categories, splitCount, splitCount),
                leading = { TxnReceiptChipIcon(Iconax.Category2) },
                onClick = onCategoryClick,
                onClickLabel = changeCategoryLabel
            )
        } else {
            TxnReceiptChip(
                text = categoryLabel(transaction.category),
                container = CategoryMapping.colorFor(transaction.category)
                    .copy(alpha = Dimensions.Alpha.tonalIconContainer),
                leading = { CategoryIcon(category = transaction.category, size = Dimensions.Icon.small) },
                onClick = onCategoryClick,
                onClickLabel = changeCategoryLabel
            )
        }
    }

    // Bank and account chips take the bank's brand colour (Cashiro) as a wash;
    // unknown banks stay neutral. The text stays onSurface: a dark brand colour
    // nudged toward legibility still read dim on its own wash in dark themes.
    val bankColor = remember(bankName) { bankBrandColor(bankName) }
    val bankChipContainer = bankColor?.copy(alpha = Dimensions.Alpha.tonalIconContainer)
        ?: scheme.surfaceContainerHighest
    val bankChipText = onSurface

    // Bank
    if (bankName != null) {
        TxnReceiptRow(label = stringResource(R.string.txn_detail_label_bank)) {
            TxnReceiptChip(
                text = bankName,
                container = bankChipContainer,
                content = bankChipText,
                leading = {
                    // A bank we have no logo for would borrow an unrelated
                    // category glyph from BrandIcon, so fall back to a wallet.
                    if (BrandIcons.getIconResource(bankName) != null) {
                        BrandIcon(
                            merchantName = bankName,
                            size = Dimensions.Icon.inline,
                            showBackground = true
                        )
                    } else {
                        TxnReceiptChipIcon(Iconax.Wallet3)
                    }
                }
            )
        }
    }

    // Account(s), masked to the last four digits.
    if (fromAccount != null && toAccount != null) {
        TxnReceiptRow(label = stringResource(R.string.txn_detail_label_account)) {
            TxnReceiptChip(
                text = "${maskedLeg(fromAccount, transaction.fromBankName)} → ${maskedLeg(toAccount, transaction.toBankName)}",
                container = bankChipContainer,
                content = bankChipText,
                leading = { TxnReceiptChipIcon(Iconax.Transfer, bankChipText) }
            )
        }
    } else {
        if (!accountNumber.isNullOrBlank() && fromAccount == null && toAccount == null) {
            TxnReceiptRow(label = stringResource(R.string.txn_detail_label_account)) {
                TxnReceiptChip(
                    text = maskAccount(accountNumber),
                    container = bankChipContainer,
                    content = bankChipText,
                    leading = { TxnReceiptChipIcon(Iconax.Wallet3, bankChipText) }
                )
            }
        }
        if (fromAccount != null) {
            TxnReceiptRow(label = stringResource(R.string.txn_detail_label_from)) {
                TxnReceiptChip(
                    text = maskedLeg(fromAccount, transaction.fromBankName),
                    container = bankChipContainer,
                    content = bankChipText,
                    leading = { TxnReceiptChipIcon(Iconax.Wallet3, bankChipText) }
                )
            }
        }
        if (toAccount != null) {
            TxnReceiptRow(label = stringResource(R.string.txn_detail_label_to)) {
                TxnReceiptChip(
                    text = maskedLeg(toAccount, transaction.toBankName),
                    container = bankChipContainer,
                    content = bankChipText,
                    leading = { TxnReceiptChipIcon(Iconax.Wallet3, bankChipText) }
                )
            }
        }
    }

    // Balance after the transaction, in the account's currency as before.
    if (balanceAfter != null) {
        TxnReceiptRow(label = stringResource(R.string.txn_detail_label_balance)) {
            TxnReceiptChip(
                text = CurrencyFormatter.formatCurrency(balanceAfter, balanceCurrency),
                leading = { TxnReceiptChipIcon(Iconax.WalletMoney) }
            )
        }
    }

    // Classification
    TxnReceiptRow(label = stringResource(R.string.txn_detail_label_classification)) {
        TxnReceiptChip(
            text = stringResource(
                if (isBusiness) R.string.txn_detail_business else R.string.txn_detail_personal
            ),
            leading = {
                TxnReceiptChipIcon(if (isBusiness) Iconax.Shop else Iconax.User)
            }
        )
    }

    // Recurring
    if (transaction.isRecurring) {
        TxnReceiptRow(label = stringResource(R.string.txn_detail_label_status)) {
            TxnReceiptChip(
                text = stringResource(R.string.txn_detail_status_recurring),
                leading = { TxnReceiptChipIcon(Iconax.RefreshCircle) }
            )
        }
    }

    // Reference number, and the sender id the SMS came from.
    if (reference != null) {
        // One line, as the date: wrapped, the last digit sat alone on a second line (#509).
        TxnReceiptRow(
            label = stringResource(R.string.txn_detail_label_reference),
            chipMaxFraction = RECEIPT_DATE_CHIP_MAX_FRACTION,
        ) {
            TxnReceiptChip(
                text = reference,
                leading = { TxnReceiptChipIcon(Iconax.ReceiptItem) },
                singleLine = true,
            )
        }
    }
    if (smsSender != null) {
        TxnReceiptRow(label = stringResource(R.string.txn_detail_ui_label_sms_sender)) {
            TxnReceiptChip(
                text = smsSender,
                leading = { TxnReceiptChipIcon(Iconax.Messages) }
            )
        }
    }

    // Tags
    if (tags.isNotEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            TxnReceiptSectionLabel(
                icon = Iconax.Tag,
                text = pluralStringResource(R.plurals.txn_detail_label_tags, tags.size),
                color = scheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                tags.forEach { tag ->
                    SubtitleTag(text = tag, color = scheme.primary)
                }
            }
        }
    }

    // Notes, always shown: the user wrote them to be read.
    if (description != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            TxnReceiptSectionLabel(
                icon = Iconax.DocumentText2,
                text = stringResource(R.string.txn_detail_label_description),
                color = scheme.onSurfaceVariant
            )
            TxnReceiptTextBox(text = description, monospace = false)
        }
    }

    // The original SMS, folded away by default.
    if (!smsBody.isNullOrBlank()) {
        TxnReceiptSmsSection(smsBody = smsBody)
    }
}

@Composable
private fun TxnReceiptSectionLabel(icon: ImageVector, text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.small),
            tint = color
        )
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun TxnReceiptTextBox(text: String, monospace: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(Spacing.sm)
        )
    }
}

/** "Original SMS" header inside the receipt that unfolds into the monospaced message. */
@Composable
private fun TxnReceiptSmsSection(smsBody: String) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) CHEVRON_EXPANDED_DEGREES else 0f,
        label = "receiptSmsChevron"
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) { expanded = !expanded }
                .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                TxnReceiptSectionLabel(
                    icon = Iconax.Messages,
                    text = stringResource(R.string.txn_detail_receipt_original_sms),
                    color = scheme.primary
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(
                    if (expanded) R.string.txn_detail_sms_hide else R.string.txn_detail_sms_show
                ),
                modifier = Modifier
                    .size(Dimensions.Icon.inline)
                    .rotate(chevronRotation),
                tint = scheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            TxnReceiptTextBox(text = smsBody, monospace = true)
        }
    }
}

/**
 * The neutral leading tile of a row: the fixed grey tonal pair, so it is a light disc
 * in every light palette (a grey palette's secondaryContainer is a dark slab, #302).
 */
@Composable
private fun TxnDetailIcon(icon: ImageVector) {
    IconTile(
        icon = icon,
        containerColor = grey_light,
        contentColor = grey_dark,
        size = Dimensions.Icon.list,
        glyphSize = Dimensions.Icon.inline
    )
}

/** The category's own colour at low alpha, with its glyph (or the user's emoji) inside. */
@Composable
private fun TxnDetailCategoryTile(category: String) {
    val color = CategoryMapping.colorFor(category)
    Box(
        modifier = Modifier
            .size(Dimensions.Icon.list)
            .clip(CircleShape)
            .background(color.copy(alpha = Dimensions.Alpha.tonalIconContainer)),
        contentAlignment = Alignment.Center
    ) {
        CategoryIcon(category = category, size = Dimensions.Icon.inline)
    }
}

// ── Loan + mismatch ───────────────────────────────────────────────────────

/**
 * How a loan-linked row divides: the part on the loan and the part that counts
 * as your own spend or income (#831), e.g. "1,000 on the loan · 500 your spending".
 */
@Composable
private fun loanPartText(transaction: TransactionEntity): String {
    val loanPart = (transaction.loanContribution ?: transaction.amount).min(transaction.amount)
    val ownPart = transaction.amount - loanPart
    val onLoan = stringResource(
        R.string.txn_detail_loan_part,
        CurrencyFormatter.formatCurrency(loanPart, transaction.currency)
    )
    if (ownPart.signum() <= 0) return onLoan
    val own = CurrencyFormatter.formatCurrency(ownPart, transaction.currency)
    val ownText = if (transaction.transactionType == TransactionType.INCOME) {
        stringResource(R.string.txn_detail_loan_own_income, own)
    } else {
        stringResource(R.string.txn_detail_loan_own_spend, own)
    }
    return "$onLoan · $ownText"
}

/**
 * The loan this transaction is linked to (tap to open it, or unmark it), or an
 * invitation to mark the transaction as a loan.
 */
@Composable
private fun TxnDetailLoanRow(
    position: ListItemPosition,
    transaction: TransactionEntity,
    loan: LoanEntity?,
    onMark: () -> Unit,
    onOpen: (Long) -> Unit,
    onUnmark: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (loan != null) {
        val loanColor = scheme.loan
        GroupedRow(position = position, onClick = { onOpen(loan.id) }) {
            IconTile(
                icon = Iconax.Transfer,
                containerColor = loanColor.copy(alpha = Dimensions.Alpha.tonalIconContainer),
                contentColor = loanColor,
                size = Dimensions.Icon.list,
                glyphSize = Dimensions.Icon.inline
            )
            RowLabels(
                // This row's own role on the loan: a repayment isn't "Borrowed from".
                title = run {
                    val principal = LoanMath.isPrincipal(loan.direction, transaction.transactionType)
                    stringResource(
                        when {
                            loan.direction == LoanDirection.LENT && principal -> R.string.txn_detail_loan_lent_to
                            loan.direction == LoanDirection.LENT -> R.string.txn_detail_loan_repaid_by
                            principal -> R.string.txn_detail_loan_borrowed_from
                            else -> R.string.txn_detail_loan_repaid_to
                        },
                        loan.personName
                    )
                },
                subtitle = loanPartText(transaction)
            )
            // Unmark-as-loan (#444): removes the loan link; deletes the loan
            // too if no other transactions are linked.
            IconButton(onClick = onUnmark) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.txn_detail_unmark_loan),
                    modifier = Modifier.size(Dimensions.Icon.inline),
                    tint = scheme.onSurfaceVariant
                )
            }
        }
    } else {
        GroupedRow(position = position, onClick = onMark) {
            TxnDetailIcon(Iconax.Transfer)
            RowLabels(
                title = stringResource(R.string.txn_detail_mark_as_loan),
                subtitle = stringResource(R.string.txn_detail_ui_loan_mark_hint)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.medium),
                tint = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TxnDetailMismatchCard(
    discrepancy: BalanceDiscrepancy,
    adding: Boolean,
    onAdd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val warningColor = scheme.warning
    GroupedColumn(position = ListItemPosition.Single) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            IconTile(
                icon = Iconax.Danger,
                containerColor = warningColor.copy(alpha = Dimensions.Alpha.tonalIconContainer),
                contentColor = warningColor,
                size = Dimensions.Icon.list,
                glyphSize = Dimensions.Icon.inline
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = stringResource(R.string.txn_detail_label_balance_mismatch),
                    style = PennyWiseText.fieldLabel,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.txn_detail_balance_mismatch_since,
                        CurrencyFormatter.formatCurrency(discrepancy.delta.abs(), discrepancy.currency),
                        CurrencyFormatter.formatCurrency(discrepancy.expected, discrepancy.currency),
                        // Where the check starts (the previous balance SMS), so moving an
                        // adjustment outside it explains a mismatch coming back (#1022).
                        discrepancy.since?.format(AppDates.dayMonthTimeFormatter()).orEmpty()
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface
                )
            }
        }
        FilledTonalButton(
            onClick = onAdd,
            enabled = !adding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.Component.minTouchTarget)
        ) {
            Text(
                text = stringResource(
                    if (discrepancy.delta.signum() < 0) R.string.txn_detail_add_untracked_expense
                    else R.string.txn_detail_add_untracked_income,
                    CurrencyFormatter.formatCurrency(discrepancy.delta.abs(), discrepancy.currency)
                )
            )
        }
    }
}

/**
 * Names the untracked amount behind a balance mismatch before it's added
 * (#734): the amount is fixed, only "what was it?" and the category are asked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BalanceAdjustmentSheet(
    discrepancy: BalanceDiscrepancy,
    viewModel: TransactionDetailViewModel,
    onDismiss: () -> Unit,
) {
    val type = balanceAdjustmentType(discrepancy)
    val isIncome = type == TransactionType.INCOME
    val categories by viewModel.adjustmentCategories.collectAsStateWithLifecycle()
    var merchant by rememberSaveable { mutableStateOf("") }
    // Null until the user picks: the view model then tries the merchant's mapping.
    var pickedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val shownCategory = pickedCategory ?: categories.balanceAdjustmentDefaultCategory(type)
    var expanded by remember { mutableStateOf(false) }
    val amountColor = if (isIncome) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.spending

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Column {
                Text(
                    text = stringResource(
                        if (isIncome) R.string.txn_detail_adjustment_title_income
                        else R.string.txn_detail_adjustment_title_expense
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = (if (isIncome) "+" else "-") +
                        CurrencyFormatter.formatCurrency(discrepancy.delta.abs(), discrepancy.currency),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = amountColor
                )
            }
            TextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(stringResource(R.string.txn_detail_adjustment_what)) },
                placeholder = { Text(stringResource(R.string.txn_detail_adjustment_what_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = ListItemPosition.Single.toShape(),
                colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                TextField(
                    value = categoryLabel(shownCategory),
                    onValueChange = { },
                    label = { Text(stringResource(R.string.txn_detail_label_category)) },
                    leadingIcon = { SelectedCategoryIcon(categories.find { it.name == shownCategory }) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    readOnly = true,
                    shape = ListItemPosition.Single.toShape(),
                    colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    CategoryMenuItems(
                        categories = categories,
                        isIncome = isIncome,
                        onSelected = {
                            pickedCategory = it.name
                            expanded = false
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.txn_detail_action_cancel))
                }
                Button(onClick = {
                    viewModel.addBalanceAdjustment(merchant, pickedCategory)
                    onDismiss()
                }) {
                    Text(stringResource(R.string.txn_detail_adjustment_add))
                }
            }
        }
    }
}

// ── SMS + splits ──────────────────────────────────────────────────────────

/** The original SMS: a single tonal row that unfolds into the monospaced message. */
@Composable
internal fun TxnDetailSmsSection(smsBody: String, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) CHEVRON_EXPANDED_DEGREES else 0f,
        label = "smsChevron"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .txnGlass(ListItemPosition.Single.toShape()),
        shape = ListItemPosition.Single.toShape(),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
                    .padding(
                        horizontal = Spacing.md,
                        vertical = Dimensions.Padding.listRowVertical
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                TxnDetailIcon(Iconax.Messages)
                Text(
                    text = stringResource(
                        if (expanded) R.string.txn_detail_sms_hide else R.string.txn_detail_sms_show
                    ),
                    style = PennyWiseText.rowTitle,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier
                        .size(Dimensions.Icon.medium)
                        .rotate(chevronRotation),
                    tint = scheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md),
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.surfaceContainerHigh
                ) {
                    Text(
                        text = CurrencyFormatter.maskAmountsIn(smsBody),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = scheme.onSurface,
                        modifier = Modifier.padding(Spacing.smd)
                    )
                }
            }
        }
    }
}

private const val CHEVRON_EXPANDED_DEGREES = 180f

/** Read-only split breakdown: one connected row per category with its share. */
@Composable
private fun TxnDetailSplitBreakdown(splits: List<SplitItem>, currency: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)) {
        SectionHeaderV2(
            title = stringResource(R.string.split_breakdown_title),
            topSpacing = Spacing.none
        )
        GroupedList {
            splits.forEachIndexed { index, split ->
                GroupedRow(
                    position = ListItemPosition.from(index, splits.size),
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    TxnDetailCategoryTile(split.category)
                    Text(
                        text = categoryLabel(split.category),
                        style = PennyWiseText.rowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = CurrencyFormatter.formatCurrency(split.amount, currency),
                        style = PennyWiseText.amountRow,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * "Always put X in Y?" after a category pick on the receipt (upstream #1370):
 * Remember saves a merchant mapping, Not now drops the offer. Styled as the
 * screen's other action rows ([WhatWasThisRow]).
 */
@Composable
private fun RememberCategoryRow(text: String, onRemember: () -> Unit, onNotNow: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    GroupedRow(position = ListItemPosition.Single) {
        IconTile(
            icon = Iconax.Category2,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            size = Dimensions.Icon.list,
            glyphSize = Dimensions.Icon.inline
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilledTonalButton(onClick = onRemember, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.txn_detail_remember))
                }
                TextButton(onClick = onNotNow, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.txn_detail_remember_not_now))
                }
            }
        }
    }
}
