package com.pennywiseai.tracker.data.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

/** A saved list of people to split bills with ("Flatmates"). Not a [TransactionGroupEntity]. */
@Entity(
    tableName = "people_groups",
    indices = [Index(value = ["uid"], unique = true)],
)
@Serializable
data class PeopleGroupEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    /** Stable identity carried through backups; merge-restore dedups on it. */
    @ColumnInfo(name = "uid")
    val uid: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "name")
    val name: String = "",

    @ColumnInfo(name = "created_at")
    @Contextual
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @ColumnInfo(name = "updated_at")
    @Contextual
    val updatedAt: LocalDateTime = LocalDateTime.now(),
)

@Entity(
    tableName = "people_group_members",
    primaryKeys = ["group_id", "person_id"],
    foreignKeys = [
        ForeignKey(entity = PeopleGroupEntity::class, parentColumns = ["id"], childColumns = ["group_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["person_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("person_id")],
)
@Serializable
data class PeopleGroupMemberEntity(
    @ColumnInfo(name = "group_id")
    val groupId: Long = 0,

    @ColumnInfo(name = "person_id")
    val personId: Long = 0,
)

/** The group a bill was split with. A bill belongs to one group at most. */
@Entity(
    tableName = "people_group_bills",
    foreignKeys = [
        ForeignKey(entity = PeopleGroupEntity::class, parentColumns = ["id"], childColumns = ["group_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("group_id")],
)
@Serializable
data class PeopleGroupBillEntity(
    @PrimaryKey
    @ColumnInfo(name = "transaction_id")
    val transactionId: Long = 0,

    @ColumnInfo(name = "group_id")
    val groupId: Long = 0,
)

/**
 * A bill somebody else paid: [transactionId] is an expense of your part only,
 * and [amount] of it is on the BORROWED loan [loanId]. The expense isn't linked
 * through `transactions.loan_id`, which would stop it counting as spending.
 */
@Entity(
    tableName = "borrowed_bills",
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = LoanEntity::class, parentColumns = ["id"], childColumns = ["loan_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("loan_id")],
)
@Serializable
data class BorrowedBillEntity(
    @PrimaryKey
    @ColumnInfo(name = "transaction_id")
    val transactionId: Long = 0,

    @ColumnInfo(name = "loan_id")
    val loanId: Long = 0,

    /** Your part, in the transaction's currency. */
    @ColumnInfo(name = "amount")
    @Contextual
    val amount: BigDecimal = BigDecimal.ZERO,

    /** The whole bill the payer paid, for display. */
    @ColumnInfo(name = "bill_total")
    @Contextual
    val billTotal: BigDecimal = BigDecimal.ZERO,
)
