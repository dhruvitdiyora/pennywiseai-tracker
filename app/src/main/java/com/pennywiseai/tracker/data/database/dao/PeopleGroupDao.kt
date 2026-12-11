package com.pennywiseai.tracker.data.database.dao

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupMemberEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/** A group member with the group they're in. */
data class GroupPerson(
    @Embedded val person: PersonEntity,
    @ColumnInfo(name = "member_group_id") val groupId: Long,
)

/** One person's share of a group's bill. */
data class GroupShare(
    @Embedded val transaction: TransactionEntity,
    @ColumnInfo(name = "share_loan_id") val loanId: Long,
    @ColumnInfo(name = "share_amount") val amount: BigDecimal,
)

@Dao
interface PeopleGroupDao {
    @Query("SELECT * FROM people_groups ORDER BY name COLLATE NOCASE ASC")
    fun observeGroups(): Flow<List<PeopleGroupEntity>>

    @Query(
        "SELECT p.*, m.group_id AS member_group_id FROM people p " +
            "INNER JOIN people_group_members m ON m.person_id = p.id WHERE p.is_archived = 0 ORDER BY p.name COLLATE NOCASE ASC",
    )
    fun observeMembers(): Flow<List<GroupPerson>>

    /** Shares of the group's bills that aren't deleted, newest bill first. */
    @Query(
        "SELECT t.*, s.loan_id AS share_loan_id, s.amount AS share_amount FROM people_group_bills b " +
            "INNER JOIN transactions t ON t.id = b.transaction_id INNER JOIN loan_shares s ON s.transaction_id = t.id " +
            "WHERE b.group_id = :groupId AND t.is_deleted = 0 ORDER BY t.date_time DESC, s.id",
    )
    fun observeShares(groupId: Long): Flow<List<GroupShare>>

    /** The group's bills somebody else paid, newest first. */
    @Query(
        "SELECT t.*, bb.loan_id AS share_loan_id, bb.amount AS share_amount FROM people_group_bills b " +
            "INNER JOIN transactions t ON t.id = b.transaction_id INNER JOIN borrowed_bills bb ON bb.transaction_id = t.id " +
            "WHERE b.group_id = :groupId AND t.is_deleted = 0 ORDER BY t.date_time DESC",
    )
    fun observeBorrowed(groupId: Long): Flow<List<GroupShare>>

    @Query("SELECT * FROM people_groups")
    suspend fun allGroups(): List<PeopleGroupEntity>

    @Query("SELECT * FROM people_group_members")
    suspend fun allMembers(): List<PeopleGroupMemberEntity>

    @Query("SELECT * FROM people_group_bills")
    suspend fun allBills(): List<PeopleGroupBillEntity>

    @Query("SELECT * FROM borrowed_bills")
    suspend fun allBorrowed(): List<BorrowedBillEntity>

    @Query("SELECT * FROM people_groups WHERE id = :id")
    suspend fun group(id: Long): PeopleGroupEntity?

    @Query("SELECT group_id FROM people_group_bills WHERE transaction_id = :transactionId")
    suspend fun groupIdOf(transactionId: Long): Long?

    @Query("SELECT * FROM borrowed_bills WHERE transaction_id = :transactionId")
    suspend fun borrowed(transactionId: Long): BorrowedBillEntity?

    @Query("SELECT * FROM borrowed_bills WHERE transaction_id = :transactionId")
    fun observeBorrowedBill(transactionId: Long): Flow<BorrowedBillEntity?>

    @Insert
    suspend fun insertGroup(group: PeopleGroupEntity): Long

    @Update
    suspend fun updateGroup(group: PeopleGroupEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMember(member: PeopleGroupMemberEntity): Long

    @Query("DELETE FROM people_group_members WHERE group_id = :groupId")
    suspend fun clearMembers(groupId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setBill(bill: PeopleGroupBillEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBillIfAbsent(bill: PeopleGroupBillEntity): Long

    @Query("DELETE FROM people_group_bills WHERE transaction_id = :transactionId")
    suspend fun clearBill(transactionId: Long)

    @Insert
    suspend fun insertBorrowed(bill: BorrowedBillEntity)

    @Update
    suspend fun updateBorrowed(bill: BorrowedBillEntity)

    @Query("DELETE FROM borrowed_bills WHERE transaction_id = :transactionId")
    suspend fun deleteBorrowed(transactionId: Long)

    @Query("DELETE FROM people_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("DELETE FROM people_groups")
    suspend fun deleteAllGroups()
}
