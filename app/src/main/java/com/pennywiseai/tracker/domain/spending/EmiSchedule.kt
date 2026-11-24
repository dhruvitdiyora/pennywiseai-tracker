package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.LoanEventEffect
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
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
    /** Loan events that changed the terms just before this instalment. */
    val events: List<AppliedLoanEvent> = emptyList(),
    /** The closing payment of a foreclosed loan, not a regular EMI. */
    val isForeclosure: Boolean = false,
)

/** A loan event as the schedule applied it. */
data class AppliedLoanEvent(
    val event: LoanEventEntity,
    /** The instalment it applies before (1-based); 0 when it was [ignored]. */
    val beforeNumber: Int,
    /** The EMI in effect after it. */
    val emiAfter: BigDecimal,
    /**
     * The asked-for EMI wouldn't cover the period's interest at the new rate
     * (negative amortisation), so the EMI was raised to keep the end date instead.
     */
    val negativeAmortisation: Boolean = false,
    /** Dated after the loan was already paid off; it changes nothing. */
    val ignored: Boolean = false,
)

/**
 * A fixed-term plan's amortisation (reducing balance), all in [currency]: the
 * schedule and where the user stands on it.
 */
data class EmiPlan(
    val currency: String,
    /** The amount borrowed: as entered, or derived from the instalment and rate. */
    val principal: BigDecimal,
    /** Annual rate in percent, as of the last rate change. */
    val ratePercent: BigDecimal,
    val instalments: List<EmiInstalment>,
    /** Instalments paid (a recorded foreclosure counts as paid). */
    val paymentsMade: Int,
    /** The events replayed over the base terms, in the order applied. */
    val events: List<AppliedLoanEvent> = emptyList(),
    /** Total interest the plan had with no events, minus [totalInterest]; negative when events added interest. */
    val interestSaved: BigDecimal = BigDecimal.ZERO,
    /** The EMI in force for the next unpaid instalment (the last one in force once all are paid). */
    val currentEmi: BigDecimal? = null,
    /** True when a stretched tenure hit the [EmiSchedule.MAX_INSTALMENTS] cap. */
    val truncated: Boolean = false,
) {
    val totalPayments: Int get() = instalments.size

    /** Regular instalments, the foreclosure payment left out. */
    val regularPayments: Int get() = instalments.count { !it.isForeclosure }

    val isForeclosed: Boolean get() = instalments.lastOrNull()?.isForeclosure == true

    /** Principal still owed now: the balance the first unpaid instalment starts from. */
    val outstandingPrincipal: BigDecimal
        get() {
            if (instalments.isEmpty()) return principal
            val next = instalments.firstOrNull { !it.isPaid } ?: return BigDecimal.ZERO
            return next.outstandingAfter.add(next.principal)
        }

    val interestPaid: BigDecimal get() = instalments.filter { it.isPaid }.sumOf { it.interest }
    val interestLeft: BigDecimal get() = instalments.filterNot { it.isPaid }.sumOf { it.interest }
    val totalInterest: BigDecimal get() = instalments.sumOf { it.interest }

    /** What the remaining instalments add up to, interest included. */
    val amountLeft: BigDecimal get() = instalments.filterNot { it.isPaid }.sumOf { it.payment }

    /** The last instalment's date, when the plan has dates. */
    val payoffDate: LocalDate? get() = instalments.lastOrNull()?.dueDate
}

/** One way of applying a what-if extra payment, against the plan as it stands. */
data class EmiWhatIf(
    val effect: LoanEventEffect,
    /** Unpaid instalments left after the extra payments. */
    val remainingPayments: Int,
    /** The EMI after the extra payments (the next one, for a per-period extra that keeps lowering it). */
    val emi: BigDecimal,
    val payoffDate: LocalDate?,
    val paymentsSaved: Int,
    val interestSaved: BigDecimal,
)

/**
 * Pure EMI maths for fixed-term plans: the instalment for a loan, the loan behind
 * an instalment, and the amortisation schedule, with dated loan events
 * (prepayments, rate changes, foreclosure, statement re-base) replayed over the
 * base terms. Money is rounded to 2 dp per instalment; the last instalment
 * absorbs the rounding so the loan ends at zero.
 */
object EmiSchedule {

    private val MC = MathContext.DECIMAL64
    private val HUNDRED = BigDecimal(100)

    /** Upper bound on instalments, so a stretched tenure can't run away. */
    const val MAX_INSTALMENTS = 1200

    /**
     * The schedule for [sub] with its [events] replayed, or null when it isn't a
     * plan with a known rate (no end, or no [SubscriptionEntity.interestRate]):
     * such a plan keeps showing counts and amount left only.
     */
    fun of(sub: SubscriptionEntity, events: List<LoanEventEntity> = emptyList()): EmiPlan? {
        val total = sub.emiBaseTotalPayments ?: sub.totalPayments ?: return null
        val rate = sub.interestRate ?: return null
        return build(
            instalment = sub.emiBaseAmount ?: sub.amount,
            annualRatePercent = rate,
            totalPayments = total,
            paymentsMade = sub.paymentsMade,
            billingCycle = sub.billingCycle,
            principal = sub.loanPrincipal,
            anchorDate = sub.nextPaymentDate,
            currency = sub.currency,
            events = events,
        )
    }

    /**
     * Builds the schedule.
     *
     * @param instalment what's paid each cycle under the base terms.
     * @param principal the loan amount; derived from [instalment] and the rate when null.
     * @param anchorDate the date of the next instalment due (number [paymentsMade] + 1),
     *   or of the last one once all are paid. Other dates count from it by [billingCycle].
     * @param events loan events, replayed in date order. An event applies before
     *   the first instalment due strictly after its date (with no dates, before
     *   the next unpaid one).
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
        events: List<LoanEventEntity> = emptyList(),
    ): EmiPlan? {
        val base = baseTerms(instalment, annualRatePercent, totalPayments, billingCycle, principal) ?: return null
        val made = paymentsMade.coerceAtLeast(0)
        val noEvents = replay(
            base, emptyList(), made.coerceAtMost(totalPayments), minOf(made + 1, totalPayments),
            anchorDate, billingCycle, currency, keepZeroRows = true,
        )
        if (events.isEmpty()) return noEvents
        var plan = replay(base, events, made, made + 1, anchorDate, billingCycle, currency)
        // All paid: the anchor is the last instalment's date, as for a plan without events.
        if (!plan.isForeclosed && plan.regularPayments in 1..made) {
            plan = replay(base, events, made, plan.regularPayments, anchorDate, billingCycle, currency)
        }
        return plan.copy(interestSaved = noEvents.totalInterest.subtract(plan.totalInterest))
    }

    /**
     * What-if, saving nothing: [extraPerPeriod] paid on top of every unpaid
     * instalment and/or [lumpSum] prepaid on [lumpDate] (null: before the next
     * unpaid instalment), for both ways a lender applies a prepayment, compared
     * with the plan as it stands with its [events]. Null when the plan has no
     * schedule or nothing extra was asked for.
     */
    fun whatIf(
        sub: SubscriptionEntity,
        events: List<LoanEventEntity>,
        extraPerPeriod: BigDecimal,
        lumpSum: BigDecimal,
        lumpDate: LocalDate?,
    ): List<EmiWhatIf>? {
        if (extraPerPeriod.signum() <= 0 && lumpSum.signum() <= 0) return null
        val current = of(sub, events) ?: return null
        val rate = sub.interestRate ?: return null
        val total = sub.emiBaseTotalPayments ?: sub.totalPayments ?: return null
        val base = baseTerms(sub.emiBaseAmount ?: sub.amount, rate, total, sub.billingCycle, sub.loanPrincipal) ?: return null
        val made = sub.paymentsMade.coerceAtLeast(0)
        val currentLeft = current.instalments.count { !it.isPaid }
        return listOf(LoanEventEffect.REDUCE_TENURE, LoanEventEffect.REDUCE_EMI).map { effect ->
            val lump = lumpSum.takeIf { it.signum() > 0 }?.let {
                LoanEventEntity(
                    id = Long.MAX_VALUE,
                    uid = "what-if",
                    date = lumpDate ?: LocalDate.MIN,
                    type = LoanEventType.PREPAYMENT,
                    amount = it,
                    effect = effect,
                )
            }
            val forced = if (lump != null && lumpDate == null) listOf(Placed(lump, made + 1)) else emptyList()
            val dated = if (lump != null && lumpDate != null) listOf(lump) else emptyList()
            val plan = replay(
                base, events + dated, made, made + 1, sub.nextPaymentDate, sub.billingCycle, sub.currency,
                extraPerPeriod = extraPerPeriod.takeIf { it.signum() > 0 },
                extraEffect = effect,
                forced = forced,
            )
            val left = plan.instalments.count { !it.isPaid }
            EmiWhatIf(
                effect = effect,
                remainingPayments = left,
                emi = plan.currentEmi ?: current.currentEmi ?: sub.amount,
                payoffDate = plan.payoffDate,
                paymentsSaved = currentLeft - left,
                interestSaved = current.totalInterest.subtract(plan.totalInterest),
            )
        }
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

    private class Base(val loan: BigDecimal, val payment: BigDecimal, val rate: BigDecimal, val total: Int)

    /** An event applied before instalment [beforeNumber] whatever its date (a what-if lump sum with no date). */
    private class Placed(val event: LoanEventEntity, val beforeNumber: Int)

    private fun baseTerms(
        instalment: BigDecimal,
        annualRatePercent: BigDecimal,
        totalPayments: Int,
        billingCycle: String?,
        principal: BigDecimal?,
    ): Base? {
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
        return Base(loan, payment, annualRatePercent, totalPayments)
    }

    /**
     * Runs the amortisation from the base terms, applying [events] in date order.
     * The schedule is in one of two modes: a fixed end (the last instalment
     * absorbs what's left) or following the EMI until the loan reaches zero.
     *
     * @param keepZeroRows the plain base schedule: always [Base.total] rows, as
     *   before loan events existed, even if an oversized instalment clears the loan early.
     */
    private fun replay(
        base: Base,
        events: List<LoanEventEntity>,
        paymentsMade: Int,
        anchorNumber: Int,
        anchorDate: LocalDate?,
        billingCycle: String?,
        currency: String,
        extraPerPeriod: BigDecimal? = null,
        extraEffect: LoanEventEffect = LoanEventEffect.REDUCE_TENURE,
        forced: List<Placed> = emptyList(),
        keepZeroRows: Boolean = false,
    ): EmiPlan {
        val pending = ArrayDeque(events.sortedWith(compareBy<LoanEventEntity>({ it.date }, { it.createdAt }, { it.id })))
        val applied = mutableListOf<AppliedLoanEvent>()
        val rows = mutableListOf<EmiInstalment>()

        var outstanding = base.loan
        var rate = base.rate
        var r = periodicRate(rate, billingCycle)
        var emi = base.payment
        var fixedEnd: Int? = base.total
        var currentEmi: BigDecimal? = null
        var truncated = false
        var n = 1

        fun remaining(): Int = fixedEnd?.let { (it - n + 1).coerceAtLeast(1) } ?: countToRepay(outstanding, r, emi)

        fun covers(payment: BigDecimal) = payment > outstanding.multiply(r, MC).setScale(2, RoundingMode.HALF_UP)

        fun keepEnd(count: Int) {
            fixedEnd = n + count - 1
            emi = emiFor(outstanding, r, count)
        }

        fun prepay(amount: BigDecimal, effect: LoanEventEffect?) {
            val before = remaining()
            outstanding = outstanding.subtract(amount.min(outstanding).max(BigDecimal.ZERO))
            if (outstanding.signum() <= 0) return
            if (effect == LoanEventEffect.REDUCE_EMI) keepEnd(before) else fixedEnd = null
        }

        /** Applies [e] before instalment n; false once the loan is closed by it. */
        fun apply(e: LoanEventEntity, due: LocalDate?): Boolean {
            var negative = false
            when (e.type) {
                LoanEventType.PREPAYMENT -> e.amount?.takeIf { it.signum() > 0 }?.let { prepay(it, e.effect) }
                LoanEventType.RATE_CHANGE -> {
                    val newRate = e.newRate
                    if (newRate != null && newRate.signum() >= 0) {
                        val before = remaining()
                        rate = newRate
                        r = periodicRate(rate, billingCycle)
                        when (e.effect) {
                            LoanEventEffect.RAISE_EMI, LoanEventEffect.REDUCE_EMI -> keepEnd(before)
                            else -> {
                                val asked = if (e.effect == LoanEventEffect.BOTH) e.newEmi?.takeIf { it.signum() > 0 } ?: emi else emi
                                if (covers(asked)) {
                                    emi = asked
                                    fixedEnd = null
                                } else {
                                    negative = true
                                    keepEnd(before)
                                }
                            }
                        }
                    }
                }
                LoanEventType.STATEMENT_REBASE -> {
                    val stated = e.amount
                    if (stated != null && stated.signum() >= 0) {
                        val before = remaining()
                        outstanding = stated.setScale(2, RoundingMode.HALF_UP)
                        if (outstanding.signum() > 0) {
                            if (covers(emi)) fixedEnd = null else keepEnd(before)
                        }
                    }
                }
                LoanEventType.FORECLOSURE -> {
                    val paid = (e.amount?.takeIf { it.signum() > 0 } ?: outstanding).setScale(2, RoundingMode.HALF_UP)
                    applied += AppliedLoanEvent(e, n, BigDecimal.ZERO)
                    rows += EmiInstalment(
                        number = n,
                        dueDate = if (due != null) e.date else null,
                        payment = paid,
                        principal = outstanding,
                        // Anything paid over the principal is interest and charges.
                        interest = paid.subtract(outstanding).max(BigDecimal.ZERO),
                        outstandingAfter = BigDecimal.ZERO,
                        isPaid = true,
                        events = applied.filter { it.beforeNumber == n },
                        isForeclosure = true,
                    )
                    outstanding = BigDecimal.ZERO
                    return false
                }
            }
            applied += AppliedLoanEvent(e, n, emi, negativeAmortisation = negative)
            return outstanding.signum() > 0
        }

        while (true) {
            if (keepZeroRows) {
                if (n > base.total) break
            } else if (n > MAX_INSTALMENTS) {
                truncated = true
                break
            }
            val due = anchorDate?.let { dateOf(it, anchorNumber, n, billingCycle) }
            var open = true
            for (placed in forced) {
                if (open && placed.beforeNumber == n) open = apply(placed.event, due)
            }
            while (open && pending.isNotEmpty() && placesBefore(pending.first(), n, due, paymentsMade)) {
                open = apply(pending.removeFirst(), due)
            }
            if (!open) break
            if (extraPerPeriod != null && n > paymentsMade) {
                prepay(extraPerPeriod, extraEffect)
                if (outstanding.signum() <= 0) break
            }
            if (currentEmi == null && n > paymentsMade) currentEmi = emi

            val interest = outstanding.multiply(r, MC).setScale(2, RoundingMode.HALF_UP)
            var principalPart = emi.subtract(interest)
            if (n == fixedEnd || principalPart > outstanding) principalPart = outstanding
            outstanding = outstanding.subtract(principalPart)
            rows += EmiInstalment(
                number = n,
                dueDate = due,
                payment = principalPart.add(interest),
                principal = principalPart,
                interest = interest,
                outstandingAfter = outstanding,
                isPaid = n <= paymentsMade,
                events = applied.filter { it.beforeNumber == n },
            )
            n++
            if (!keepZeroRows && outstanding.signum() <= 0) break
        }
        pending.forEach { applied += AppliedLoanEvent(it, 0, emi, ignored = true) }
        return EmiPlan(
            currency = currency,
            principal = base.loan,
            ratePercent = rate,
            instalments = rows,
            paymentsMade = rows.count { it.isPaid },
            events = applied,
            currentEmi = currentEmi ?: emi,
            truncated = truncated,
        )
    }

    /** Whether [e] applies before instalment [n] (due on [due]). */
    private fun placesBefore(e: LoanEventEntity, n: Int, due: LocalDate?, paymentsMade: Int): Boolean =
        if (due != null) e.date < due else n > paymentsMade

    /** Instalments it takes [emi] to clear [principal] at periodic rate [r], rounding as the schedule does. */
    private fun countToRepay(principal: BigDecimal, r: BigDecimal, emi: BigDecimal): Int {
        var left = principal
        var count = 0
        while (left.signum() > 0 && count < MAX_INSTALMENTS) {
            val interest = left.multiply(r, MC).setScale(2, RoundingMode.HALF_UP)
            if (emi <= interest) return MAX_INSTALMENTS
            left = left.subtract(emi.subtract(interest).min(left))
            count++
        }
        return count.coerceAtLeast(1)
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
