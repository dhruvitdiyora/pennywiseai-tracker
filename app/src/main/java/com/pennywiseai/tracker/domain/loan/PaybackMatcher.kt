package com.pennywiseai.tracker.domain.loan

import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import java.math.BigDecimal
import java.util.Locale

/** [transaction] looks like [loan]'s person paying you back. Only ever a suggestion. */
data class PaybackMatch(val transaction: TransactionEntity, val loan: LoanEntity)

/**
 * Finds money received that looks like a pay back: the payer's name is in the
 * transaction, the currency is the loan's, the money came after the loan began,
 * and the amount is all that's owed or exactly one of the person's shares.
 * Both name and amount must match; when two people fit, only a
 * full name decides, else nothing is suggested.
 */
object PaybackMatcher {
    private const val MIN_NAME_LENGTH = 3
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    /** [sharesByLoan]: each loan's split shares. */
    fun match(
        transaction: TransactionEntity,
        loans: List<LoanEntity>,
        sharesByLoan: Map<Long, List<BigDecimal>>,
    ): PaybackMatch? {
        if (transaction.transactionType != TransactionType.INCOME || transaction.loanId != null || transaction.isDeleted) return null
        // Money back (#1745) already says what this paid for: a refund link, not a loan repayment.
        if (transaction.refundLinkedTotal != null) return null
        val words = words("${transaction.merchantName} ${transaction.description.orEmpty()}")
        val fits = loans.filter { loan ->
            loan.direction == LoanDirection.LENT &&
                loan.status == LoanStatus.ACTIVE &&
                loan.currency.equals(transaction.currency, ignoreCase = true) &&
                !transaction.dateTime.toLocalDate().isBefore(loan.createdAt.toLocalDate()) &&
                nameIn(loan.personName, words) &&
                amountFits(transaction.amount, loan, sharesByLoan[loan.id].orEmpty())
        }
        // Two people with the same first name: only a full name tells them apart.
        val one = fits.singleOrNull() ?: fits.singleOrNull { words.containsAll(words(it.personName)) }
        return one?.let { PaybackMatch(transaction, it) }
    }

    private fun amountFits(amount: BigDecimal, loan: LoanEntity, shares: List<BigDecimal>): Boolean =
        amount.compareTo(loan.remainingAmount) == 0 ||
            (amount < loan.remainingAmount && shares.any { it.compareTo(amount) == 0 })

    /** The first name is in the text; banks often drop or shorten the rest. */
    private fun nameIn(name: String, words: Set<String>): Boolean {
        val first = words(name).firstOrNull() ?: return false
        return first.length >= MIN_NAME_LENGTH && first in words
    }

    private fun words(text: String): Set<String> =
        text.lowercase(Locale.ROOT).split(SEPARATORS).filterTo(LinkedHashSet()) { it.isNotEmpty() }
}
