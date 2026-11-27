package com.pennywiseai.tracker.domain.rewards

import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import java.math.BigDecimal

/**
 * The card's annual fee waiver as a spend goal: one FEE_WAIVER goal over the
 * card year. The catalog's own goal is reused when the card has one; otherwise
 * the user's goal is kept under [USER_KEY].
 */
object FeeWaiverGoals {
    const val USER_KEY = "user-fee-waiver"

    sealed interface Change {
        data class Insert(val goal: CardSpendGoalEntity) : Change
        data class Update(val goal: CardSpendGoalEntity) : Change
        data class Delete(val goalId: Long) : Change
        data object None : Change
    }

    /** The card's fee waiver goal, if it has one. */
    fun find(goals: List<CardSpendGoalEntity>): CardSpendGoalEntity? =
        goals.firstOrNull { it.kind == SpendGoalKind.FEE_WAIVER.name }

    /**
     * What saving [waiverSpend] does to [goals]: set or change the waiver goal's
     * target (over the card year), or, cleared, remove the user's own goal. A
     * catalog goal is never removed, only its target changed.
     */
    fun change(goals: List<CardSpendGoalEntity>, cardId: Long, waiverSpend: BigDecimal?, currency: String): Change {
        val existing = find(goals)
        return when {
            waiverSpend == null || waiverSpend.signum() <= 0 ->
                if (existing != null && !existing.fromCatalog) Change.Delete(existing.id) else Change.None
            existing == null -> Change.Insert(
                CardSpendGoalEntity(
                    cardId = cardId,
                    goalKey = USER_KEY,
                    kind = SpendGoalKind.FEE_WAIVER.name,
                    target = waiverSpend,
                    currency = currency,
                    period = RewardPeriod.CARD_YEAR.name,
                    fromCatalog = false,
                )
            )
            existing.target.compareTo(waiverSpend) == 0 &&
                (existing.fromCatalog || existing.period == RewardPeriod.CARD_YEAR.name) -> Change.None
            // A catalog goal keeps its period (the card's terms); the user's follows the card year.
            else -> Change.Update(
                existing.copy(
                    target = waiverSpend,
                    period = if (existing.fromCatalog) existing.period else RewardPeriod.CARD_YEAR.name,
                )
            )
        }
    }
}
