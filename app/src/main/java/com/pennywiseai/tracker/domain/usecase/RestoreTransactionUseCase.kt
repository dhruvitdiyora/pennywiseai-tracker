package com.pennywiseai.tracker.domain.usecase

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.withTransaction
import com.pennywiseai.tracker.data.manager.SmsTransferLinker
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Why a row in the Trash stays there. */
enum class TrashRefusal {
    /** The same transaction is in the list again (entered again, or the app kept its twin): it would count twice. */
    ALREADY_IN_LIST,

    /** Its loan is settled now: a repayment or the money lent coming back would change a closed loan. */
    LOAN_SETTLED,

    /** It isn't in the database any more (removed by "Delete all transactions"). */
    GONE,
}

/** What a restore from the Trash did: the rows back in the list, and the ones kept with why. */
data class TrashRestoreResult(val restored: List<Long>, val refused: Map<Long, TrashRefusal>)

/**
 * Domain Use Case for restoring soft-deleted financial transactions.
 * Atomically un-deletes transactions and reapplies account balance effects.
 * Idempotent: safe against repeated invocation / duplicate undo actions.
 */
@Singleton
open class RestoreTransactionUseCase @Inject constructor(
    private val database: PennyWiseDatabase,
    private val transactionRepository: TransactionRepository,
    private val accountBalanceRepository: AccountBalanceRepository,
    /** Re-pairs transfers with receiving SMS around the rows restored; null in tests that don't need it. */
    private val transferLinker: SmsTransferLinker? = null,
    /** Works out what is left on a loan a restored row is on; null in tests that don't need it. */
    private val loanRepository: LoanRepository? = null,
) {
    internal open suspend fun <R> runInTransaction(block: suspend () -> R): R =
        database.withTransaction(block)

    /**
     * Restores a single soft-deleted [transaction] entity and updates the account balance.
     * No-op if transaction is not soft-deleted.
     */
    suspend operator fun invoke(transaction: TransactionEntity) {
        if (!transaction.isDeleted) return
        val restored = runInTransaction {
            val current = transactionRepository.getTransactionById(transaction.id) ?: transaction
            if (!current.isDeleted) return@runInTransaction false
            accountBalanceRepository.restoreWithBalanceShift(current) { transactionRepository.undoDeleteTransaction(current) }
            true
        }
        if (restored) transferLinker?.settleChanged(listOf(transaction.id))
    }

    /**
     * Bulk restores a collection of soft-deleted [transactions] within a single database transaction.
     */
    suspend operator fun invoke(transactions: List<TransactionEntity>) {
        val targets = transactions.filter { it.isDeleted }
        if (targets.isEmpty()) return
        val restored = runInTransaction {
            targets.mapNotNull { transaction ->
                val current = transactionRepository.getTransactionById(transaction.id) ?: transaction
                if (!current.isDeleted) return@mapNotNull null
                accountBalanceRepository.restoreWithBalanceShift(current) { transactionRepository.undoDeleteTransaction(current) }
                current.id
            }
        }
        if (restored.isNotEmpty()) transferLinker?.settleChanged(restored)
    }

    /**
     * Restores rows from the Trash, by id, through the same path as Undo. Unlike Undo's
     * snapshot, a row may have been deleted weeks ago, so each is read back and checked first:
     *
     * - a copy of it is in the list again ([TrashRefusal.ALREADY_IN_LIST]): kept, never doubled;
     * - its loan is settled now ([TrashRefusal.LOAN_SETTLED]): kept;
     * - a loan, trip or profile it named is gone: it comes back without it, as deleting those
     *   does to every row;
     * - its hash keeps the `DELETED_<id>_` mark, as after Undo and the website's Restore: the
     *   plain hash may belong to a newer row, and a rescan knows the SMS by its text anyway.
     *
     * A row on an active loan has what is left on that loan worked out again afterwards.
     */
    suspend fun fromTrash(ids: List<Long>): TrashRestoreResult {
        val refused = linkedMapOf<Long, TrashRefusal>()
        val loans = mutableSetOf<Long>()
        val restored = runInTransaction {
            ids.distinct().mapNotNull { id ->
                val current = transactionRepository.getTransactionById(id)
                if (current == null) {
                    refused[id] = TrashRefusal.GONE
                    return@mapNotNull null
                }
                if (!current.isDeleted) return@mapNotNull null
                trashRefusal(current)?.let {
                    refused[id] = it
                    return@mapNotNull null
                }
                val dao = database.transactionDao()
                dao.clearDanglingLoan(id)
                dao.clearDanglingProfile(id)
                dao.clearDanglingGroup(id)
                val row = transactionRepository.getTransactionById(id) ?: return@mapNotNull null
                accountBalanceRepository.restoreWithBalanceShift(row) { transactionRepository.undoDeleteTransaction(row) }
                row.loanId?.let(loans::add)
                id
            }
        }
        if (restored.isNotEmpty()) transferLinker?.settleChanged(restored)
        // After the commit: the loan lock must not be taken inside a database transaction.
        loans.forEach { loanRepository?.refreshLoan(it) }
        return TrashRestoreResult(restored, refused)
    }

    private suspend fun trashRefusal(row: TransactionEntity): TrashRefusal? {
        val dao = database.transactionDao()
        if (dao.hasLiveCopy(row.id) || dao.liveRowHasHash(plainHash(row), row.id)) return TrashRefusal.ALREADY_IN_LIST
        val loan = row.loanId?.let { database.loanDao().getLoanById(it) }
        if (loan?.status == LoanStatus.SETTLED) return TrashRefusal.LOAN_SETTLED
        return null
    }

    internal companion object {
        /** The hash the row had before it was deleted (each delete adds one `DELETED_<id>_`). */
        fun plainHash(row: TransactionEntity): String {
            val mark = "DELETED_${row.id}_"
            var hash = row.transactionHash
            while (hash.startsWith(mark)) hash = hash.removePrefix(mark)
            return hash
        }
    }
}
