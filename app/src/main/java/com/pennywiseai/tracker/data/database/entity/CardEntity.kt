package com.pennywiseai.tracker.data.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Entity representing a debit or credit card.
 * 
 * Debit cards can be linked to bank accounts via accountLast4.
 * Credit cards are standalone (accountLast4 is null).
 */
@Entity(
    tableName = "cards",
    indices = [
        Index(value = ["bank_name", "card_last4"], unique = true),
        Index(value = ["card_last4"]),
        Index(value = ["account_last4"])
    ]
)
@Serializable
data class CardEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    
    @ColumnInfo(name = "card_last4")
    val cardLast4: String,
    
    @ColumnInfo(name = "card_type")
    val cardType: CardType,
    
    @ColumnInfo(name = "bank_name")
    val bankName: String,
    
    @ColumnInfo(name = "account_last4")
    val accountLast4: String? = null,  // Links to AccountBalanceEntity for debit cards
    
    @ColumnInfo(name = "nickname")
    val nickname: String? = null,
    
    @ColumnInfo(name = "is_active", defaultValue = "1")
    val isActive: Boolean = true,
    
    // Balance tracking for card transactions
    @ColumnInfo(name = "last_balance")
    @Contextual
    val lastBalance: BigDecimal? = null,
    
    @ColumnInfo(name = "last_balance_source")
    val lastBalanceSource: String? = null,  // SMS snippet for debugging
    
    @ColumnInfo(name = "last_balance_date")
    @Contextual
    val lastBalanceDate: LocalDateTime? = null,

    @ColumnInfo(name = "created_at")
    @Contextual
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @ColumnInfo(name = "updated_at")
    @Contextual
    val updatedAt: LocalDateTime = LocalDateTime.now(),

    @ColumnInfo(name = "currency", defaultValue = "INR")
    val currency: String = "INR",

    // ---- Card rewards (docs/card-rewards-design.md). All nullable with a
    // Kotlin default, so older backups restore (Hard Constraint 3). ----

    /** Id of the card in the bundled catalog (`assets/rewards/in.min.json`), when the user picked one. */
    @ColumnInfo(name = "catalog_card_id", defaultValue = "NULL")
    val catalogCardId: String? = null,

    /** Card issue / renewal date; drives the CARD_YEAR, CARD_QUARTER and FIRST_CARD_YEAR periods. */
    @ColumnInfo(name = "anniversary_date", defaultValue = "NULL")
    @Contextual
    val anniversaryDate: LocalDate? = null,

    /**
     * `STATEMENT_CYCLE` or `CALENDAR_MONTH`: which month the card's monthly
     * caps really run on, when it differs from the catalog's reading.
     */
    @ColumnInfo(name = "cap_period_override", defaultValue = "NULL")
    val capPeriodOverride: String? = null,

    /**
     * The user's own reward rules as `RewardProgram` JSON ("Custom rules"),
     * used when no catalog card is picked.
     */
    @ColumnInfo(name = "custom_reward_program", defaultValue = "NULL")
    val customRewardProgram: String? = null,

    /**
     * The card's annual fee as the user entered it, in [currency]; null = not
     * set (the catalog card's fee, if any, is shown instead). The spend that
     * waives it is the card's FEE_WAIVER spend goal, over the card year that
     * [anniversaryDate] starts.
     */
    @ColumnInfo(name = "annual_fee", defaultValue = "NULL")
    @Contextual
    val annualFee: BigDecimal? = null
)

@Serializable
enum class CardType {
    DEBIT,   // Links to a bank account
    CREDIT   // Standalone credit account
}