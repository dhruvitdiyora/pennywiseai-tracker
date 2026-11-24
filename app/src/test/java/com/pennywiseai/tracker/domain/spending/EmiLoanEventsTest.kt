package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.LoanEventEffect
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionState
import com.pennywiseai.tracker.data.repository.LoanEventRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Loan events replayed over an EMI plan. Every case starts from a synthetic
 * 1,00,000 loan at 12% over 12 monthly instalments of 8,884.88 (1% a month),
 * three paid, the next due 5 Apr 2026. After instalment 3 the principal owed is
 * 76,108.02 (1000.00 + 921.15 + 841.51 interest, worked by hand); the plan's
 * total interest is 6,618.53.
 */
class EmiLoanEventsTest {

    private fun bd(s: String) = BigDecimal(s)

    private fun assertClose(expected: String, actual: BigDecimal, tolerance: String = "0.05") {
        assertTrue("expected ≈$expected, was $actual", (actual - bd(expected)).abs() <= bd(tolerance))
    }

    private val sub = SubscriptionEntity(
        id = 7,
        merchantName = "Synthetic Home Loan",
        amount = bd("8884.88"),
        nextPaymentDate = LocalDate.of(2026, 4, 5),
        billingCycle = "Monthly",
        currency = "INR",
        totalPayments = 12,
        paymentsMade = 3,
        loanPrincipal = bd("100000"),
        interestRate = bd("12"),
    )

    /** Between instalment 3 (5 Mar) and 4 (5 Apr). */
    private val midMarch = LocalDate.of(2026, 3, 10)

    private fun event(
        type: LoanEventType,
        amount: String? = null,
        effect: LoanEventEffect? = null,
        newRate: String? = null,
        newEmi: String? = null,
        date: LocalDate = midMarch,
        id: Long = 1,
    ) = LoanEventEntity(
        id = id,
        uid = "e$id",
        subscriptionId = sub.id,
        date = date,
        type = type,
        amount = amount?.let(::bd),
        effect = effect,
        newRate = newRate?.let(::bd),
        newEmi = newEmi?.let(::bd),
    )

    @Test
    fun noEvents_planIsTheBaseSchedule() {
        val plan = EmiSchedule.of(sub)!!
        assertEquals(12, plan.totalPayments)
        assertEquals(bd("76108.02"), plan.outstandingPrincipal)
        assertEquals(bd("6618.53"), plan.totalInterest)
        assertEquals(0, plan.interestSaved.signum())
        assertEquals(bd("8884.88"), plan.currentEmi)
        assertEquals(LocalDate.of(2026, 1, 5), plan.instalments.first().dueDate)
    }

    @Test
    fun prepaymentReducingTenure_keepsEmiAndEndsEarlier() {
        val plan = EmiSchedule.of(sub, listOf(event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_TENURE)))!!

        // 56,108.02 left; at 8,884.88 a month that's 7 more instalments, not 9.
        assertEquals(10, plan.totalPayments)
        assertEquals(LocalDate.of(2026, 10, 5), plan.payoffDate)
        assertEquals(bd("56108.02"), plan.outstandingPrincipal)
        assertEquals(bd("561.08"), plan.instalments[3].interest)
        assertEquals(1, plan.instalments[3].events.size)
        assertEquals(bd("8884.88"), plan.currentEmi)
        assertEquals(bd("80000.00"), plan.instalments.sumOf { it.principal })
        assertEquals(0, plan.instalments.last().outstandingAfter.signum())
        assertClose("1705.74", plan.interestSaved)
    }

    @Test
    fun prepaymentReducingEmi_keepsEndDateAndLowersEmi() {
        val plan = EmiSchedule.of(sub, listOf(event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_EMI)))!!

        assertEquals(12, plan.totalPayments)
        assertEquals(LocalDate.of(2026, 12, 5), plan.payoffDate)
        // 56,108.02 over the same 9 months at 1%.
        assertEquals(bd("6550.07"), plan.currentEmi)
        assertEquals(bd("6550.07"), plan.instalments[3].payment)
        assertClose("1013.26", plan.interestSaved)
        // Reducing tenure saves more interest than reducing the EMI.
        val tenure = EmiSchedule.of(sub, listOf(event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_TENURE)))!!
        assertTrue(tenure.interestSaved > plan.interestSaved)
    }

    @Test
    fun rateRiseKeepingEmi_extendsTenure() {
        val plan = EmiSchedule.of(
            sub, listOf(event(LoanEventType.RATE_CHANGE, newRate = "15", effect = LoanEventEffect.KEEP_EMI_EXTEND_TENURE)),
        )!!

        // 1.25% a month on 76,108.02 is 951.35; 8,884.88 now takes 10 more months.
        assertEquals(bd("951.35"), plan.instalments[3].interest)
        assertEquals(13, plan.totalPayments)
        assertEquals(bd("15"), plan.ratePercent)
        assertEquals(bd("8884.88"), plan.currentEmi)
        assertClose("-1042.97", plan.interestSaved)
        assertFalse(plan.events.single().negativeAmortisation)
    }

    @Test
    fun rateRiseRaisingEmi_keepsEndDate() {
        val plan = EmiSchedule.of(
            sub, listOf(event(LoanEventType.RATE_CHANGE, newRate = "15", effect = LoanEventEffect.RAISE_EMI)),
        )!!

        assertEquals(12, plan.totalPayments)
        assertEquals(bd("8993.73"), plan.currentEmi)
        assertEquals(0, plan.instalments.last().outstandingAfter.signum())
    }

    @Test
    fun rateRiseTheEmiCantCover_isFlaggedAndRaisesTheEmi() {
        val plan = EmiSchedule.of(
            sub, listOf(event(LoanEventType.RATE_CHANGE, newRate = "200", effect = LoanEventEffect.KEEP_EMI_EXTEND_TENURE)),
        )!!

        assertTrue(plan.events.single().negativeAmortisation)
        assertEquals(12, plan.totalPayments)
        assertEquals(bd("16906.91"), plan.currentEmi)
    }

    @Test
    fun rateChangeWithLenderSetEmi_followsThatEmi() {
        val plan = EmiSchedule.of(
            sub, listOf(event(LoanEventType.RATE_CHANGE, newRate = "15", effect = LoanEventEffect.BOTH, newEmi = "10000")),
        )!!

        assertEquals(bd("10000"), plan.currentEmi)
        // 76,108.02 at 1.25% with 10,000 a month: 9 more instalments, the last smaller.
        assertEquals(12, plan.totalPayments)
        assertTrue(plan.instalments.last().payment < bd("10000"))
    }

    @Test
    fun foreclosure_closesTheLoanWithOneFinalPayment() {
        val plan = EmiSchedule.of(sub, listOf(event(LoanEventType.FORECLOSURE, "77000")))!!

        assertTrue(plan.isForeclosed)
        assertEquals(3, plan.regularPayments)
        val last = plan.instalments.last()
        assertEquals(midMarch, last.dueDate)
        assertEquals(bd("76108.02"), last.principal)
        // Paid over the principal: charges, counted as interest.
        assertEquals(bd("891.98"), last.interest)
        assertTrue(last.isPaid)
        assertEquals(0, plan.outstandingPrincipal.signum())
    }

    @Test
    fun statementRebase_setsThePrincipalOwed() {
        val plan = EmiSchedule.of(sub, listOf(event(LoanEventType.STATEMENT_REBASE, "70000")))!!

        assertEquals(bd("70000.00"), plan.outstandingPrincipal)
        assertEquals(bd("700.00"), plan.instalments[3].interest)
        assertEquals(bd("8884.88"), plan.currentEmi)
    }

    @Test
    fun events_replayInDateOrderWhateverTheListOrder() {
        val rate = event(LoanEventType.RATE_CHANGE, newRate = "15", effect = LoanEventEffect.RAISE_EMI, date = LocalDate.of(2026, 5, 10), id = 2)
        val prepay = event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_TENURE, id = 1)

        val a = EmiSchedule.of(sub, listOf(rate, prepay))!!
        val b = EmiSchedule.of(sub, listOf(prepay, rate))!!

        assertEquals(a.instalments, b.instalments)
        assertEquals(listOf(1L, 2L), a.events.map { it.event.id })
        // The rate change lands before instalment 6 (5 Jun).
        assertEquals(6, a.events[1].beforeNumber)
    }

    @Test
    fun eventAfterPayoff_isIgnored() {
        val plan = EmiSchedule.of(sub, listOf(event(LoanEventType.PREPAYMENT, "1000", LoanEventEffect.REDUCE_TENURE, date = LocalDate.of(2027, 6, 1))))!!

        assertTrue(plan.events.single().ignored)
        assertEquals(12, plan.totalPayments)
    }

    @Test
    fun planWithoutDates_appliesEventsBeforeTheNextUnpaidInstalment() {
        val undated = sub.copy(nextPaymentDate = null)
        val plan = EmiSchedule.of(undated, listOf(event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_TENURE)))!!

        assertEquals(10, plan.totalPayments)
        assertEquals(4, plan.events.single().beforeNumber)
        assertNull(plan.payoffDate)
    }

    @Test
    fun whatIf_lumpSumMatchesARecordedPrepaymentAndSavesNothing() {
        val results = EmiSchedule.whatIf(sub, emptyList(), BigDecimal.ZERO, bd("20000"), null)!!
        val tenure = results.first { it.effect == LoanEventEffect.REDUCE_TENURE }
        val emi = results.first { it.effect == LoanEventEffect.REDUCE_EMI }

        assertEquals(7, tenure.remainingPayments)
        assertEquals(2, tenure.paymentsSaved)
        assertClose("1705.74", tenure.interestSaved)
        assertEquals(9, emi.remainingPayments)
        assertEquals(bd("6550.07"), emi.emi)
        assertClose("1013.26", emi.interestSaved)
    }

    @Test
    fun whatIf_extraEveryMonthShortensThePlan() {
        val results = EmiSchedule.whatIf(sub, emptyList(), bd("2000"), BigDecimal.ZERO, null)!!
        val tenure = results.first { it.effect == LoanEventEffect.REDUCE_TENURE }

        assertTrue(tenure.paymentsSaved >= 1)
        assertTrue(tenure.interestSaved.signum() > 0)
        assertNull(EmiSchedule.whatIf(sub, emptyList(), BigDecimal.ZERO, BigDecimal.ZERO, null))
    }

    @Test
    fun sync_keepsTheStoredEmiAndCountInStepAndRestoresBaseTerms() {
        val based = sub.copy(emiBaseAmount = sub.amount, emiBaseTotalPayments = sub.totalPayments)
        val events = listOf(event(LoanEventType.PREPAYMENT, "20000", LoanEventEffect.REDUCE_EMI))

        val synced = LoanEventRepository.synced(based, events, reopen = false)
        assertEquals(bd("6550.07"), synced.amount)
        assertEquals(12, synced.totalPayments)
        // Replay starts from the base terms, so syncing twice changes nothing.
        assertEquals(EmiSchedule.of(based, events)!!.instalments, EmiSchedule.of(synced, events)!!.instalments)

        val restored = LoanEventRepository.synced(synced, emptyList(), reopen = false)
        assertEquals(bd("8884.88"), restored.amount)
        assertEquals(12, restored.totalPayments)
        assertNull(restored.emiBaseAmount)
    }

    @Test
    fun sync_foreclosureEndsThePlanAndUndoReopensIt() {
        val based = sub.copy(emiBaseAmount = sub.amount, emiBaseTotalPayments = sub.totalPayments)

        val closed = LoanEventRepository.synced(based, listOf(event(LoanEventType.FORECLOSURE)), reopen = false)
        assertEquals(SubscriptionState.ENDED, closed.state)
        assertEquals(3, closed.totalPayments)

        val reopened = LoanEventRepository.synced(closed, emptyList(), reopen = true)
        assertEquals(SubscriptionState.ACTIVE, reopened.state)
        assertEquals(12, reopened.totalPayments)
    }
}
