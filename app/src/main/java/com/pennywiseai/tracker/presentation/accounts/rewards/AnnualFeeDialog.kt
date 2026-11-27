package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.domain.rewards.FeeWaiverGoals
import com.pennywiseai.tracker.presentation.accounts.AccountPickerField
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.LocalDate

/**
 * The annual fee dialog opened from a credit card's menu in Manage Accounts:
 * reads the card's current fee and waiver, and saves through [viewModel].
 */
@Composable
internal fun AnnualFeeDialogHost(
    bankName: String,
    accountLast4: String,
    currency: String,
    viewModel: CardRewardsViewModel,
    onDismiss: () -> Unit,
) {
    val rewardsByAccount by viewModel.rewardsByAccount.collectAsState()
    val rewards = rewardsByAccount[CardRewardsRepository.key(bankName, accountLast4)]
    val cardCurrency = rewards?.currency ?: currency
    AnnualFeeDialog(
        rewards = rewards,
        currency = cardCurrency,
        onSave = { fee, waiver, start ->
            viewModel.setAnnualFee(bankName, accountLast4, cardCurrency, fee, waiver, start)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

/**
 * Edits a card's annual fee, the spend in a card year that waives it, and the
 * day the card year starts (its anniversary). Amounts are in [currency], the
 * card's. Blank fields clear.
 */
@Composable
internal fun AnnualFeeDialog(
    rewards: CardRewards?,
    currency: String,
    onSave: (fee: BigDecimal?, waiverSpend: BigDecimal?, cardYearStart: LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    val waiver = rewards?.goals?.let(FeeWaiverGoals::find)
    var feeText by rememberSaveable { mutableStateOf(rewards?.card?.annualFee?.toPlainString().orEmpty()) }
    var waiverText by rememberSaveable { mutableStateOf(waiver?.target?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var start by rememberSaveable { mutableStateOf(rewards?.card?.anniversaryDate) }
    var pickingStart by rememberSaveable { mutableStateOf(false) }
    val fee = parseGoalAmount(feeText)
    val waiverSpend = parseGoalAmount(waiverText)
    val valid = (feeText.isBlank() || fee != null) && (waiverText.isBlank() || waiverSpend != null)
    val symbol = CurrencyFormatter.getCurrencySymbol(currency)

    if (pickingStart) {
        AnniversaryPickerDialog(
            date = start,
            onChange = { start = it },
            onDismiss = { pickingStart = false },
        )
        return
    }

    PennyWiseAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.annual_fee_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                TonalTextField(
                    value = feeText,
                    onValueChange = { feeText = it },
                    label = stringResource(R.string.annual_fee_amount_label),
                    prefix = { Text(symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    position = ListItemPosition.Top,
                )
                TonalTextField(
                    value = waiverText,
                    onValueChange = { waiverText = it },
                    label = stringResource(R.string.annual_fee_waiver_label),
                    supportingText = stringResource(R.string.annual_fee_waiver_hint),
                    prefix = { Text(symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    position = ListItemPosition.Middle,
                )
                AccountPickerField(
                    label = stringResource(R.string.annual_fee_card_year_label),
                    value = start?.let { shortDate(it) } ?: stringResource(R.string.card_setup_anniversary_none),
                    position = ListItemPosition.Bottom,
                    leadingIcon = Iconax.Calendar,
                    trailingIcon = Icons.Rounded.KeyboardArrowDown,
                    onClick = { pickingStart = true },
                )
                if (waiverSpend != null && start == null) {
                    Text(
                        text = stringResource(R.string.card_tile_goal_set_anniversary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            ConnectedButtonPair(
                dismissLabel = stringResource(R.string.accounts_action_cancel),
                onDismiss = onDismiss,
                confirmLabel = stringResource(R.string.accounts_action_save),
                onConfirm = { onSave(fee, waiverSpend, start) },
                confirmEnabled = valid,
            )
        },
    )
}
