package com.pennywiseai.tracker.data.ledger

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import java.math.BigDecimal
import java.time.LocalDateTime

/** What one transaction does to an account's balance: money in +, money out −. */
data class BalanceMove(val at: LocalDateTime, val amount: BigDecimal)

/**
 * The balance over time of an account kept by hand, for a trend from [start].
 *
 * Such an account stores only its OPENING row (the balance before *all* its transactions)
 * and one MANUAL row that moves to "now" on every change. Read as they are, every day in
 * between shows the opening figure. So each of the stored [rows] is carried forward with
 * the [moves] up to the next one, and the opening also takes in the moves dated before it.
 * The newest row stays as stored, so a trend still ends on the headline figure.
 *
 * As in the query the rows come from, one row before [start] is kept: the newest.
 */
fun manualBalanceHistory(
    rows: List<AccountBalanceEntity>,
    moves: List<BalanceMove>,
    start: LocalDateTime
): List<AccountBalanceEntity> {
    val stored = rows.sortedWith(compareBy({ it.timestamp }, { it.id }))
    val ordered = moves.sortedBy { it.at }
    val history = stored.flatMapIndexed { index, row ->
        val next = stored.getOrNull(index + 1) ?: return@flatMapIndexed listOf(row)
        val before = if (row.sourceType == AccountBalanceRepository.SOURCE_OPENING) {
            ordered.filter { it.at <= row.timestamp }.fold(BigDecimal.ZERO) { sum, move -> sum + move.amount }
        } else {
            BigDecimal.ZERO
        }
        ordered.filter { it.at > row.timestamp && it.at < next.timestamp }
            .runningFold(row.copy(balance = row.balance + before)) { held, move ->
                held.copy(balance = held.balance + move.amount, timestamp = move.at)
            }
    }
    val (earlier, inWindow) = history.partition { it.timestamp < start }
    return listOfNotNull(earlier.lastOrNull()) + inWindow
}
