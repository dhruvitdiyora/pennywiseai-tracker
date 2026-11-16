package com.pennywiseai.tracker.data.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import kotlinx.coroutines.flow.Flow

/** Spend goals and learned reward hints of a card. */
@Dao
interface CardRewardsDao {

    // ---- spend goals -------------------------------------------------------

    @Query("SELECT * FROM card_spend_goals ORDER BY card_id, id")
    fun observeAllGoals(): Flow<List<CardSpendGoalEntity>>

    @Query("SELECT * FROM card_spend_goals WHERE card_id = :cardId ORDER BY id")
    fun observeGoals(cardId: Long): Flow<List<CardSpendGoalEntity>>

    @Query("SELECT * FROM card_spend_goals ORDER BY card_id, id")
    suspend fun getAllGoals(): List<CardSpendGoalEntity>

    @Query("SELECT * FROM card_spend_goals WHERE card_id = :cardId ORDER BY id")
    suspend fun getGoals(cardId: Long): List<CardSpendGoalEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGoal(goal: CardSpendGoalEntity): Long

    @Update
    suspend fun updateGoal(goal: CardSpendGoalEntity)

    @Query("DELETE FROM card_spend_goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("DELETE FROM card_spend_goals WHERE card_id = :cardId AND from_catalog = 1")
    suspend fun deleteCatalogGoals(cardId: Long)

    @Query("DELETE FROM card_spend_goals WHERE card_id = :cardId")
    suspend fun deleteGoalsOfCard(cardId: Long)

    @Query("DELETE FROM card_spend_goals")
    suspend fun deleteAllGoals()

    // ---- reward hints ------------------------------------------------------

    @Query("SELECT * FROM reward_hints ORDER BY card_id, merchant")
    fun observeAllHints(): Flow<List<RewardHintEntity>>

    @Query("SELECT * FROM reward_hints WHERE card_id = :cardId ORDER BY merchant")
    fun observeHints(cardId: Long): Flow<List<RewardHintEntity>>

    @Query("SELECT * FROM reward_hints ORDER BY card_id, merchant")
    suspend fun getAllHints(): List<RewardHintEntity>

    @Query("SELECT * FROM reward_hints WHERE card_id = :cardId AND merchant = :merchant LIMIT 1")
    suspend fun getHint(cardId: Long, merchant: String): RewardHintEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHint(hint: RewardHintEntity): Long

    @Update
    suspend fun updateHint(hint: RewardHintEntity)

    @Query("DELETE FROM reward_hints WHERE card_id = :cardId AND merchant = :merchant")
    suspend fun deleteHint(cardId: Long, merchant: String)

    @Query("DELETE FROM reward_hints WHERE card_id = :cardId")
    suspend fun deleteHintsOfCard(cardId: Long)

    @Query("DELETE FROM reward_hints")
    suspend fun deleteAllHints()

    // ---- per-transaction overrides ----------------------------------------

    @Query(
        """
        UPDATE transactions
        SET reward_tier_id = :tierId, reward_channel = :channel, reward_excluded = :excluded
        WHERE id = :transactionId
        """
    )
    suspend fun setTransactionOverride(transactionId: Long, tierId: String?, channel: String?, excluded: Boolean?)
}
