package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.CardDao
import com.pennywiseai.tracker.data.database.dao.CardRewardsDao
import com.pennywiseai.tracker.data.database.dao.TransactionDao
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.withTransaction
import com.pennywiseai.tracker.domain.rewards.CardCatalogParser
import com.pennywiseai.tracker.domain.rewards.CardContext
import com.pennywiseai.tracker.domain.rewards.CatalogCard
import com.pennywiseai.tracker.domain.rewards.RewardChannel
import com.pennywiseai.tracker.domain.rewards.RewardEngine
import com.pennywiseai.tracker.domain.rewards.RewardHint
import com.pennywiseai.tracker.domain.rewards.RewardOverride
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.RewardProgram
import com.pennywiseai.tracker.domain.rewards.RewardSignals
import com.pennywiseai.tracker.domain.rewards.RewardSnapshot
import com.pennywiseai.tracker.domain.rewards.RewardTxn
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.domain.rewards.SpendGoalSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import com.pennywiseai.tracker.domain.rewards.FeeWaiverGoals

/** Everything the UI shows about one credit card's rewards. Derived, never stored. */
data class CardRewards(
    val card: CardEntity,
    /** The catalog card it is linked to; null for custom rules or goals only. */
    val catalogCard: CatalogCard?,
    /** The rules in force: the catalog card's, the user's own, or null (goals only). */
    val program: RewardProgram?,
    val snapshot: RewardSnapshot,
    val goals: List<CardSpendGoalEntity>,
    val hints: List<RewardHintEntity>,
    /** The account's statement day (1..31), or null when it isn't set. */
    val statementDay: Int? = null,
    /** Every spend and refund the engine placed in the current cycle, newest first. */
    val cycleSpends: List<TransactionEntity> = emptyList()
) {
    val currency: String get() = snapshot.currency
    val hasProgram: Boolean get() = program != null

    /** True when a cap resets monthly, so "statement date or 1st of the month" is a real choice. */
    val hasMonthlyCaps: Boolean
        get() = program?.capBuckets.orEmpty().any {
            it.period == RewardPeriod.STATEMENT_CYCLE || it.period == RewardPeriod.CALENDAR_MONTH
        }
}

/** The user's answer to "which tier / how was this paid / does it earn?". */
data class RewardAnswer(
    val tierId: String? = null,
    val channel: RewardChannel? = null,
    val excluded: Boolean? = null
)

/**
 * Card rewards for the UI: links a credit card account to a catalog card,
 * keeps its spend goals and learned hints, and runs [RewardEngine] over the
 * card's transactions.
 *
 * A credit card account is an `account_balances` row (bank name + last 4);
 * its reward settings live on the `cards` row with the same bank name and
 * last 4, created on demand.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class CardRewardsRepository @Inject constructor(
    private val database: PennyWiseDatabase,
    private val cardDao: CardDao,
    private val rewardsDao: CardRewardsDao,
    private val transactionDao: TransactionDao,
    private val accountBalanceRepository: AccountBalanceRepository,
    private val cardRepository: CardRepository,
    private val catalog: CardCatalogRepository
) {
    // An answer reads the hint, then writes it: two quick taps must not interleave.
    private val answerLock = Mutex()

    /** Rewards of one credit card account, or null while it has no rules and no goals. */
    fun observe(bankName: String, accountLast4: String): Flow<CardRewards?> =
        cardDao.observeCard(bankName, accountLast4)
            .distinctUntilChanged()
            .flatMapLatest { card ->
                if (card == null) return@flatMapLatest flowOf(null)
                combine(
                    transactionDao.getTransactionsByAccount(bankName, accountLast4),
                    accountBalanceRepository.getLatestBalanceFlow(bankName, accountLast4),
                    rewardsDao.observeGoals(card.id),
                    rewardsDao.observeHints(card.id)
                ) { transactions, balance, goals, hints ->
                    build(card, transactions, balance?.statementDay, goals, hints, LocalDate.now())
                }
            }
            .flowOn(Dispatchers.Default)

    /** Rewards of every linked credit card, keyed by `bankName|last4`, for the accounts list. */
    fun observeAll(): Flow<Map<String, CardRewards>> =
        combine(cardDao.getAllActiveCards(), rewardsDao.observeAllGoals()) { cards, goals ->
            val withGoals = goals.mapTo(HashSet()) { it.cardId }
            cards.filter { it.cardType == CardType.CREDIT && (it.hasRewardSetup() || it.id in withGoals) }
                .map { it.bankName to it.cardLast4 }
        }
            .distinctUntilChanged()
            .flatMapLatest { cards ->
                if (cards.isEmpty()) return@flatMapLatest flowOf(emptyMap())
                combine(cards.map { (bank, last4) -> observe(bank, last4) }) { all ->
                    all.filterNotNull().associateBy { key(it.card.bankName, it.card.cardLast4) }
                }
            }

    private suspend fun build(
        card: CardEntity,
        transactions: List<TransactionEntity>,
        statementDay: Int?,
        goals: List<CardSpendGoalEntity>,
        hints: List<RewardHintEntity>,
        today: LocalDate
    ): CardRewards? {
        val catalogCard = catalog.card(card.catalogCardId)
        val program = catalogCard?.reward
            ?: card.customRewardProgram?.let { json -> runCatching { CardCatalogParser.parseProgram(json) }.getOrNull() }
        if (program == null && goals.isEmpty()) return null

        val currency = catalogCard?.currency ?: card.currency
        val context = CardContext(
            statementDay = statementDay,
            anniversaryDate = card.anniversaryDate,
            capPeriodOverride = card.capPeriodOverride.toEnumOrNull<RewardPeriod>()
        )
        // No rules: a program with no tiers still sums goal spend.
        val engine = RewardEngine(program ?: RewardProgram(), currency, context)
        val snapshot = engine.evaluate(
            transactions = transactions.mapNotNull { it.toRewardTxn(card.cardLast4) },
            hints = hints.map { it.toHint() },
            goals = goals.map { it.toSpec() },
            asOf = today
        )
        val cycleSpends = transactions
            .filter { it.id in snapshot.perTxn && it.dateTime.toLocalDate() in snapshot.cycle }
            .sortedByDescending { it.dateTime }
        return CardRewards(card, catalogCard, program, snapshot, goals, hints, statementDay, cycleSpends)
    }

    // ---- setup -------------------------------------------------------------

    /**
     * Links the credit card account to a catalog card: its tiers, caps and
     * spend goals apply from now on. Goals the user added themselves stay.
     */
    suspend fun linkCatalogCard(
        bankName: String,
        accountLast4: String,
        catalogCardId: String,
        anniversaryDate: LocalDate?
    ) {
        val catalogCard = catalog.card(catalogCardId) ?: return
        database.withTransaction {
            val card = cardRepository.findOrCreateCard(accountLast4, bankName, isCredit = true)
            cardDao.updateCard(
                card.copy(
                    catalogCardId = catalogCard.id,
                    anniversaryDate = anniversaryDate ?: card.anniversaryDate,
                    customRewardProgram = null,
                    updatedAt = LocalDateTime.now()
                )
            )
            // Re-picking the same card (to change the anniversary, say) keeps
            // targets the user edited; a different card brings its own goals.
            val keptTargets = if (card.catalogCardId == catalogCard.id) {
                rewardsDao.getGoals(card.id).filter { it.fromCatalog }.associate { it.goalKey to it.target }
            } else {
                emptyMap()
            }
            rewardsDao.deleteCatalogGoals(card.id)
            catalogCard.spendGoals.forEach { goal ->
                rewardsDao.insertGoal(
                    CardSpendGoalEntity(
                        cardId = card.id,
                        goalKey = goal.id,
                        kind = goal.kind.name,
                        target = keptTargets[goal.id] ?: java.math.BigDecimal.valueOf(goal.target),
                        currency = catalogCard.currency,
                        period = goal.period.name,
                        benefit = goal.benefit,
                        repeatable = goal.repeatable,
                        fromCatalog = true
                    )
                )
            }
        }
    }

    /** "Custom rules": the user's own program instead of a catalog card. */
    suspend fun setCustomProgram(
        bankName: String,
        accountLast4: String,
        program: RewardProgram,
        anniversaryDate: LocalDate?
    ) {
        database.withTransaction {
            val card = cardRepository.findOrCreateCard(accountLast4, bankName, isCredit = true)
            cardDao.updateCard(
                card.copy(
                    catalogCardId = null,
                    customRewardProgram = CardCatalogParser.encodeProgram(program),
                    anniversaryDate = anniversaryDate ?: card.anniversaryDate,
                    updatedAt = LocalDateTime.now()
                )
            )
            rewardsDao.deleteCatalogGoals(card.id)
        }
    }

    /** Stops tracking rewards for the card. The user's own goals and hints stay. */
    suspend fun unlink(bankName: String, accountLast4: String) {
        val card = cardDao.getCard(bankName, accountLast4) ?: return
        database.withTransaction {
            cardDao.updateCard(
                card.copy(catalogCardId = null, customRewardProgram = null, updatedAt = LocalDateTime.now())
            )
            rewardsDao.deleteCatalogGoals(card.id)
        }
    }

    suspend fun setAnniversaryDate(bankName: String, accountLast4: String, date: LocalDate?) {
        val card = cardRepository.findOrCreateCard(accountLast4, bankName, isCredit = true)
        cardDao.updateCard(card.copy(anniversaryDate = date, updatedAt = LocalDateTime.now()))
    }

    /** [period] is `STATEMENT_CYCLE`, `CALENDAR_MONTH` or null (as the catalog says). */
    suspend fun setCapPeriodOverride(bankName: String, accountLast4: String, period: RewardPeriod?) {
        val card = cardDao.getCard(bankName, accountLast4) ?: return
        cardDao.updateCard(card.copy(capPeriodOverride = period?.name, updatedAt = LocalDateTime.now()))
    }

    /** Adds the user's own spend target to a card, with or without a reward program. */
    suspend fun addGoal(
        bankName: String,
        accountLast4: String,
        kind: SpendGoalKind,
        target: java.math.BigDecimal,
        currency: String,
        period: RewardPeriod,
        benefit: String?
    ) {
        val card = cardRepository.findOrCreateCard(accountLast4, bankName, isCredit = true)
        rewardsDao.insertGoal(
            CardSpendGoalEntity(
                cardId = card.id,
                goalKey = "user-${java.util.UUID.randomUUID()}",
                kind = kind.name,
                target = target,
                currency = currency,
                period = period.name,
                benefit = benefit?.takeIf { it.isNotBlank() },
                fromCatalog = false
            )
        )
    }

    suspend fun updateGoalTarget(goal: CardSpendGoalEntity, target: java.math.BigDecimal) {
        rewardsDao.updateGoal(goal.copy(target = target))
    }

    /**
     * Saves an edited goal. A catalog goal keeps its kind and benefit text;
     * only the target and period are the user's to change.
     */
    suspend fun updateGoal(
        goal: CardSpendGoalEntity,
        target: java.math.BigDecimal,
        period: RewardPeriod,
        benefit: String?
    ) {
        rewardsDao.updateGoal(
            goal.copy(
                target = target,
                period = period.name,
                benefit = if (goal.fromCatalog) goal.benefit else benefit?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    /**
     * The card's annual fee and the spend that waives it over the card year
     * ([cardYearStart] is the anniversary; null keeps the one set). A cleared
     * waiver spend removes the user's own waiver goal; the catalog's stays.
     */
    suspend fun setAnnualFee(
        bankName: String,
        accountLast4: String,
        currency: String,
        fee: java.math.BigDecimal?,
        waiverSpend: java.math.BigDecimal?,
        cardYearStart: LocalDate?,
    ) {
        database.withTransaction {
            val card = cardRepository.findOrCreateCard(accountLast4, bankName, isCredit = true)
            cardDao.updateCard(
                card.copy(
                    annualFee = fee?.takeIf { it.signum() > 0 },
                    anniversaryDate = cardYearStart ?: card.anniversaryDate,
                    updatedAt = LocalDateTime.now(),
                )
            )
            when (val change = FeeWaiverGoals.change(rewardsDao.getGoals(card.id), card.id, waiverSpend, currency)) {
                is FeeWaiverGoals.Change.Insert -> rewardsDao.insertGoal(change.goal)
                is FeeWaiverGoals.Change.Update -> rewardsDao.updateGoal(change.goal)
                is FeeWaiverGoals.Change.Delete -> rewardsDao.deleteGoal(change.goalId)
                FeeWaiverGoals.Change.None -> Unit
            }
        }
    }

    /** The account's statement day; it decides the cycle that statement caps follow. */
    suspend fun setStatementDay(bankName: String, accountLast4: String, day: Int?) {
        accountBalanceRepository.updateStatementDay(bankName, accountLast4, day)
    }

    /** Forgets one learned merchant; its spends go back to the card's rules. */
    suspend fun forgetHint(hint: RewardHintEntity) {
        rewardsDao.deleteHint(hint.cardId, hint.merchant)
    }

    suspend fun deleteGoal(goalId: Long) = rewardsDao.deleteGoal(goalId)

    // ---- answers and learning ---------------------------------------------

    /**
     * Saves the user's answer on the transaction and, when [remember] is set,
     * as a hint for that merchant on this card, so its other transactions
     * follow. Answering the same way again raises the hint's confirmation count.
     */
    suspend fun answer(cardId: Long, transaction: TransactionEntity, answer: RewardAnswer, remember: Boolean = true) {
        answerLock.withLock {
            database.withTransaction {
                rewardsDao.setTransactionOverride(
                    transaction.id, answer.tierId, answer.channel?.name, answer.excluded
                )
                val merchant = RewardSignals.normalizeMerchant(transaction.merchantName)
                if (!remember || merchant.isBlank()) return@withTransaction
                val existing = rewardsDao.getHint(cardId, merchant)
                if (existing == null) {
                    rewardsDao.insertHint(
                        RewardHintEntity(
                            cardId = cardId,
                            merchant = merchant,
                            tierId = answer.tierId,
                            channel = answer.channel?.name,
                            excluded = answer.excluded
                        )
                    )
                } else {
                    val same = existing.tierId == answer.tierId &&
                        existing.channel == answer.channel?.name &&
                        existing.excluded == answer.excluded
                    rewardsDao.updateHint(
                        existing.copy(
                            tierId = answer.tierId,
                            channel = answer.channel?.name,
                            excluded = answer.excluded,
                            timesConfirmed = if (same) existing.timesConfirmed + 1 else 1,
                            updatedAt = LocalDateTime.now()
                        )
                    )
                }
            }
        }
    }

    /** Clears the answer on one transaction; the merchant's hint is untouched. */
    suspend fun clearAnswer(transactionId: Long) {
        rewardsDao.setTransactionOverride(transactionId, null, null, null)
    }

    /** "Undo" on a *Learned* chip: forgets what was learned for the merchant on this card. */
    suspend fun forgetHint(cardId: Long, merchantName: String) {
        rewardsDao.deleteHint(cardId, RewardSignals.normalizeMerchant(merchantName))
    }

    companion object {
        fun key(bankName: String, accountLast4: String) = "$bankName|$accountLast4"

        /**
         * A stored transaction in the engine's terms, or null when it isn't
         * card spend: transfers, investments and bill payments to the card.
         * Only rows explicitly on this card count; the bank-wide rows with no
         * account number are left out.
         */
        internal fun TransactionEntity.toRewardTxn(cardLast4: String): RewardTxn? {
            if (isDeleted || accountNumber != cardLast4) return null
            val isRefund = when (transactionType) {
                TransactionType.CREDIT, TransactionType.EXPENSE -> false
                TransactionType.INCOME ->
                    if (RewardSignals.looksLikeRefund(merchantName, "${description.orEmpty()} ${smsBody.orEmpty()}")) true
                    else return null
                TransactionType.TRANSFER, TransactionType.INVESTMENT -> return null
            }
            val stated = RewardSignals.detectChannel(smsBody)
            val guessed = if (stated == null) RewardSignals.inferChannel(merchantName) else null
            val override = RewardOverride(
                tierId = rewardTierId,
                channel = rewardChannel.toEnumOrNull<RewardChannel>(),
                excluded = rewardExcluded
            ).takeUnless { it.isEmpty }
            return RewardTxn(
                id = id,
                amount = amount.abs(),
                currency = currency,
                dateTime = dateTime,
                merchant = merchantName,
                category = category,
                isRefund = isRefund,
                channel = stated ?: guessed,
                channelInferred = stated == null && guessed != null,
                text = description.orEmpty(),
                override = override
            )
        }

        internal fun RewardHintEntity.toHint() = RewardHint(
            merchant = merchant,
            tierId = tierId,
            channel = channel.toEnumOrNull<RewardChannel>(),
            excluded = excluded,
            timesConfirmed = timesConfirmed
        )

        internal fun CardSpendGoalEntity.toSpec() = SpendGoalSpec(
            id = goalKey,
            kind = kind.toEnumOrNull<SpendGoalKind>() ?: SpendGoalKind.MILESTONE,
            target = target,
            period = period.toEnumOrNull<RewardPeriod>() ?: RewardPeriod.CARD_YEAR,
            benefit = benefit,
            repeatable = repeatable
        )

        private fun CardEntity.hasRewardSetup(): Boolean =
            catalogCardId != null || customRewardProgram != null

        private inline fun <reified T : Enum<T>> String?.toEnumOrNull(): T? =
            this?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
    }
}
