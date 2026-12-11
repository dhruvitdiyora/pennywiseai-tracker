package com.pennywiseai.tracker.data.backup

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import kotlinx.coroutines.CancellationException
import java.util.UUID

/**
 * Restores people groups, their members and bills, and bills somebody else
 * paid. Both strategies share this: ids always go through the maps. A group
 * already here (same `uid`) wins as it is, so a repeat merge changes nothing; a
 * link whose person, bill or loan didn't restore is skipped and counted.
 */
internal suspend fun importPeopleGroups(
    database: PennyWiseDatabase,
    backup: DatabaseSnapshot,
    personIdFor: (Long) -> Long?,
    loanIdFor: (Long) -> Long?,
    transactionIdMap: Map<Long, Long>,
    onSkip: () -> Unit,
) {
    val dao = database.peopleGroupDao()
    val local = dao.allGroups().associateBy { it.uid }
    val groupIds = HashMap<Long, Long>()
    val inserted = HashSet<Long>()

    suspend fun <T> each(rows: List<T>, block: suspend (T) -> Unit) = rows.forEach { row ->
        try {
            block(row)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onSkip()
        }
    }

    each(backup.peopleGroups) { group ->
        val uid = group.uid.ifBlank { UUID.randomUUID().toString() }
        groupIds[group.id] = local[uid]?.id ?: dao.insertGroup(group.copy(id = 0, uid = uid)).also { inserted += it }
    }
    each(backup.peopleGroupMembers) { member ->
        val groupId = checkNotNull(groupIds[member.groupId])
        if (groupId in inserted) {
            dao.insertMember(member.copy(groupId = groupId, personId = checkNotNull(personIdFor(member.personId))))
        }
    }
    each(backup.peopleGroupBills) { bill ->
        val transactionId = checkNotNull(transactionIdMap[bill.transactionId])
        dao.insertBillIfAbsent(bill.copy(transactionId = transactionId, groupId = checkNotNull(groupIds[bill.groupId])))
    }
    each(backup.borrowedBills) { bill ->
        val transactionId = checkNotNull(transactionIdMap[bill.transactionId])
        if (dao.borrowed(transactionId) != null) return@each
        val loanId = checkNotNull(loanIdFor(bill.loanId))
        check(database.loanDao().getLoanById(loanId)?.direction == LoanDirection.BORROWED)
        dao.insertBorrowed(bill.copy(transactionId = transactionId, loanId = loanId))
    }
}
