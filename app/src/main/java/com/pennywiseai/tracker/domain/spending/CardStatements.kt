package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One statement cycle of a credit card, in the card's [currency]: what was
 * charged from [periodStart] to [statementDate] (its close), what that bill
 * came to, and what was paid toward it after it closed.
 */
data class CardStatement(
    val currency: String,
    val periodStart: LocalDate,
    val statementDate: LocalDate,
    /** The card's due day after [statementDate]; null when no due day is set. */
    val dueDate: LocalDate?,
    /** Purchases on the card in the cycle, less refunds and other credits back. */
    val spent: BigDecimal,
    /** The bill: the amount the user entered for this statement, else [spent]. */
    val amount: BigDecimal,
    /** True when [amount] is the figure the user entered from their statement. */
    val isEntered: Boolean,
    /** Payments to the card after this statement closed, up to the next close (or today). */
    val paid: BigDecimal,
) {
    /** What's still to pay; never below zero. */
    val remaining: BigDecimal get() = (amount - paid).max(BigDecimal.ZERO)

    val isPaid: Boolean get() = remaining.signum() == 0

    /** A cycle with nothing charged, billed or paid: a card that wasn't used. */
    val isEmpty: Boolean get() = amount.signum() == 0 && spent.signum() == 0 && paid.signum() == 0

    fun isOverdue(today: LocalDate): Boolean = !isPaid && dueDate != null && dueDate.isBefore(today)
}

/**
 * A credit card's bills by statement cycle: the latest closed statement
 * ([current]), what's been spent since it closed ([unbilled]), and the
 * statements before it, newest first ([past]). All in [currency], the card's.
 */
data class CardStatements(
    val currency: String,
    val current: CardStatement?,
    val unbilled: BigDecimal,
    /** The day the open cycle began (the day after [current]'s close). */
    val unbilledFrom: LocalDate,
    val past: List<CardStatement>,
    /** False when the card has no statement day: cycles then follow calendar months. */
    val hasStatementDay: Boolean,
)

/** Pure rules that split a card's transactions into statement cycles. */
object CardStatementCycles {

    /** How many closed statements are shown: the current one and the year before it. */
    const val CYCLES = 13

    /**
     * The first day of the oldest cycle [build] reads, so a loader can fetch
     * just the transactions it needs.
     */
    fun earliestNeeded(card: AccountBalanceEntity, today: LocalDate, cycles: Int = CYCLES): LocalDate {
        val day = statementDay(card)
        var close = CardBills.statementDate(day, today)
        repeat(cycles) { close = CardBills.statementDate(day, close.minusDays(1)) }
        return close.plusDays(1)
    }

    /**
     * [card]'s statements on [today], from [transactions] (every account's: a
     * payment is often filed under the bank account it came from). Only the card's
     * own currency counts; other-currency rows are left out, never converted.
     */
    fun build(
        card: AccountBalanceEntity,
        transactions: List<TransactionEntity>,
        today: LocalDate,
        cycles: Int = CYCLES,
    ): CardStatements {
        val day = statementDay(card)
        val live = transactions.filter { !it.isDeleted }
        // Closes newest first: the latest on or before today, then one per month back.
        val closes = generateSequence(CardBills.statementDate(day, today)) { CardBills.statementDate(day, it.minusDays(1)) }
            .take(cycles + 1)
            .toList()
        val enteredStatement = card.cardBillAsOf?.toLocalDate()?.let { CardBills.statementDate(day, it) }
            ?.takeIf { card.cardBillAmount != null }

        val statements = closes.dropLast(1).mapIndexed { index, close ->
            val start = closes[index + 1].plusDays(1)
            val spent = spentBetween(card, live, start, close)
            // Paid toward this bill: after it closed, until the next one closed (or today).
            val paidUntil = if (index == 0) today else closes[index - 1]
            val paid = CardBills.paymentsTo(card, live, close.atTime(java.time.LocalTime.MAX), paidUntil)
            val entered = card.cardBillAmount?.takeIf { enteredStatement == close }
            CardStatement(
                currency = card.currency,
                periodStart = start,
                statementDate = close,
                dueDate = card.cardDueDay?.let { CardBills.dueDate(close, it) },
                spent = spent,
                amount = entered ?: spent,
                isEntered = entered != null,
                paid = paid,
            )
        }
        val openFrom = closes.first().plusDays(1)
        return CardStatements(
            currency = card.currency,
            current = statements.firstOrNull(),
            unbilled = if (openFrom.isAfter(today)) BigDecimal.ZERO else spentBetween(card, live, openFrom, today),
            unbilledFrom = openFrom,
            past = statements.drop(1),
            hasStatementDay = card.statementDay != null,
        )
    }

    /** The card's statement day; without one, cycles close at each month's end. */
    private fun statementDay(card: AccountBalanceEntity): Int = card.statementDay ?: 31

    /**
     * Purchases on the card from [start] to [end] inclusive, less credits back
     * (refunds, reversals, cashback); never below zero. Payments are not credits.
     */
    internal fun spentBetween(
        card: AccountBalanceEntity,
        transactions: List<TransactionEntity>,
        start: LocalDate,
        end: LocalDate,
    ): BigDecimal {
        var total = BigDecimal.ZERO
        for (t in transactions) {
            if (t.currency != card.currency || !isOnCard(card, t)) continue
            val date = t.dateTime.toLocalDate()
            if (date.isBefore(start) || date.isAfter(end)) continue
            when (t.transactionType) {
                TransactionType.CREDIT, TransactionType.EXPENSE -> total += t.amount
                TransactionType.INCOME -> if (!CardBills.isPayment(card, t)) total -= t.amount
                else -> Unit
            }
        }
        return total.max(BigDecimal.ZERO)
    }

    private fun isOnCard(card: AccountBalanceEntity, t: TransactionEntity): Boolean =
        t.bankName.equals(card.bankName, ignoreCase = true) && t.accountNumber?.takeLast(4) == card.accountLast4
}
