package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.CardCatalogRepository
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.data.repository.RewardAnswer
import com.pennywiseai.tracker.domain.rewards.CapBucket
import com.pennywiseai.tracker.domain.rewards.CatalogCard
import com.pennywiseai.tracker.domain.rewards.EarnRate
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.RewardProgram
import com.pennywiseai.tracker.domain.rewards.RewardTier
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

/** What the user chose in the card picker. */
sealed interface CardRewardsChoice {
    val anniversaryDate: LocalDate?

    data class Catalog(val card: CatalogCard, override val anniversaryDate: LocalDate?) : CardRewardsChoice

    /** "Custom rules": one flat rate, with an optional cap per statement. */
    data class Custom(
        val ratePercent: BigDecimal,
        val capPerStatement: BigDecimal?,
        val tierLabel: String,
        val capLabel: String,
        override val anniversaryDate: LocalDate?
    ) : CardRewardsChoice
}

/**
 * Card rewards for the accounts screens: the catalog for the picker, every
 * linked card's rewards for the tiles, and the actions that link a card or
 * record an answer. One instance per screen.
 */
@HiltViewModel
class CardRewardsViewModel @Inject constructor(
    private val repository: CardRewardsRepository,
    private val catalogRepository: CardCatalogRepository
) : ViewModel() {

    /** Rewards of every linked credit card, keyed by [CardRewardsRepository.key]. */
    val rewardsByAccount: StateFlow<Map<String, CardRewards>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _catalog = MutableStateFlow<List<CatalogCard>>(emptyList())
    /** Empty until [loadCatalog] has run; the picker asks for it when it opens. */
    val catalog: StateFlow<List<CatalogCard>> = _catalog.asStateFlow()

    fun loadCatalog() {
        if (_catalog.value.isNotEmpty()) return
        viewModelScope.launch {
            _catalog.value = catalogRepository.catalog().cards.sortedWith(
                // Cards people can still get first, then by bank and name.
                compareBy<CatalogCard> { it.status == "discontinued" }.thenBy { it.issuer }.thenBy { it.name }
            )
        }
    }

    fun apply(bankName: String, accountLast4: String, choice: CardRewardsChoice) {
        viewModelScope.launch {
            when (choice) {
                is CardRewardsChoice.Catalog ->
                    repository.linkCatalogCard(bankName, accountLast4, choice.card.id, choice.anniversaryDate)
                is CardRewardsChoice.Custom ->
                    repository.setCustomProgram(bankName, accountLast4, choice.toProgram(), choice.anniversaryDate)
            }
        }
    }

    fun stopTracking(bankName: String, accountLast4: String) {
        viewModelScope.launch { repository.unlink(bankName, accountLast4) }
    }

    fun setAnniversaryDate(bankName: String, accountLast4: String, date: LocalDate?) {
        viewModelScope.launch { repository.setAnniversaryDate(bankName, accountLast4, date) }
    }

    fun setCapPeriodOverride(bankName: String, accountLast4: String, period: RewardPeriod?) {
        viewModelScope.launch { repository.setCapPeriodOverride(bankName, accountLast4, period) }
    }

    fun setAnnualFee(
        bankName: String,
        accountLast4: String,
        currency: String,
        fee: BigDecimal?,
        waiverSpend: BigDecimal?,
        cardYearStart: LocalDate?,
    ) {
        viewModelScope.launch {
            repository.setAnnualFee(bankName, accountLast4, currency, fee, waiverSpend, cardYearStart)
        }
    }

    fun setStatementDay(bankName: String, accountLast4: String, day: Int?) {
        viewModelScope.launch { repository.setStatementDay(bankName, accountLast4, day) }
    }

    fun addGoal(
        bankName: String,
        accountLast4: String,
        target: BigDecimal,
        currency: String,
        period: RewardPeriod,
        name: String?,
    ) {
        viewModelScope.launch {
            repository.addGoal(bankName, accountLast4, SpendGoalKind.TARGET, target, currency, period, name)
        }
    }

    fun updateGoal(goal: CardSpendGoalEntity, target: BigDecimal, period: RewardPeriod, name: String?) {
        viewModelScope.launch { repository.updateGoal(goal, target, period, name) }
    }

    fun deleteGoal(goal: CardSpendGoalEntity) {
        viewModelScope.launch { repository.deleteGoal(goal.id) }
    }

    fun forgetHint(hint: RewardHintEntity) {
        viewModelScope.launch { repository.forgetHint(hint) }
    }

    fun answer(cardId: Long, transaction: TransactionEntity, answer: RewardAnswer) {
        viewModelScope.launch { repository.answer(cardId, transaction, answer) }
    }

    /** Undo on a *Learned* chip: drops the hint and this transaction's own answer. */
    fun forget(cardId: Long, transaction: TransactionEntity) {
        viewModelScope.launch {
            repository.forgetHint(cardId, transaction.merchantName)
            repository.clearAnswer(transaction.id)
        }
    }

    private fun CardRewardsChoice.Custom.toProgram(): RewardProgram {
        val cap = capPerStatement?.takeIf { it.signum() > 0 }
        return RewardProgram(
            tiers = listOf(
                RewardTier(
                    id = "base",
                    label = tierLabel,
                    earn = EarnRate(units = ratePercent.toDouble(), perAmount = 100.0),
                    capBuckets = if (cap != null) listOf("total") else emptyList()
                )
            ),
            capBuckets = if (cap != null) {
                listOf(CapBucket(id = "total", label = capLabel, limit = cap.toDouble(), period = RewardPeriod.STATEMENT_CYCLE))
            } else emptyList()
        )
    }
}
