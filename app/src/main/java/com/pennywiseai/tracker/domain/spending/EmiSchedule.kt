package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.domain.model.SubscriptionBillingCycle
import com.pennywiseai.tracker.domain.model.SubscriptionCycleUnit
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate

/** One instalment of an EMI plan, in the plan's currency. */
data class EmiInstalment(
    /** 1-based. */
    val number: Int,
    /** Null when the plan has no schedule date to count from. */
    val dueDate: LocalDate?,
    val payment: BigDecimal,
    val principal: BigDecimal,
    val interest: BigDecimal,
    /** Principal still owed once this instalment is paid. */
    val outstandingAfter: BigDecimal,
    val isPaid: Boolean,
)

/**
 * A fixed-term plan's amortisation (reducing balance), all in [currency]: the
 * schedule and where the user stands on it after [paymentsMade] instalments.
 */
data class EmiPlan(
    val currency: String,
    /** The amount borrowed: as entered, or derived from the instalment and rate. */
    val principal: BigDecimal,
    /** Annual rate in percent. */
    val ratePercent: BigDecimal,
    val instalments: List<EmiInstalment>,
    val paymentsMade: Int,
) {
    val totalPayments: Int get() = instalments.size

    /** Principal still owed now. */
    val outstandingPrincipal: BigDecimal
        get() = instalments.getOrNull(paymentsMade - 1)?.outstandingAfter ?: principal

    val interestPaid: BigDecimal get() = instalments.take(paymentsMade).sumOf { it.interest }
    val interestLeft: BigDecimal get() = instalments.drop(paymentsMade).sumOf { it.interest }
    val totalInterest: BigDecimal get() = instalments.sumOf { it.interest }

    /** What the remaining instalments add up to, interest included. */
    val amountLeft: BigDecimal get() = instalments.drop(paymentsMade).sumOf { it.payment }

    /** The last instalment's date, when the plan has dates. */
    val payoffDate: LocalDate? get() = instalments.lastOrNull()?.dueDate
}

/**
 * Pure EMI maths for fixed-term plans: the instalment for a loan, the loan behind
 * an instalment, and the amortisation schedule. Money is rounded to 2 dp per
 * instalment; the last instalment absorbs the rounding so the loan ends at zero.
 */
object EmiSchedule {

    private val MC = MathContext.DECIMAL64
    private val HUNDRED = BigDecimal(100)

    /**
     * The schedule for [sub], or null when it isn't a plan with a known rate (no
     * end, or no [SubscriptionEntity.interestRate]): such a plan keeps showing
     * counts and amount left only.
     */
    fun of(sub: SubscriptionEntity): EmiPlan? {
        val total = sub.totalPayments ?: return null
        val rate = sub.interestRate ?: return null
        return build(
            instalment = sub.amount,
            annualRatePercent = rate,
            totalPayments = total,
            paymentsMade = sub.paymentsMade,
            billingCycle = sub.billingCycle,
            principal = sub.loanPrincipal,
            anchorDate = sub.nextPaymentDate,
            currency = sub.currency,
        )
    }

    /**
     * Builds the schedule.
     *
     * @param instalment what's paid each cycle.
     * @param principal the loan amount; derived from [instalment] and the rate when null.
     * @param anchorDate the date of the next instalment due (number [paymentsMade] + 1),
     *   or of the last one once all are paid. Other dates count from it by [billingCycle].
     */
    fun build(
        instalment: BigDecimal,
        annualRatePercent: BigDecimal,
        totalPayments: Int,
        paymentsMade: Int,
        billingCycle: String?,
        principal: BigDecimal?,
        anchorDate: LocalDate?,
        currency: String,
    ): EmiPlan? {
        if (totalPayments <= 0 || annualRatePercent.signum() < 0) return null
        val r = periodicRate(annualRatePercent, billingCycle)
        val loan = (principal?.takeIf { it.signum() > 0 } ?: principalFor(instalment, r, totalPayments))
            .setScale(2, RoundingMode.HALF_UP)
        if (loan.signum() <= 0) return null
        // An instalment that doesn't cover the first period's interest would never
        // pay the loan off; use the one the terms imply instead.
        val payment = if (instalment.signum() > 0 && instalment > loan.multiply(r, MC)) {
            instalment
        } else {
            emiFor(loan, r, totalPayments)
        }
        val made = paymentsMade.coerceIn(0, totalPayments)
        val anchorNumber = minOf(made + 1, totalPayments)

        var outstanding = loan
        val rows = (1..totalPayments).map { n ->
            val interest = outstanding.multiply(r, MC).setScale(2, RoundingMode.HALF_UP)
            var principalPart = payment.subtract(interest)
            if (n == totalPayments || principalPart > outstanding) principalPart = outstanding
            outstanding = outstanding.subtract(principalPart)
            EmiInstalment(
                number = n,
                dueDate = anchorDate?.let { dateOf(it, anchorNumber, n, billingCycle) },
                payment = principalPart.add(interest),
                principal = principalPart,
                interest = interest,
                outstandingAfter = outstanding,
                isPaid = n <= made,
            )
        }
        return EmiPlan(currency, loan, annualRatePercent, rows, made)
    }

    /**
     * The instalment for [principal] at [annualRatePercent] over [totalPayments]
     * cycles of [billingCycle] (reducing balance), rounded to 2 dp. A 0% loan is
     * principal / payments.
     */
    fun emiAmount(principal: BigDecimal, annualRatePercent: BigDecimal, totalPayments: Int, billingCycle: String?): BigDecimal? {
        if (principal.signum() <= 0 || totalPayments <= 0 || annualRatePercent.signum() < 0) return null
        return emiFor(principal, periodicRate(annualRatePercent, billingCycle), totalPayments)
    }

    /** Cycles of [billingCycle] in a year (365.2425 days, 52 weeks, 12 months). */
    fun periodsPerYear(billingCycle: String?): BigDecimal {
        val interval = SubscriptionBillingCycle.parse(billingCycle)
        val count = BigDecimal(interval.count)
        val perYear = when (interval.unit) {
            SubscriptionCycleUnit.DAY -> BigDecimal("365.2425")
            SubscriptionCycleUnit.WEEK -> BigDecimal(52)
            SubscriptionCycleUnit.MONTH -> BigDecimal(12)
            SubscriptionCycleUnit.YEAR -> BigDecimal.ONE
        }
        return perYear.divide(count, MC)
    }

    private fun periodicRate(annualRatePercent: BigDecimal, billingCycle: String?): BigDecimal =
        annualRatePercent.divide(HUNDRED, MC).divide(periodsPerYear(billingCycle), MC)

    private fun emiFor(principal: BigDecimal, r: BigDecimal, n: Int): BigDecimal {
        if (r.signum() == 0) return principal.divide(BigDecimal(n), 2, RoundingMode.HALF_UP)
        val growth = BigDecimal.ONE.add(r).pow(n, MC)
        return principal.multiply(r, MC).multiply(growth, MC)
            .divide(growth.subtract(BigDecimal.ONE), MC)
            .setScale(2, RoundingMode.HALF_UP)
    }

    private fun principalFor(instalment: BigDecimal, r: BigDecimal, n: Int): BigDecimal {
        if (r.signum() == 0) return instalment.multiply(BigDecimal(n))
        val discount = BigDecimal.ONE.divide(BigDecimal.ONE.add(r).pow(n, MC), MC)
        return instalment.multiply(BigDecimal.ONE.subtract(discount), MC).divide(r, MC)
    }

    /** Instalment [n]'s date, counted in whole cycles from instalment [anchorNumber] on [anchor]. */
    private fun dateOf(anchor: LocalDate, anchorNumber: Int, n: Int, billingCycle: String?): LocalDate {
        val interval = SubscriptionBillingCycle.parse(billingCycle)
        val steps = (n - anchorNumber).toLong() * interval.count
        return when (interval.unit) {
            SubscriptionCycleUnit.DAY -> anchor.plusDays(steps)
            SubscriptionCycleUnit.WEEK -> anchor.plusWeeks(steps)
            SubscriptionCycleUnit.MONTH -> anchor.plusMonths(steps)
            SubscriptionCycleUnit.YEAR -> anchor.plusYears(steps)
        }
    }
}
