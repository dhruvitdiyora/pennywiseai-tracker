package com.pennywiseai.tracker.presentation.split

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.domain.loan.PaybackMatch
import com.pennywiseai.tracker.domain.loan.PaybackMatcher
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Money received that looks like somebody paying you back; nothing is linked until you confirm. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PaybackViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val loans: LoanRepository,
) : ViewModel() {
    // Only which suggestions you said no to, by transaction id.
    private val prefs = context.getSharedPreferences("payback_suggestions", Context.MODE_PRIVATE)
    private val dismissed = MutableStateFlow(prefs.getStringSet(KEY, null).orEmpty().toSet())

    val matches: StateFlow<List<PaybackMatch>> = loans.getActiveLoans().flatMapLatest { active ->
        val lent = active.filter { it.direction == LoanDirection.LENT }
        if (lent.isEmpty()) return@flatMapLatest flowOf(emptyList())
        val received = lent.map { it.currency }.distinct().map { loans.getRecentUnlinkedRepayments(LoanDirection.LENT, it) }
        combine(combine(received) { it.toList().flatten() }, dismissed) { money, no ->
            val shares = lent.associate { loan -> loan.id to loans.shareAmounts(loan.id) }
            money.filter { it.id.toString() !in no }
                // Linked as money back (#1745), even to a row in the trash: not a loan's pay back.
                .filterNot { loans.hasMoneyBack(it.id) }
                .mapNotNull { PaybackMatcher.match(it, lent, shares) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun confirm(match: PaybackMatch, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { loans.recordRepayment(match.loan.id, match.transaction.id) }.onSuccess { onDone() }
        }
    }

    fun dismiss(match: PaybackMatch) {
        val all = dismissed.value + match.transaction.id.toString()
        dismissed.value = all
        prefs.edit().putStringSet(KEY, all).apply()
    }

    private companion object {
        const val KEY = "dismissed_transaction_ids"
    }
}

/** Pay-back suggestions: all of them, or only [transactionId]'s. Draws nothing without one. */
@Composable
fun PaybackSuggestions(
    modifier: Modifier = Modifier,
    transactionId: Long? = null,
    onConfirmed: () -> Unit = {},
    viewModel: PaybackViewModel = hiltViewModel(),
) {
    val all by viewModel.matches.collectAsStateWithLifecycle()
    val shown = all.filter { transactionId == null || it.transaction.id == transactionId }
    if (shown.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        shown.forEach { match ->
            val txn = match.transaction
            NoticeCard(
                icon = Iconax.Transfer,
                title = stringResource(R.string.payback_title, match.loan.personName),
                body = stringResource(
                    R.string.payback_message,
                    CurrencyFormatter.formatCurrency(txn.amount, txn.currency),
                    txn.merchantName,
                    CurrencyFormatter.formatCurrency(match.loan.remainingAmount, match.loan.currency),
                ),
                actionLabel = stringResource(R.string.payback_confirm),
                onAction = { viewModel.confirm(match, onConfirmed) },
                secondaryActionLabel = stringResource(R.string.payback_dismiss),
                onSecondaryAction = { viewModel.dismiss(match) },
            )
        }
    }
}
