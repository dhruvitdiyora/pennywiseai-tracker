package com.pennywiseai.tracker.data.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** What happened to a fixed-term plan's loan on a [LoanEventEntity.date]. */
@Serializable
enum class LoanEventType {
    /** An extra payment of principal ([LoanEventEntity.amount]) on top of the EMI. */
    PREPAYMENT,

    /** The annual rate moved to [LoanEventEntity.newRate] (a floating-rate reset). */
    RATE_CHANGE,

    /** The loan was paid off early with [LoanEventEntity.amount] (or the outstanding principal). */
    FORECLOSURE,

    /** The lender's statement says the outstanding principal is [LoanEventEntity.amount]. */
    STATEMENT_REBASE,
}

/** How the lender reshaped the plan after a [LoanEventType.PREPAYMENT] or [LoanEventType.RATE_CHANGE]. */
@Serializable
enum class LoanEventEffect {
    /** Prepayment: same end date, smaller EMI. */
    REDUCE_EMI,

    /** Prepayment: same EMI, earlier end date. */
    REDUCE_TENURE,

    /** Rate change: same EMI, the tenure stretches (or shrinks on a rate cut). */
    KEEP_EMI_EXTEND_TENURE,

    /** Rate change: same end date, the EMI is recomputed. */
    RAISE_EMI,

    /** Rate change: the lender set a new EMI ([LoanEventEntity.newEmi]) and the tenure follows. */
    BOTH,
}

/**
 * One dated change to a fixed-term plan (a prepayment, a rate reset, a
 * foreclosure or a match to the lender's statement). The EMI schedule replays a
 * plan's events in date order over its base terms.
 *
 * No foreign key to `subscriptions` on purpose: the mandate path re-inserts a
 * plan with REPLACE, which a cascade would turn into a wipe of its history.
 * Deleting a plan deletes its events explicitly instead.
 *
 * ## Backup contract (#414)
 * Every field has a Kotlin default so an older backup that omits any key still
 * restores (docs/backup-format.md, enforced by `BackupSchemaGuardTest`).
 */
@Entity(
    tableName = "loan_events",
    indices = [Index("subscription_id"), Index(value = ["uid"], unique = true)],
)
@Serializable
data class LoanEventEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    /** Stable identity carried through backups; merge-restore dedups on it. */
    @ColumnInfo(name = "uid")
    val uid: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "subscription_id")
    val subscriptionId: Long = 0,

    @ColumnInfo(name = "date")
    @Contextual
    val date: LocalDate = LocalDate.now(),

    @ColumnInfo(name = "type")
    val type: LoanEventType = LoanEventType.PREPAYMENT,

    /** Prepaid, foreclosure or statement principal, in the plan's currency. */
    @ColumnInfo(name = "amount", defaultValue = "NULL")
    @Contextual
    val amount: BigDecimal? = null,

    /** New annual rate in percent, for a rate change. */
    @ColumnInfo(name = "new_rate", defaultValue = "NULL")
    @Contextual
    val newRate: BigDecimal? = null,

    @ColumnInfo(name = "effect", defaultValue = "NULL")
    val effect: LoanEventEffect? = null,

    /** The EMI the lender set, for [LoanEventEffect.BOTH]. */
    @ColumnInfo(name = "new_emi", defaultValue = "NULL")
    @Contextual
    val newEmi: BigDecimal? = null,

    /** The payment transaction, when the user linked one. No foreign key. */
    @ColumnInfo(name = "transaction_id", defaultValue = "NULL")
    val transactionId: Long? = null,

    @ColumnInfo(name = "note", defaultValue = "NULL")
    val note: String? = null,

    @ColumnInfo(name = "created_at")
    @Contextual
    val createdAt: LocalDateTime = LocalDateTime.now(),
)
