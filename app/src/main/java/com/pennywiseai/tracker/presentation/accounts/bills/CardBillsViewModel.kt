package com.pennywiseai.tracker.presentation.accounts.bills

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.domain.spending.CardStatementCycles
import com.pennywiseai.tracker.domain.spending.CardStatements
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

data class CardBillsUiState(
    val isLoading: Boolean = true,
    val card: AccountBalanceEntity? = null,
    val statements: CardStatements? = null,
    val today: LocalDate = LocalDate.now(),
)

/** What Pay opens: a transfer of [amount] [currency] to the card. Nothing moves until it's saved. */
data class CardBillPayment(
    val bankName: String,
    val accountLast4: String,
    val amount: BigDecimal,
    val currency: String,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CardBillsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    accountBalanceRepository: AccountBalanceRepository,
    transactionRepository: TransactionRepository,
) : ViewModel() {
    private val bankName: String = savedStateHandle.get<String>("bankName") ?: ""
    private val accountLast4: String = savedStateHandle.get<String>("accountLast4") ?: ""
    private val today = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<CardBillsUiState> =
        combine(accountBalanceRepository.getLatestBalanceFlow(bankName, accountLast4), today, ::Pair)
            .flatMapLatest { (card, day) ->
                if (card == null) {
                    flowOf(CardBillsUiState(isLoading = false, today = day))
                } else {
                    val from = CardStatementCycles.earliestNeeded(card, day)
                    transactionRepository.getTransactionsBetweenDates(from, day).map { transactions ->
                        CardBillsUiState(
                            isLoading = false,
                            card = card,
                            statements = CardStatementCycles.build(card, transactions, day),
                            today = day,
                        )
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardBillsUiState())

    /** A new day can close a statement or make a bill overdue. */
    fun refreshDate() {
        today.value = LocalDate.now()
    }

    /** The transfer Pay prefills: everything billed and not paid yet, in the card's currency. */
    fun paymentFor(state: CardBillsUiState): CardBillPayment? {
        val card = state.card ?: return null
        val statements = state.statements ?: return null
        return CardBillPayment(card.bankName, card.accountLast4, statements.billed, statements.currency)
    }
}
