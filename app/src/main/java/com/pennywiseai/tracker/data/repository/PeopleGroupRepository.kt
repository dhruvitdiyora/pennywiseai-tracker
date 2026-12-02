package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.GroupShare
import com.pennywiseai.tracker.data.database.dao.PeopleGroupDao
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupMemberEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class PeopleGroup(val id: Long, val name: String, val members: List<PersonEntity>)

/** Saved lists of people to split bills with, and which bills were split with them. */
@Singleton
class PeopleGroupRepository @Inject constructor(
    private val dao: PeopleGroupDao,
    private val database: PennyWiseDatabase,
) {
    val groups: Flow<List<PeopleGroup>> = combine(dao.observeGroups(), dao.observeMembers()) { groups, members ->
        val byGroup = members.groupBy({ it.groupId }, { it.person })
        groups.map { PeopleGroup(it.id, it.name, byGroup[it.id].orEmpty()) }
    }

    /** Everyone in People, to pick members from. */
    val knownNames: Flow<List<String>> = database.personDao().getActivePeople().map { all -> all.map { it.name } }

    fun observeShares(groupId: Long): Flow<List<GroupShare>> = dao.observeShares(groupId)

    fun observeBorrowed(groupId: Long): Flow<List<GroupShare>> = dao.observeBorrowed(groupId)

    fun observeBorrowedBill(transactionId: Long): Flow<BorrowedBillEntity?> = dao.observeBorrowedBill(transactionId)

    suspend fun groupIdOf(transactionId: Long): Long? = dao.groupIdOf(transactionId)

    /** Creates ([id] null) or updates a group; past bills keep their shares. */
    suspend fun save(id: Long?, name: String, memberIds: Collection<Long>): Long = database.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Group name cannot be blank" }
        val existing = id?.let { dao.group(it) }
        val groupId = if (existing == null) {
            dao.insertGroup(PeopleGroupEntity(name = trimmed))
        } else {
            dao.updateGroup(existing.copy(name = trimmed, updatedAt = LocalDateTime.now()))
            existing.id
        }
        dao.clearMembers(groupId)
        memberIds.toSet().forEach { dao.insertMember(PeopleGroupMemberEntity(groupId, it)) }
        groupId
    }

    suspend fun delete(id: Long) = dao.deleteGroup(id)

    suspend fun setBillGroup(transactionId: Long, groupId: Long?) {
        if (groupId == null) dao.clearBill(transactionId) else dao.setBill(PeopleGroupBillEntity(transactionId, groupId))
    }
}
