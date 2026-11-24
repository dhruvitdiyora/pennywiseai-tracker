package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class EmiScheduleTest {

    private fun bd(s: String) = BigDecimal(s)

    private fun assertClose(expected: String, actual: BigDecimal, tolerance: String = "0.10") {
        assertTrue("expected ≈$expected, was $actual", (actual - bd(expected)).abs() <= bd(tolerance))
    }

    @Test
    fun emiAmount_matchesTextbookValue() {
        assertEquals(bd("8884.88"), EmiSchedule.emiAmount(bd("100000"), bd("12"), 12, "Monthly"))
    }

    @Test
    fun emiAmount_zeroRateSplitsPrincipalEvenly() {
        assertEquals(bd("10000.00"), EmiSchedule.emiAmount(bd("120000"), BigDecimal.ZERO, 12, "Monthly"))
    }

    @Test
    fun emiAmount_rejectsNonsense() {
        assertNull(EmiSchedule.emiAmount(BigDecimal.ZERO, bd("12"), 12, "Monthly"))
        assertNull(EmiSchedule.emiAmount(bd("1000"), bd("12"), 0, "Monthly"))
    }

    @Test
    fun schedule_paysLoanOffExactly() {
        val plan = EmiSchedule.build(bd("8884.88"), bd("12"), 12, 0, "Monthly", bd("100000"), LocalDate.of(2026, 1, 5), "INR")!!

        assertEquals(12, plan.instalments.size)
        assertEquals(0, plan.instalments.last().outstandingAfter.signum())
        assertEquals(bd("100000.00"), plan.instalments.sumOf { it.principal })
        // First month: 1% of 1,00,000 is interest.
        assertEquals(bd("1000.00"), plan.instalments.first().interest)
        assertEquals(bd("7884.88"), plan.instalments.first().principal)
        assertClose("6618.55", plan.totalInterest)
        assertEquals(LocalDate.of(2026, 12, 5), plan.payoffDate)
    }

    @Test
    fun progress_splitsInterestPaidAndLeft() {
        val plan = EmiSchedule.build(bd("8884.88"), bd("12"), 12, 3, "Monthly", bd("100000"), LocalDate.of(2026, 4, 5), "INR")!!

        assertEquals(3, plan.instalments.count { it.isPaid })
        assertEquals(plan.instalments[2].outstandingAfter, plan.outstandingPrincipal)
        assertEquals(plan.totalInterest, plan.interestPaid + plan.interestLeft)
        // Instalment 4 is the anchor; dates count back and forward from it.
        assertEquals(LocalDate.of(2026, 1, 5), plan.instalments.first().dueDate)
        assertEquals(LocalDate.of(2026, 4, 5), plan.instalments[3].dueDate)
        assertEquals(plan.instalments.drop(3).sumOf { it.payment }, plan.amountLeft)
    }

    @Test
    fun principalIsDerivedFromInstalmentWhenMissing() {
        val plan = EmiSchedule.build(bd("8884.88"), bd("12"), 12, 0, "Monthly", null, null, "INR")!!

        assertClose("100000", plan.principal, "0.50")
        assertEquals(0, plan.instalments.last().outstandingAfter.signum())
        assertNull(plan.payoffDate)
    }

    @Test
    fun zeroRate_hasNoInterest() {
        val plan = EmiSchedule.build(bd("1000"), BigDecimal.ZERO, 6, 2, "Monthly", null, LocalDate.of(2026, 3, 1), "INR")!!

        assertEquals(bd("6000.00"), plan.principal)
        assertEquals(0, plan.totalInterest.signum())
        assertEquals(bd("4000.00"), plan.outstandingPrincipal)
    }

    @Test
    fun singlePayment_isPrincipalPlusOnePeriodOfInterest() {
        val plan = EmiSchedule.build(bd("10100"), bd("12"), 1, 0, "Monthly", bd("10000"), null, "INR")!!

        assertEquals(1, plan.instalments.size)
        assertEquals(bd("100.00"), plan.instalments.single().interest)
        assertEquals(bd("10100.00"), plan.instalments.single().payment)
    }

    @Test
    fun allPaid_leavesNothingOwed() {
        val plan = EmiSchedule.build(bd("8884.88"), bd("12"), 12, 12, "Monthly", bd("100000"), LocalDate.of(2026, 12, 5), "INR")!!

        assertEquals(0, plan.outstandingPrincipal.signum())
        assertEquals(0, plan.interestLeft.signum())
        assertEquals(0, plan.amountLeft.signum())
        // An ended plan's date is its last instalment.
        assertEquals(LocalDate.of(2026, 12, 5), plan.payoffDate)
    }

    @Test
    fun quarterlyPlan_usesQuarterlyRate() {
        val plan = EmiSchedule.build(bd("0"), bd("12"), 4, 0, "Quarterly", bd("100000"), LocalDate.of(2026, 1, 1), "INR")!!

        // 3% a quarter on the full loan.
        assertEquals(bd("3000.00"), plan.instalments.first().interest)
        assertEquals(LocalDate.of(2026, 10, 1), plan.payoffDate)
    }

    @Test
    fun instalmentBelowInterest_fallsBackToTheTermsEmi() {
        val plan = EmiSchedule.build(bd("500"), bd("12"), 12, 0, "Monthly", bd("100000"), null, "INR")!!

        assertEquals(bd("8884.88"), plan.instalments.first().payment)
        assertEquals(0, plan.instalments.last().outstandingAfter.signum())
    }

    @Test
    fun of_needsAnEndAndARate() {
        val base = SubscriptionEntity(merchantName = "Synthetic EMI", amount = bd("8884.88"), nextPaymentDate = LocalDate.of(2026, 1, 5))

        assertNull(EmiSchedule.of(base))
        assertNull(EmiSchedule.of(base.copy(totalPayments = 12)))
        val plan = EmiSchedule.of(base.copy(totalPayments = 12, interestRate = bd("12"), loanPrincipal = bd("100000"), currency = "USD"))
        assertNotNull(plan)
        assertEquals("USD", plan!!.currency)
    }
}
