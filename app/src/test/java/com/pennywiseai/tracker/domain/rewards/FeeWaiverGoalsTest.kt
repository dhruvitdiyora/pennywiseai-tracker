package com.pennywiseai.tracker.domain.rewards

import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.repository.CardRewardsRepository.Companion.toSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** The annual fee waiver goal: how saving it changes goals, and its progress over the card year. */
class FeeWaiverGoalsTest {
    private fun goal(id: Long, kind: SpendGoalKind, target: String, fromCatalog: Boolean = false, period: String = "CARD_YEAR") =
        CardSpendGoalEntity(
            id = id, cardId = 7, goalKey = "g$id", kind = kind.name, target = BigDecimal(target),
            currency = "INR", period = period, fromCatalog = fromCatalog,
        )

    @Test
    fun `a new waiver spend adds a card year goal`() {
        val change = FeeWaiverGoals.change(listOf(goal(1, SpendGoalKind.MILESTONE, "50000")), 7, BigDecimal("200000"), "INR")
        val inserted = (change as FeeWaiverGoals.Change.Insert).goal
        assertEquals(FeeWaiverGoals.USER_KEY, inserted.goalKey)
        assertEquals(SpendGoalKind.FEE_WAIVER.name, inserted.kind)
        assertEquals(RewardPeriod.CARD_YEAR.name, inserted.period)
        assertEquals(7L, inserted.cardId)
        assertEquals(0, BigDecimal("200000").compareTo(inserted.target))
    }

    @Test
    fun `an existing waiver goal is updated, catalog period kept`() {
        val catalog = goal(2, SpendGoalKind.FEE_WAIVER, "100000", fromCatalog = true, period = "FIRST_CARD_YEAR")
        val updated = (FeeWaiverGoals.change(listOf(catalog), 7, BigDecimal("150000"), "INR") as FeeWaiverGoals.Change.Update).goal
        assertEquals(2L, updated.id)
        assertEquals("FIRST_CARD_YEAR", updated.period)
        assertEquals(0, BigDecimal("150000").compareTo(updated.target))
        // Same target: nothing to do.
        assertEquals(FeeWaiverGoals.Change.None, FeeWaiverGoals.change(listOf(catalog), 7, BigDecimal("100000.00"), "INR"))
    }

    @Test
    fun `clearing removes only the user's own goal`() {
        val own = goal(3, SpendGoalKind.FEE_WAIVER, "100000")
        assertEquals(FeeWaiverGoals.Change.Delete(3), FeeWaiverGoals.change(listOf(own), 7, null, "INR"))
        val catalog = goal(4, SpendGoalKind.FEE_WAIVER, "100000", fromCatalog = true)
        assertEquals(FeeWaiverGoals.Change.None, FeeWaiverGoals.change(listOf(catalog), 7, null, "INR"))
        assertEquals(FeeWaiverGoals.Change.None, FeeWaiverGoals.change(emptyList(), 7, BigDecimal.ZERO, "INR"))
    }

    @Test
    fun `waiver progress counts spend since the card year started`() {
        val waiver = (FeeWaiverGoals.change(emptyList(), 7, BigDecimal("100000"), "INR") as FeeWaiverGoals.Change.Insert).goal
        val program = RewardProgram(tiers = listOf(RewardTier("base", "1%", EarnRate(1.0, 100.0))))
        val context = CardContext(anniversaryDate = LocalDate.of(2025, 9, 1))
        fun spend(id: Long, amount: String, on: LocalDate) = RewardTxn(
            id = id, amount = BigDecimal(amount), currency = "INR", dateTime = on.atTime(12, 0),
            merchant = "Sample Store", category = "Shopping",
        )
        val txns = listOf(
            // Before this card year: not counted.
            spend(1, "30000", LocalDate.of(2025, 8, 20)),
            spend(2, "40000", LocalDate.of(2025, 10, 5)),
            spend(3, "25000", LocalDate.of(2026, 2, 14)),
        )
        val progress = RewardEngine(program, "INR", context)
            .evaluate(txns, goals = listOf(waiver.toSpec()), asOf = LocalDate.of(2026, 3, 1)).goals.single()

        assertEquals(0, BigDecimal("65000").compareTo(progress.spent))
        assertEquals(0, BigDecimal("35000").compareTo(progress.remaining))
        assertEquals(LocalDate.of(2026, 8, 31), progress.window!!.end)
        assertFalse(progress.achieved)
        assertFalse(progress.needsAnniversary)
        assertTrue(progress.requiredMonthlyPace.signum() > 0)
    }
}
