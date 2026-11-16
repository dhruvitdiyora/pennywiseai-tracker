package com.pennywiseai.tracker.data.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * A spend target on one card: annual-fee waiver, a milestone, or the user's
 * own target. Copied from the card catalog when a card is picked, then owned
 * by the user (they can change the target or add their own).
 *
 * Progress is derived from the card's transactions, never stored.
 *
 * ## Backup contract (#414)
 * Every field has a Kotlin default so an older backup that omits any key still
 * restores (docs/backup-format.md, enforced by `BackupSchemaGuardTest`).
 */
@Entity(
    tableName = "card_spend_goals",
    indices = [Index(value = ["card_id", "goal_key"], unique = true)]
)
@Serializable
data class CardSpendGoalEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    /** `cards.id` of the card the goal belongs to. */
    @ColumnInfo(name = "card_id")
    val cardId: Long = 0,

    /** The catalog goal's id ("fee-waiver"), or a generated key for a user goal. */
    @ColumnInfo(name = "goal_key")
    val goalKey: String = "",

    /** A `SpendGoalKind` name: FEE_WAIVER, MILESTONE or TARGET. */
    @ColumnInfo(name = "kind")
    val kind: String = "MILESTONE",

    /** Qualifying spend needed in the period, in [currency]. */
    @ColumnInfo(name = "target")
    @Contextual
    val target: BigDecimal = BigDecimal.ZERO,

    /** The card's billing currency. */
    @ColumnInfo(name = "currency")
    val currency: String = "INR",

    /** A `RewardPeriod` name, e.g. CARD_YEAR. */
    @ColumnInfo(name = "period")
    val period: String = "CARD_YEAR",

    /** What hitting the target gives ("Annual fee waived"). */
    @ColumnInfo(name = "benefit")
    val benefit: String? = null,

    @ColumnInfo(name = "repeatable")
    val repeatable: Boolean = false,

    /** True for goals that came with the catalog card; replaced when the card is re-picked. */
    @ColumnInfo(name = "from_catalog")
    val fromCatalog: Boolean = false,

    @ColumnInfo(name = "created_at")
    @Contextual
    val createdAt: LocalDateTime = LocalDateTime.now(),
)

/**
 * A learned answer for one merchant on one card: which reward tier it earns
 * in, how it is paid, or that it earns nothing. Saved when the user corrects
 * or answers a transaction, and applied to that merchant's other transactions
 * on the same card (shown as *Learned*). Mirrors [MerchantMappingEntity],
 * which does the same for categories.
 *
 * ## Backup contract (#414)
 * Every field has a Kotlin default (docs/backup-format.md).
 */
@Entity(
    tableName = "reward_hints",
    indices = [Index(value = ["card_id", "merchant"], unique = true)]
)
@Serializable
data class RewardHintEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    /** `cards.id`: the same merchant can earn 10% on one card and 1% on another. */
    @ColumnInfo(name = "card_id")
    val cardId: Long = 0,

    /** Merchant name normalized by `RewardSignals.normalizeMerchant`. */
    @ColumnInfo(name = "merchant")
    val merchant: String = "",

    @ColumnInfo(name = "tier_id")
    val tierId: String? = null,

    /** A `RewardChannel` name. */
    @ColumnInfo(name = "channel")
    val channel: String? = null,

    @ColumnInfo(name = "excluded")
    val excluded: Boolean? = null,

    @ColumnInfo(name = "times_confirmed")
    val timesConfirmed: Int = 1,

    @ColumnInfo(name = "updated_at")
    @Contextual
    val updatedAt: LocalDateTime = LocalDateTime.now(),
)
