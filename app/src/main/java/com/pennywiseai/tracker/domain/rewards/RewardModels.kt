package com.pennywiseai.tracker.domain.rewards

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** One card transaction as the engine sees it. Amounts are positive. */
data class RewardTxn(
    val id: Long,
    val amount: BigDecimal,
    val currency: String,
    val dateTime: LocalDateTime,
    val merchant: String,
    /** The app's category name ("Food & Dining"), mapped by [RewardSignals]. */
    val category: String = "",
    /** Money coming back for an earlier spend; reverses earn. */
    val isRefund: Boolean = false,
    /** How it was paid, when the SMS says so or the merchant implies it. */
    val channel: RewardChannel? = null,
    /** True when [channel] is a guess from the merchant, not stated by the bank. */
    val channelInferred: Boolean = false,
    val mcc: String? = null,
    val upiApp: String? = null,
    /** Extra text searched for exclusion keywords (description, SMS wording). */
    val text: String = "",
    /** The user's answer for this one transaction; beats hints and rules. */
    val override: RewardOverride? = null
)

data class RewardOverride(
    val tierId: String? = null,
    val channel: RewardChannel? = null,
    val excluded: Boolean? = null
) {
    val isEmpty: Boolean get() = tierId == null && channel == null && excluded == null
}

/** A learned answer for one merchant on one card. */
data class RewardHint(
    /** [RewardSignals.normalizeMerchant] of the merchant name. */
    val merchant: String,
    val tierId: String? = null,
    val channel: RewardChannel? = null,
    val excluded: Boolean? = null,
    val timesConfirmed: Int = 1
)

enum class RewardConfidence {
    /** Decided from facts: the bank stated them or the user answered. */
    ELIGIBLE,
    /** Inferred from the category or the merchant name. */
    LIKELY,
    /** Decided by an earlier answer for the same merchant on this card. */
    LEARNED,
    /** The rules need something the app can't see; [TxnReward] holds a best guess. */
    NEEDS_INPUT
}

enum class RewardQuestionKind { CHANNEL, UPI_APP, CURRENCY }

/** What to ask the user when the engine couldn't decide. */
data class RewardQuestion(
    val kind: RewardQuestionKind,
    /** Tiers the transaction could land in, best first. */
    val candidateTierIds: List<String>,
    /** The UPI app a tier requires, for [RewardQuestionKind.UPI_APP]. */
    val upiApp: String? = null
)

/** Part of one transaction's spend earning in one tier. A refund's values are negative. */
data class EarnPart(
    val tierId: String,
    val spend: BigDecimal,
    val earned: BigDecimal
)

data class TxnReward(
    val txnId: Long,
    /** The tier the spend hit first; null when excluded or no tier matched. */
    val tierId: String?,
    val tierLabel: String?,
    val parts: List<EarnPart>,
    /** Reward units earned (negative for a refund). */
    val earned: BigDecimal,
    /** [earned] in the card currency (units x unit value). */
    val earnedValue: BigDecimal,
    /** Units this spend would have earned with no caps. */
    val gross: BigDecimal,
    /** The cap bucket that cut the earn, if any. */
    val cappedBy: String?,
    val excluded: Boolean,
    val confidence: RewardConfidence,
    val question: RewardQuestion? = null,
    /** Spend counted toward fee-waiver and milestone goals (negative for a refund). */
    val goalSpend: BigDecimal = BigDecimal.ZERO
)

data class BucketState(
    val bucket: CapBucket,
    /** The period in force after any cap-period override. */
    val period: RewardPeriod,
    val window: PeriodWindow?,
    val used: BigDecimal,
    val limit: BigDecimal
) {
    val remaining: BigDecimal get() = (limit - used).max(BigDecimal.ZERO)
    val fraction: Float
        get() = if (limit.signum() <= 0) 0f
        else (used.toDouble() / limit.toDouble()).coerceIn(0.0, 1.0).toFloat()
}

data class TierSummary(
    val tierId: String,
    val label: String,
    val spend: BigDecimal,
    val earned: BigDecimal
)

/** A spend target on one card: fee waiver, milestone or the user's own. */
data class SpendGoalSpec(
    val id: String,
    val kind: SpendGoalKind,
    val target: BigDecimal,
    val period: RewardPeriod,
    val benefit: String? = null,
    val repeatable: Boolean = false
)

data class GoalProgress(
    val goal: SpendGoalSpec,
    /** Null when the period needs an anniversary date that isn't set. */
    val window: PeriodWindow?,
    val spent: BigDecimal,
    val daysLeft: Long,
    /** Spend needed per month from now to hit the target; zero once achieved. */
    val requiredMonthlyPace: BigDecimal,
    /** `FIRST_CARD_YEAR` goal whose year is over. */
    val expired: Boolean = false
) {
    val remaining: BigDecimal get() = (goal.target - spent).max(BigDecimal.ZERO)
    val achieved: Boolean get() = goal.target.signum() > 0 && spent >= goal.target
    val fraction: Float
        get() = if (goal.target.signum() <= 0) 0f
        else (spent.toDouble() / goal.target.toDouble()).coerceIn(0.0, 1.0).toFloat()
    val needsAnniversary: Boolean get() = window == null || window.approximate
}

/** Everything derived for one card as of a date. Nothing here is stored. */
data class RewardSnapshot(
    val currency: String,
    val unit: RewardUnit,
    val unitValue: BigDecimal,
    val asOf: LocalDate,
    /** The statement cycle holding [asOf] (calendar month when no statement day). */
    val cycle: PeriodWindow,
    val perTxn: Map<Long, TxnReward>,
    /** Cap buckets for the windows holding [asOf]. */
    val buckets: List<BucketState>,
    /** Spend and earn per tier inside [cycle], in tier order. */
    val tiers: List<TierSummary>,
    /** Reward units earned inside [cycle]. */
    val earnedInCycle: BigDecimal,
    val goals: List<GoalProgress>,
    /** Transactions in [cycle] waiting for an answer. */
    val needsInputCount: Int
) {
    val earnedValueInCycle: BigDecimal get() = RewardEngine.money(earnedInCycle * unitValue)

    /**
     * Cap left in the cycle's tightest overall bucket: the reward bucket with
     * the largest limit among those on the statement cycle / month.
     */
    val headlineBucket: BucketState?
        get() = buckets
            .filter { it.bucket.unit == CapUnit.REWARD }
            .maxByOrNull { it.limit }
}
