package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.LoanDao
import com.pennywiseai.tracker.data.database.dao.PersonDao
import com.pennywiseai.tracker.data.database.dao.SharedTransaction
import com.pennywiseai.tracker.data.database.dao.TransactionDao
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.withTransaction
import com.pennywiseai.tracker.domain.loan.LoanMath
import com.pennywiseai.tracker.domain.loan.LoanOverflow
import com.pennywiseai.tracker.domain.loan.SettledShareException
import com.pennywiseai.tracker.domain.loan.SplitPerson
import com.pennywiseai.tracker.domain.loan.SplitRules
import com.pennywiseai.tracker.domain.loan.SplitShare
import com.pennywiseai.tracker.domain.loan.opposite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A repayment typed in, saved as transaction [transactionId]; [paidOff] when it cleared the loan. */
data class ManualRepayment(val transactionId: Long, val paidOff: Boolean)

@Singleton
class LoanRepository @Inject constructor(
    private val loanDao: LoanDao,
    private val personDao: PersonDao,
    private val transactionDao: TransactionDao,
    private val database: PennyWiseDatabase,
) {
    // Repayments read what's owed, then write the capped share: serialized so two
    // quick taps can't both see the same balance and over-repay (#831). All loan
    // writers are in this process, so a lock is enough.
    private val repaymentLock = Mutex()

    fun getActiveLoans(): Flow<List<LoanEntity>> = loanDao.getActiveLoans()

    fun getAllLoans(): Flow<List<LoanEntity>> = loanDao.getAllLoans()

    /**
     * Expenses lent on ACTIVE loans in the window. A split bill (#346) appears
     * once per share, with [TransactionEntity.loanContribution] set to that
     * share, so callers can sum `loanContribution ?: amount` either way.
     */
    fun getActiveLentTransactionsInPeriod(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> = combine(
        loanDao.getActiveLentTransactionsInPeriod(startDate, endDate),
        loanDao.getActiveLentSharesInPeriod(startDate, endDate)
    ) { linked, shared -> linked + shared.map { it.asLoanRow() } }

    fun getLentLoansSettledInPeriod(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<LoanEntity>> = loanDao.getLentLoansSettledInPeriod(startDate, endDate)

    /**
     * Net loss on a settled LENT loan: principal minus what came back as INCOME repayments.
     * Returns zero if the loan was repaid in full (or over).
     */
    suspend fun getSettlementLoss(loan: LoanEntity): BigDecimal {
        if (loan.direction != LoanDirection.LENT) return BigDecimal.ZERO
        return remainingFor(loan)
    }

    /**
     * What settled [loans] add to "Spent", per currency (#938): each forgiven
     * balance counts once its source transaction passes [keep], the caller's
     * profile/account filter. LoanEntity has no profile column, so the source
     * transaction decides; a loan with no live linked transaction is skipped, as
     * counting it everywhere would double it for users with several profiles.
     * Home and the evening recap both total "Spent" through this.
     */
    suspend fun settlementLossByCurrency(
        loans: List<LoanEntity>,
        keep: (TransactionEntity) -> Boolean
    ): Map<String, BigDecimal> {
        val byCurrency = mutableMapOf<String, BigDecimal>()
        for (loan in loans) {
            val sourceTx = getOriginalTransactionForLoan(loan.id) ?: continue
            if (!keep(sourceTx)) continue
            val loss = getSettlementLoss(loan)
            if (loss > BigDecimal.ZERO) byCurrency.merge(loan.currency, loss) { a, b -> a + b }
        }
        return byCurrency
    }

    /** The loan's history; a split bill shows with this person's share as its loan part. */
    fun getTransactionsForLoan(loanId: Long): Flow<List<TransactionEntity>> = combine(
        loanDao.getTransactionsForLoan(loanId),
        loanDao.getSharedTransactionsForLoan(loanId)
    ) { linked, shared ->
        (linked + shared.map { it.asLoanRow() }).distinctBy { it.id }.sortedBy { it.dateTime }
    }

    // Display/summing copy only: never write it back.
    private fun SharedTransaction.asLoanRow() = transaction.copy(loanContribution = shareAmount)

    // Only same-currency transactions can repay a loan (see getActiveLoanByPersonAndDirectionAndCurrency).
    fun getRecentUnlinkedRepayments(direction: LoanDirection, currency: String, limit: Int = 100): Flow<List<TransactionEntity>> {
        // A repayment flows against the loan: money in for LENT, any money out for BORROWED (#876).
        return loanDao.getRecentUnlinkedTransactions(moneyIn = direction == LoanDirection.LENT, currency = currency, limit = limit)
    }

    fun getRecentPersonNames(): Flow<List<String>> = loanDao.getRecentPersonNames()

    fun getLoansByPerson(personId: Long): Flow<List<LoanEntity>> =
        loanDao.getLoansByPerson(personId)

    /** Live currency-safe aggregates for the People surface. */
    fun observePersonSummary(personId: Long, personName: String = ""): Flow<PersonLoanSummary> =
        loanDao.getLoansByPerson(personId).map { loans ->
            summarizePersonLoans(personId, personName, loans)
        }

    suspend fun getPersonSummary(personId: Long, personName: String = ""): PersonLoanSummary =
        summarizePersonLoans(personId, personName, loanDao.getLoansByPersonOnce(personId))

    suspend fun getLoanById(loanId: Long): LoanEntity? = loanDao.getLoanById(loanId)

    suspend fun getOriginalTransactionForLoan(loanId: Long): TransactionEntity? =
        loanDao.getOriginalTransactionForLoan(loanId) ?: loanDao.getFirstSharedTransactionForLoan(loanId)

    /** Currency-aware compatibility lookup for legacy name-linked rows. */
    suspend fun findActiveLoanForPerson(
        personName: String,
        direction: LoanDirection,
        currency: String,
        personId: Long? = null,
    ): LoanEntity? {
        val normalizedCurrency = normalizeCurrency(currency)
        return if (personId != null) {
            loanDao.getActiveLoanByPersonIdAndDirectionAndCurrency(
                personId, direction.name, normalizedCurrency
            )
        } else {
            loanDao.getActiveLoanByPersonAndDirectionAndCurrency(
                normalizePersonName(personName), direction.name, normalizedCurrency
            )
        }
    }

    suspend fun findActiveLoanForPerson(
        personId: Long,
        direction: LoanDirection,
        currency: String,
    ): LoanEntity? = loanDao.getActiveLoanByPersonIdAndDirectionAndCurrency(
        personId, direction.name, normalizeCurrency(currency)
    )

    /**
     * Merge [transactionId] into an existing loan, bumping its principal by the
     * caller-supplied [contribution]. When [contribution] is less than the
     * transaction's own amount (a partial loan), it is persisted on the
     * transaction's `loan_contribution` column so the override survives future
     * recomputations.
     */
    suspend fun addToExistingLoan(loanId: Long, contribution: BigDecimal, transactionId: Long, note: String? = null) {
        require(contribution > BigDecimal.ZERO) { "Loan contribution must be positive" }
        database.withTransaction {
            requireNotSplit(transactionId)
            val loan = loanDao.getLoanById(loanId) ?: error("Loan not found")
            val transaction = transactionDao.getTransactionById(transactionId)
                ?: error("Transaction not found")
            require(normalizeCurrency(transaction.currency) == normalizeCurrency(loan.currency)) {
                "Transaction and loan currencies must match"
            }
            loanDao.updateLoan(
                loan.copy(
                    originalAmount = loan.originalAmount + contribution,
                    remainingAmount = loan.remainingAmount + contribution,
                    updatedAt = LocalDateTime.now()
                )
            )
            loanDao.linkTransaction(transactionId, loanId)
            persistContributionOverride(transactionId, contribution)
            keepNote(transactionId, note)
        }
    }

    /**
     * The loan already has its note (from the transaction that opened it), so
     * a note given when another transaction joins or repays it is that
     * transaction's own: it goes on the transaction's description, which the
     * loan's history shows on its row (#876). Before, it was dropped.
     * Appended, never overwriting what the user already wrote there.
     */
    private suspend fun keepNote(transactionId: Long, note: String?) {
        val text = note?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val txn = transactionDao.getTransactionById(transactionId) ?: return
        val current = txn.description?.trim().orEmpty()
        if (current == text || current.endsWith(" · $text")) return
        val description = if (current.isEmpty()) text else "$current · $text"
        transactionDao.updateTransaction(txn.copy(description = description, updatedAt = LocalDateTime.now()))
    }

    /**
     * Create a new loan seeded from [sourceTransactionId]. [amount] is the
     * principal — typically the full transaction amount, but the caller may
     * supply a smaller value if only part of the payment is a loan.
     */
    suspend fun createLoan(
        personName: String,
        direction: LoanDirection,
        amount: BigDecimal,
        currency: String,
        note: String?,
        sourceTransactionId: Long,
        personId: Long? = null,
    ): Long {
        require(amount > BigDecimal.ZERO) { "Loan amount must be positive" }
        val normalizedCurrency = normalizeCurrency(currency)
        require(normalizedCurrency.isNotBlank()) { "Currency is required" }
        return database.withTransaction {
            requireNotSplit(sourceTransactionId)
            insertLoanAndLink(
                personName = personName,
                personId = personId,
                direction = direction,
                amount = amount,
                currency = normalizedCurrency,
                note = note,
                sourceTransactionId = sourceTransactionId,
            )
        }
    }

    /**
     * Creates a manual lend/borrow entry and its linked transaction as one
     * atomic database operation. A failure cannot leave an orphan transaction
     * that looks like spending/income but has no corresponding loan ledger.
     */
    suspend fun createManualLoan(
        personName: String,
        direction: LoanDirection,
        amount: BigDecimal,
        currency: String,
        note: String?,
        dateTime: LocalDateTime = LocalDateTime.now(),
        personId: Long? = null,
    ): Long {
        val normalizedName = personName.trim()
        val normalizedCurrency = currency.trim().uppercase()
        require(normalizedName.isNotBlank()) { "Person name cannot be blank" }
        require(amount > BigDecimal.ZERO) { "Loan amount must be positive" }
        require(normalizedCurrency.isNotBlank()) { "Currency is required" }

        return database.withTransaction {
            val transaction = manualLoanTransaction(
                personName = normalizedName,
                direction = direction,
                amount = amount,
                currency = normalizedCurrency,
                note = note,
                dateTime = dateTime,
            )
            val transactionId = transactionDao.insertTransaction(transaction)
            check(transactionId != -1L) { "Manual loan transaction could not be inserted" }
            insertLoanAndLink(
                personName = normalizedName,
                personId = personId,
                direction = direction,
                amount = amount,
                currency = normalizedCurrency,
                note = note?.trim()?.takeIf(String::isNotBlank),
                sourceTransactionId = transactionId,
            )
        }
    }

    private suspend fun insertLoanAndLink(
        personName: String,
        personId: Long?,
        direction: LoanDirection,
        amount: BigDecimal,
        currency: String,
        note: String?,
        sourceTransactionId: Long,
    ): Long {
        val sourceTransaction = transactionDao.getTransactionById(sourceTransactionId)
            ?: error("Source transaction not found")
        require(normalizeCurrency(sourceTransaction.currency) == currency) {
            "Transaction and loan currencies must match"
        }
        val person = resolvePerson(personName, personId)
        val loanId = loanDao.insertLoan(
            LoanEntity(
                personName = person.name,
                personId = person.id,
                direction = direction,
                originalAmount = amount,
                remainingAmount = amount,
                currency = currency,
                note = note?.trim()?.takeIf(String::isNotBlank),
            )
        )
        check(loanId > 0L) { "Loan could not be inserted" }
        loanDao.linkTransaction(sourceTransactionId, loanId)
        persistContributionOverride(sourceTransactionId, amount)
        return loanId
    }

    /** The person called [name], added (or brought back) if needed. */
    suspend fun ensurePerson(name: String): PersonEntity = database.withTransaction { resolvePerson(name, null) }

    private suspend fun resolvePerson(personName: String, personId: Long?): com.pennywiseai.tracker.data.database.entity.PersonEntity {
        if (personId != null) {
            val person = personDao.getPersonById(personId) ?: error("Person not found")
            require(!person.isArchived) { "Archived person cannot receive a new record" }
            return person
        }

        val displayName = personName.trim()
        require(displayName.isNotBlank()) { "Person name cannot be blank" }
        val normalizedName = normalizePersonName(displayName)
        personDao.getActivePersonByNormalizedName(normalizedName)?.let { return it }
        // "Deleting" a person who has loan history only archives them, and nothing
        // in the UI can bring them back. Reuse (and revive) the archived row rather
        // than creating a duplicate that orphans their existing loans.
        personDao.getArchivedPersonByNormalizedName(normalizedName)?.let { archived ->
            val revived = archived.copy(isArchived = false, updatedAt = LocalDateTime.now())
            personDao.updatePerson(revived)
            return revived
        }
        val newPerson = com.pennywiseai.tracker.data.database.entity.PersonEntity(
            name = displayName,
            normalizedName = normalizedName,
        )
        val id = personDao.insertPerson(newPerson)
        return newPerson.copy(id = id)
    }

    /** A split bill's shares are already its loans (#346); it can't also be marked as one. */
    private suspend fun requireNotSplit(transactionId: Long) {
        check(loanDao.getSharesForTransaction(transactionId).isEmpty()) { "Transaction $transactionId is split; remove the split first" }
        check(!loanDao.hasBorrowedBill(transactionId)) { "Somebody else paid transaction $transactionId; remove that debt first" }
        requireNoMoneyBack(transactionId)
    }

    /**
     * Money back (#1525) is counted against the whole row: a loan or split would count it
     * twice. Only a link to a live row counts: restoring a deleted one drops the link if this
     * row can't hold it any more.
     */
    private suspend fun requireNoMoneyBack(transactionId: Long) {
        check(!database.refundLinkDao().hasLiveLinks(transactionId)) { "Transaction $transactionId has money back linked; unlink it first" }
    }

    /**
     * Stores `loan_contribution` on the transaction only when the value differs
     * from the transaction's own amount. Equal contributions are treated as
     * "use the full amount" and left null so legacy data and the common case
     * stay unchanged.
     */
    private suspend fun persistContributionOverride(transactionId: Long, contribution: BigDecimal) {
        val txn = transactionDao.getTransactionById(transactionId) ?: return
        val override = if (contribution.compareTo(txn.amount) == 0) null else contribution
        if (txn.loanContribution == override) return
        transactionDao.updateTransaction(
            txn.copy(loanContribution = override, updatedAt = LocalDateTime.now())
        )
    }

    /**
     * Link [transactionId] to [loanId] as a repayment. When [contribution] is set
     * and differs from the transaction's own amount, only that portion counts
     * toward the loan's repaid total (via `loan_contribution`); a null
     * contribution preserves the legacy "full transaction amount" behaviour.
     *
     * The repayment is capped at what's still owed: ₹500 back on a ₹130 loan
     * repays ₹130, and the other ₹370 stays ordinary income in every total
     * (see `countedAmount`) instead of vanishing into a settled loan (#831).
     *
     * With [overflow] [LoanOverflow.FLIP_DEBT] that extra is instead money the
     * other side now owes, when the loan can take it ([flippableOverflow]): the
     * payment links in full and the loan turns around for the extra.
     *
     * Returns true when this payment paid the loan off ([LoanMath.paidOff]),
     * decided under the repayment lock, so two queued links can't both claim it.
     */
    suspend fun recordRepayment(
        loanId: Long,
        transactionId: Long,
        contribution: BigDecimal? = null,
        note: String? = null,
        overflow: LoanOverflow = LoanOverflow.COUNT_AS_OWN
    ): Boolean {
        contribution?.let { require(it > BigDecimal.ZERO) { "Repayment contribution must be positive" } }
        return repaymentLock.withLock {
            database.withTransaction { recordRepaymentLocked(loanId, transactionId, contribution, note, overflow) }
        }
    }

    private suspend fun recordRepaymentLocked(
        loanId: Long,
        transactionId: Long,
        contribution: BigDecimal?,
        note: String?,
        overflow: LoanOverflow,
    ): Boolean {
        requireNotSplit(transactionId)
        val loan = loanDao.getLoanById(loanId) ?: error("Loan not found")
        val txn = transactionDao.getTransactionById(transactionId)
            ?: error("Transaction not found")
        require(normalizeCurrency(txn.currency) == normalizeCurrency(loan.currency)) {
            "Transaction and loan currencies must match"
        }
        val wanted = contribution ?: txn.amount
        // A row already linked here is already counted as repaid, so add it back to what is owed.
        val alreadyRepaid = if (txn.loanId == loanId) txn.loanContribution ?: txn.amount else BigDecimal.ZERO
        // The loan as this payment finds it, owed recomputed: a stale stored remainder
        // can't make a payment that repays nothing look like it paid the loan off.
        val before = loan.copy(remainingAmount = owedNow(loan))
        val owed = before.remainingAmount + alreadyRepaid
        val extra = wanted - owed
        if (overflow == LoanOverflow.FLIP_DEBT && extra.signum() > 0 && canFlip(loan)) {
            // Linked in full and turned in the same transaction: a payment linked in
            // full on a loan that never turned would hide it from totals and wipe
            // the old balance instead.
            loanDao.linkTransaction(transactionId, loanId)
            persistContributionOverride(transactionId, wanted)
            keepNote(transactionId, note)
            flipDirection(loan, extra)
            // Turned around: a debt the other way is left, so nothing is paid off.
            return false
        }
        // Capped even at zero (a reopened, fully repaid loan): the payment then
        // counts in full as ordinary income/spend rather than vanishing.
        val capped = if (wanted > owed) owed else contribution
        loanDao.linkTransaction(transactionId, loanId)
        if (capped != null) {
            persistContributionOverride(transactionId, capped)
        }
        keepNote(transactionId, note)
        // Judged from the loan this payment's own recalculation wrote, not a later read.
        return LoanMath.paidOff(before, recalculateRemaining(loanId))
    }

    /**
     * How much a payment of [contribution] (or all of [transactionId] when null)
     * would pay beyond what loan [loanId] still owes, when that extra could turn
     * the loan around ([LoanOverflow.FLIP_DEBT]); null when it pays no more than
     * is owed or the loan can't turn. Callers ask before recording, so the user
     * can choose what the extra is.
     */
    suspend fun flippableOverflow(loanId: Long, transactionId: Long?, contribution: BigDecimal?): BigDecimal? {
        val loan = loanDao.getLoanById(loanId) ?: return null
        val txn = transactionId?.let { transactionDao.getTransactionById(it) }
        val wanted = contribution ?: txn?.amount ?: return null
        val alreadyRepaid = if (txn != null && txn.loanId == loanId) txn.loanContribution ?: txn.amount else BigDecimal.ZERO
        val extra = wanted - (owedNow(loan) + alreadyRepaid)
        return extra.takeIf { it.signum() > 0 && canFlip(loan) }
    }

    /**
     * A loan can turn around only while it's open, holds no split-bill shares
     * (those are always money owed to you, #346), and the person has no other
     * open loan the other way in its currency, which would leave them with two.
     */
    private suspend fun canFlip(loan: LoanEntity): Boolean = loan.status == LoanStatus.ACTIVE && canTurn(loan)

    /** [canFlip] minus the open check: undoing a turn may find the loan settled since. */
    private suspend fun canTurn(loan: LoanEntity): Boolean =
        loanDao.getSharesForLoan(loan.id).isEmpty() && loanDao.borrowedBillAmounts(loan.id).isEmpty() &&
            loanDao.getActiveLoanByPersonAndDirectionAndCurrency(loan.personName, loan.direction.opposite().name, loan.currency) == null

    /**
     * Turns [loan] around after a payment overshot it by [extra]: its money-out
     * and money-in rows swap roles ([LoanMath]), and the principal is set so
     * exactly [extra] is left to repay. A ₹1,000 advance overspent by a ₹1,500
     * bill becomes a ₹1,500 loan with ₹1,000 repaid: ₹500 owed to you.
     */
    private suspend fun flipDirection(loan: LoanEntity, extra: BigDecimal) {
        val direction = loan.direction.opposite()
        val repaid = LoanMath.repaid(direction, loanDao.getLinkedTransactions(loan.id))
        val now = LocalDateTime.now()
        loanDao.updateLoan(
            loan.copy(
                direction = direction,
                originalAmount = repaid + extra,
                remainingAmount = extra,
                status = LoanStatus.ACTIVE,
                settledAt = null,
                updatedAt = now
            )
        )
    }

    /**
     * Records [amount] paid on [loanId] as a new transaction, capped like
     * [recordRepayment]. Null when the loan is gone; otherwise the new row and
     * whether this payment paid the loan off, decided under the repayment lock.
     */
    suspend fun recordManualRepayment(
        loanId: Long,
        amount: BigDecimal,
        personName: String,
        currency: String,
        overflow: LoanOverflow = LoanOverflow.COUNT_AS_OWN
    ): ManualRepayment? {
        require(amount > BigDecimal.ZERO) { "Repayment amount must be positive" }
        // One transaction, as in [recordRepayment]: a principal edit can't slip in between.
        return repaymentLock.withLock {
            database.withTransaction { recordManualRepaymentLocked(loanId, amount, personName, currency, overflow) }
        }
    }

    private suspend fun recordManualRepaymentLocked(
        loanId: Long,
        amount: BigDecimal,
        personName: String,
        currency: String,
        overflow: LoanOverflow,
    ): ManualRepayment? {
        val loan = loanDao.getLoanById(loanId) ?: return null
        require(normalizeCurrency(currency) == normalizeCurrency(loan.currency)) {
            "Repayment and loan currencies must match"
        }
        val owed = owedNow(loan)
        val flip = overflow == LoanOverflow.FLIP_DEBT && amount > owed && canFlip(loan)
        // The loan's own name is the person's canonical display name.
        val name = loan.personName.ifBlank { personName }
        val txType = if (loan.direction == LoanDirection.LENT)
            TransactionType.INCOME else TransactionType.EXPENSE
        val transaction = TransactionEntity(
            amount = amount,
            merchantName = name,
            category = if (txType == TransactionType.INCOME) "Income" else "Others",
            transactionType = txType,
            dateTime = LocalDateTime.now(),
            description = "Loan repayment – $name",
            transactionHash = "loan_repayment_${loanId}_${System.currentTimeMillis()}",
            currency = normalizeCurrency(currency),
            loanId = loanId,
            // Same cap as [recordRepayment]: anything beyond what's owed counts
            // as ordinary income/spend instead of vanishing (#831), unless it
            // turns the loan around.
            loanContribution = if (flip) null else owed.takeIf { amount > it }
        )
        val txId = transactionDao.insertTransaction(transaction)
        if (flip) {
            flipDirection(loan, amount - owed)
            // Turned around: a debt the other way is left, so nothing is paid off.
            return ManualRepayment(txId, paidOff = false)
        }
        val after = recalculateRemaining(loanId)
        return ManualRepayment(txId, paidOff = LoanMath.paidOff(loan.copy(remainingAmount = owed), after))
    }

    /**
     * What would be owed the other way if [transactionId] came off loan [loanId]:
     * the rows left repay more than they lend (or borrow). Unlinking the bill
     * that turned a loan around ([LoanOverflow.FLIP_DEBT]) leaves exactly this,
     * the debt before it. Null when nothing would run the other way, or the loan
     * can't turn (split-bill shares, or the person already has an open loan the
     * other way). The caller offers it; by default unlinking stays as before.
     */
    suspend fun unlinkReversal(transactionId: Long, loanId: Long): BigDecimal? {
        val loan = loanDao.getLoanById(loanId) ?: return null
        val linked = loanDao.getLinkedTransactions(loanId)
        val left = linked.filter { it.id != transactionId }
        // The stored principal can differ from the rows (an edited expected return,
        // or a turn that kept such an edit): carry that difference over, so borrowing
        // ₹1,000 marked to return ₹800 comes back as ₹800 owed, not ₹1,000.
        val adjustment = loan.originalAmount - LoanMath.principal(loan.direction, linked)
        val extra = LoanMath.repaid(loan.direction, left) - LoanMath.principal(loan.direction, left) - adjustment
        return extra.takeIf { it.signum() > 0 && canTurn(loan) }
    }

    /**
     * Takes [transactionId] off loan [loanId]. With [keepReversal], when the
     * rows left run the other way ([unlinkReversal]), the loan turns around to
     * hold that debt instead of being removed or settled: the undo of a turn.
     */
    suspend fun unlinkTransaction(transactionId: Long, loanId: Long, keepReversal: Boolean = false) {
        val reversal = if (keepReversal) unlinkReversal(transactionId, loanId) else null
        if (reversal != null) {
            repaymentLock.withLock {
                database.withTransaction {
                    loanDao.unlinkTransaction(transactionId)
                    loanDao.getLoanById(loanId)?.let { flipDirection(it, reversal) }
                }
            }
            return
        }
        loanDao.unlinkTransaction(transactionId)
        val loan = loanDao.getLoanById(loanId) ?: return
        // Recompute the principal from the remaining CONTRIBUTION transactions
        // (the loan's own direction: LENT->money out, BORROWED->money in).
        // Repayments flow the other way and don't count toward principal.
        // Split-bill shares (#346) are principal too.
        val remainingPrincipal = LoanMath.principal(loan.direction, loanDao.getLinkedTransactions(loanId)) + shareTotal(loanId)
        if (remainingPrincipal.compareTo(BigDecimal.ZERO) == 0) {
            // No principal left — the loan is meaningless. Delete it; deleteLoan's
            // unlinkAllTransactions also detaches any leftover repayment rows so
            // they aren't stranded on a zeroed-out, auto-settled loan
            // (issue #444 / Greptile #445). Covers the sole-transaction case too.
            deleteLoan(loanId)
        } else {
            // Multi-entry loan with contributions remaining: shrink the principal
            // to match, so unlinking a source transaction doesn't leave an
            // inflated originalAmount/remaining.
            if (loan.originalAmount.compareTo(remainingPrincipal) != 0) {
                loanDao.updateLoan(loan.copy(originalAmount = remainingPrincipal, updatedAt = LocalDateTime.now()))
            }
            recalculateRemaining(loanId)
        }
    }

    suspend fun updateOriginalAmount(loanId: Long, newAmount: BigDecimal) {
        val loan = loanDao.getLoanById(loanId) ?: return
        loanDao.updateLoan(
            loan.copy(
                originalAmount = newAmount,
                updatedAt = LocalDateTime.now()
            )
        )
        recalculateRemaining(loanId)
    }

    // Under repaymentLock so a running refreshActiveLoans can't reopen it (see there).
    suspend fun settleLoan(loanId: Long): Unit = repaymentLock.withLock {
        val loan = loanDao.getLoanById(loanId) ?: return@withLock
        loanDao.updateLoan(
            loan.copy(
                status = LoanStatus.SETTLED,
                remainingAmount = BigDecimal.ZERO,
                settledAt = LocalDateTime.now(),
                updatedAt = LocalDateTime.now()
            )
        )
    }

    /** Settles all [loanIds] atomically — same effect as [settleLoan] on each. */
    suspend fun settleLoans(loanIds: List<Long>) = repaymentLock.withLock {
        loanDao.settleLoans(loanIds, LocalDateTime.now())
    }

    suspend fun reopenLoan(loanId: Long) {
        val loan = loanDao.getLoanById(loanId) ?: return
        val remaining = remainingFor(loan)
        loanDao.updateLoan(
            loan.copy(
                status = LoanStatus.ACTIVE,
                remainingAmount = remaining,
                settledAt = null,
                updatedAt = LocalDateTime.now()
            )
        )
    }

    suspend fun deleteLoan(loanId: Long): Unit = database.withTransaction {
        val loan = loanDao.getLoanById(loanId) ?: return@withTransaction
        loanDao.unlinkAllTransactions(loanId)
        // Its split shares go with it, so their bills count that part as your spend again.
        val sharedTransactionIds = loanDao.getSharesForLoan(loanId).map { it.transactionId }
        loanDao.deleteSharesForLoan(loanId)
        sharedTransactionIds.forEach { syncLentSharesTotal(it) }
        loanDao.deleteLoan(loan)
    }

    // ========== Split a bill (#346) ==========

    suspend fun shareAmounts(loanId: Long): List<BigDecimal> = loanDao.getSharesForLoan(loanId).map { it.amount }

    /** Whether [transactionId] has money back linked (#1745), to any row, deleted ones included. */
    suspend fun hasMoneyBack(transactionId: Long): Boolean = database.refundLinkDao().hasLinks(transactionId)

    /** Each person's share of [transactionId], with their loan (null if it's gone). */
    fun observeSplit(transactionId: Long): Flow<List<SplitPerson>> = combine(
        loanDao.observeSharesForTransaction(transactionId),
        loanDao.getAllLoans()
    ) { shares, loans ->
        val byId = loans.associateBy { it.id }
        shares.map { SplitPerson(it, byId[it.loanId]) }
    }

    /**
     * Makes [shares] the people [transactionId] is split with. Each share is
     * money they owe you, on their active LENT loan in the transaction's
     * currency (a new loan if they have none), like "Mark as loan".
     *
     * Saving again edits in place: a changed share moves its loan's principal
     * by the difference and a dropped person's share is undone, so repayments
     * already recorded stay on their loan. An empty list removes the split.
     */
    suspend fun saveSplit(transactionId: Long, shares: List<SplitShare>) = database.withTransaction {
        val txn = requireNotNull(transactionDao.getTransactionById(transactionId)) { "Transaction $transactionId not found" }
        if (shares.isNotEmpty()) {
            require(SplitRules.isBill(txn.transactionType)) { "Only an expense or a card purchase can be split" }
            require(txn.loanId == null) { "Unmark the loan before splitting" }
            requireNoMoneyBack(transactionId)
            require(!loanDao.hasBorrowedBill(transactionId)) { "Somebody else paid this bill" }
            // One model per bill: a reimbursable one comes back whole, not as loan shares.
            require(txn.reimbursementStatus == null) { "A reimbursable bill can't be split" }
            val error = SplitRules.validate(txn.amount, shares)
            require(error == null) { "Invalid split: $error" }
        }

        // Keyed like People: case- and whitespace-insensitive names.
        val wanted = shares.associateBy { normalizePersonName(it.personName) }.toMutableMap()
        for (share in loanDao.getSharesForTransaction(transactionId)) {
            val loan = loanDao.getLoanById(share.loanId)
            val next = loan?.let { wanted.remove(normalizePersonName(it.personName)) }
            if (loan == null || next == null) {
                removeShare(share, loan)
            } else if (next.amount.compareTo(share.amount) != 0) {
                // A settled loan's share is closed: Settle up and a full repayment
                // look the same afterwards, so a new amount can't be told apart
                // from reopening forgiven debt. Reopen the loan first.
                if (loan.status == LoanStatus.SETTLED) throw SettledShareException(loan.personName)
                loanDao.updateShare(share.copy(amount = next.amount))
                setPrincipal(loan, loan.originalAmount + next.amount - share.amount)
            }
        }
        for (share in wanted.values) {
            // Each share is money a person owes you, so it lands on (or creates)
            // their People entry exactly like "Mark as loan" does.
            val person = resolvePerson(share.personName, null)
            val currency = normalizeCurrency(txn.currency)
            val existing = loanDao.getActiveLoanByPersonIdAndDirectionAndCurrency(person.id, LoanDirection.LENT.name, currency)
                ?: loanDao.getActiveLoanByPersonAndDirectionAndCurrency(person.normalizedName, LoanDirection.LENT.name, currency)
            val loanId = if (existing != null) {
                loanDao.updateLoan(
                    existing.copy(
                        personId = existing.personId ?: person.id,
                        originalAmount = existing.originalAmount + share.amount,
                        remainingAmount = existing.remainingAmount + share.amount,
                        updatedAt = LocalDateTime.now()
                    )
                )
                existing.id
            } else {
                loanDao.insertLoan(
                    LoanEntity(
                        personName = person.name,
                        personId = person.id,
                        direction = LoanDirection.LENT,
                        originalAmount = share.amount,
                        remainingAmount = share.amount,
                        currency = txn.currency
                    )
                )
            }
            loanDao.insertShare(LoanShareEntity(transactionId = transactionId, loanId = loanId, amount = share.amount))
        }
        syncLentSharesTotal(transactionId)
    }

    /**
     * Records that [payerName] paid a bill of [billTotal] and [transactionId] is
     * your part of it: the expense keeps counting as spending, and the same
     * amount is owed to the payer.
     */
    suspend fun saveBorrowedBill(transactionId: Long, payerName: String, billTotal: BigDecimal) = database.withTransaction {
        val txn = requireNotNull(transactionDao.getTransactionById(transactionId)) { "Transaction $transactionId not found" }
        require(txn.transactionType == TransactionType.EXPENSE && txn.loanId == null) { "Only an unlinked expense can be owed" }
        require(loanDao.getSharesForTransaction(transactionId).isEmpty()) { "This bill is split" }
        require(!loanDao.hasBorrowedBill(transactionId)) { "Already recorded" }
        // One model per bill: what you owe the payer isn't also money back or reimbursable.
        requireNoMoneyBack(transactionId)
        require(txn.reimbursementStatus == null) { "A reimbursable bill can't be owed" }
        val person = resolvePerson(payerName, null)
        val currency = normalizeCurrency(txn.currency)
        val existing = loanDao.getActiveLoanByPersonIdAndDirectionAndCurrency(person.id, LoanDirection.BORROWED.name, currency)
            ?: loanDao.getActiveLoanByPersonAndDirectionAndCurrency(person.normalizedName, LoanDirection.BORROWED.name, currency)
        val loanId = if (existing != null) {
            loanDao.updateLoan(
                existing.copy(
                    personId = existing.personId ?: person.id,
                    originalAmount = existing.originalAmount + txn.amount,
                    remainingAmount = existing.remainingAmount + txn.amount,
                    updatedAt = LocalDateTime.now(),
                ),
            )
            existing.id
        } else {
            loanDao.insertLoan(
                LoanEntity(
                    personName = person.name,
                    personId = person.id,
                    direction = LoanDirection.BORROWED,
                    originalAmount = txn.amount,
                    remainingAmount = txn.amount,
                    currency = currency,
                ),
            )
        }
        database.peopleGroupDao().insertBorrowed(
            com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity(transactionId, loanId, txn.amount, billTotal),
        )
    }

    /** Makes the debt follow an edited expense. A settled loan must be reopened first. */
    suspend fun syncBorrowedBill(transactionId: Long) = database.withTransaction {
        val dao = database.peopleGroupDao()
        val bill = dao.borrowed(transactionId) ?: return@withTransaction
        val txn = transactionDao.getTransactionById(transactionId) ?: return@withTransaction
        val loan = loanDao.getLoanById(bill.loanId) ?: return@withTransaction
        if (txn.amount.compareTo(bill.amount) == 0) return@withTransaction
        require(txn.currency.equals(loan.currency, ignoreCase = true)) { "Currency differs from the loan" }
        if (loan.status == LoanStatus.SETTLED) throw SettledShareException(loan.personName)
        dao.updateBorrowed(bill.copy(amount = txn.amount))
        setPrincipal(loan, loan.originalAmount + txn.amount - bill.amount)
    }

    /** Undoes [saveBorrowedBill]: the expense stays, nothing is owed for it. */
    suspend fun removeBorrowedBill(transactionId: Long) = database.withTransaction {
        val dao = database.peopleGroupDao()
        val bill = dao.borrowed(transactionId) ?: return@withTransaction
        dao.deleteBorrowed(transactionId)
        dao.clearBill(transactionId)
        val loan = loanDao.getLoanById(bill.loanId) ?: return@withTransaction
        takeOffPrincipal(loan, bill.amount)
    }

    /**
     * Undoes one share: it comes off its loan's principal. The loan goes only
     * when that leaves nothing: principal kept without a bill (a deleted bill's
     * debt, a restored loan, an edited amount) or other linked money keeps it.
     */
    private suspend fun removeShare(share: LoanShareEntity, loan: LoanEntity?) {
        loanDao.deleteShare(share)
        if (loan != null) takeOffPrincipal(loan, share.amount)
    }

    private suspend fun takeOffPrincipal(loan: LoanEntity, amount: BigDecimal) {
        val left = loan.originalAmount - amount
        val otherPrincipal = LoanMath.principal(loan.direction, loanDao.getLinkedTransactions(loan.id)) + shareTotal(loan.id)
        val principal = when {
            left.signum() > 0 -> left
            otherPrincipal.signum() > 0 -> otherPrincipal
            else -> return deleteLoan(loan.id)
        }
        setPrincipal(loan, principal)
    }

    /**
     * Sets a loan's principal after a share changed. A settled loan stays
     * settled with only its principal moved (that only happens when a share
     * is removed; edits are refused): Settle up records no repayment, so
     * recomputing what's left would reopen it for everything forgiven.
     */
    private suspend fun setPrincipal(loan: LoanEntity, principal: BigDecimal) {
        loanDao.updateLoan(loan.copy(originalAmount = principal, updatedAt = LocalDateTime.now()))
        if (loan.status != LoanStatus.SETTLED) recalculateRemaining(loan.id)
    }

    // Every share, a soft-deleted bill's too: deleting a bill leaves its debt
    // standing (like a loan-linked bill), so the debt still holds the loan up.
    private suspend fun shareTotal(loanId: Long): BigDecimal =
        (loanDao.getSharesForLoan(loanId).map { it.amount } + loanDao.borrowedBillAmounts(loanId)).fold(BigDecimal.ZERO, BigDecimal::add)

    /** Recomputes [TransactionEntity.lentSharesTotal] from the transaction's share rows. */
    suspend fun syncLentSharesTotal(transactionId: Long) = transactionDao.syncLentSharesTotal(transactionId)

    private suspend fun remainingFor(loan: LoanEntity): BigDecimal =
        LoanMath.remaining(loan.originalAmount, LoanMath.repaid(loan.direction, loanDao.getLinkedTransactions(loan.id)))

    /**
     * What a new repayment may repay: recomputed for an active loan, so a
     * remainder stored before #876 can't let it over-repay; a settled loan's
     * stored zero stands (Settle up records no repayment).
     */
    private suspend fun owedNow(loan: LoanEntity): BigDecimal =
        if (loan.status == LoanStatus.ACTIVE) remainingFor(loan) else loan.remainingAmount

    /**
     * Re-derives what's left on each active loan. Loans saved before #876 never
     * counted a repayment typed CREDIT/TRANSFER, so their stored remainder is
     * too high until recomputed; this fixes them when Loans opens. Writes only
     * on a change, and never touches a settled loan (Settle up records no
     * repayment, so recomputing would reopen forgiven debt). Settling takes
     * the same lock, so a loan can't be settled between the read and the write.
     *
     * Only the remainder moves, never the status: a repair must not settle a
     * loan behind the user's back. Settling stays an explicit action.
     */
    suspend fun refreshActiveLoans() = repaymentLock.withLock {
        loanDao.getActiveLoans().first().forEach { listed -> refreshRemaining(listed.id) }
    }

    /** [refreshActiveLoans] for one loan: after a row on it comes back from the Trash. */
    suspend fun refreshLoan(loanId: Long) = repaymentLock.withLock { refreshRemaining(loanId) }

    private suspend fun refreshRemaining(loanId: Long) {
        val loan = loanDao.getLoanById(loanId)?.takeIf { it.status == LoanStatus.ACTIVE } ?: return
        val remaining = remainingFor(loan)
        if (remaining.compareTo(loan.remainingAmount) != 0) loanDao.updateLoan(loan.copy(remainingAmount = remaining))
    }

    /** Re-derives [loanId]'s remainder and status; returns the loan as written, null when gone. */
    private suspend fun recalculateRemaining(loanId: Long): LoanEntity? {
        val loan = loanDao.getLoanById(loanId) ?: return null
        val remaining = remainingFor(loan)
        val newStatus = if (remaining <= BigDecimal.ZERO) LoanStatus.SETTLED else LoanStatus.ACTIVE
        val updated = loan.copy(
            remainingAmount = remaining,
            status = newStatus,
            settledAt = if (newStatus == LoanStatus.SETTLED) LocalDateTime.now() else null,
            updatedAt = LocalDateTime.now()
        )
        loanDao.updateLoan(updated)
        return updated
    }
}

data class PersonLoanSummary(
    val personId: Long,
    val personName: String,
    val lentByCurrency: Map<String, BigDecimal> = emptyMap(),
    val borrowedByCurrency: Map<String, BigDecimal> = emptyMap(),
    val netByCurrency: Map<String, BigDecimal> = emptyMap(),
    val activeLoanCount: Int = 0,
    val hasSettledLoans: Boolean = false,
)

internal fun summarizePersonLoans(
    personId: Long,
    personName: String,
    loans: List<LoanEntity>,
): PersonLoanSummary {
    val activeLoans = loans.filter { it.status == LoanStatus.ACTIVE }
    fun totals(direction: LoanDirection): Map<String, BigDecimal> = activeLoans
        .filter { it.direction == direction }
        .groupBy { normalizeCurrency(it.currency) }
        .mapValues { (_, currencyLoans) ->
            currencyLoans.fold(BigDecimal.ZERO) { total, loan -> total + loan.remainingAmount }
        }
        .filterValues { it.compareTo(BigDecimal.ZERO) != 0 }

    val lent = totals(LoanDirection.LENT)
    val borrowed = totals(LoanDirection.BORROWED)
    val net = (lent.keys + borrowed.keys).associateWith { currency ->
        (lent[currency] ?: BigDecimal.ZERO) - (borrowed[currency] ?: BigDecimal.ZERO)
    }.filterValues { it.compareTo(BigDecimal.ZERO) != 0 }

    return PersonLoanSummary(
        personId = personId,
        personName = personName.ifBlank { loans.firstOrNull()?.personName.orEmpty() },
        lentByCurrency = lent,
        borrowedByCurrency = borrowed,
        netByCurrency = net,
        activeLoanCount = activeLoans.size,
        hasSettledLoans = loans.any { it.status == LoanStatus.SETTLED },
    )
}

internal fun normalizePersonName(name: String): String = name.trim().lowercase(Locale.ROOT)

internal fun normalizeCurrency(currency: String): String = currency.trim().uppercase(Locale.ROOT)

internal fun manualLoanTransaction(
    personName: String,
    direction: LoanDirection,
    amount: BigDecimal,
    currency: String,
    note: String?,
    dateTime: LocalDateTime,
): TransactionEntity {
    val transactionType = if (direction == LoanDirection.LENT) {
        TransactionType.EXPENSE
    } else {
        TransactionType.INCOME
    }
    return TransactionEntity(
        amount = amount,
        merchantName = personName,
        category = if (transactionType == TransactionType.INCOME) "Income" else "Others",
        transactionType = transactionType,
        dateTime = dateTime,
        description = note?.trim()?.takeIf(String::isNotBlank),
        transactionHash = "manual_loan_${UUID.randomUUID()}",
        currency = currency,
        createdAt = dateTime,
        updatedAt = dateTime,
    )
}
