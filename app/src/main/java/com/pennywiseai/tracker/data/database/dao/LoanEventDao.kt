package com.pennywiseai.tracker.data.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LoanEventDao {
    @Query("SELECT * FROM loan_events ORDER BY subscription_id, date, id")
    fun observeAll(): Flow<List<LoanEventEntity>>

    @Query("SELECT * FROM loan_events WHERE subscription_id = :subscriptionId ORDER BY date, id")
    suspend fun getForSubscription(subscriptionId: Long): List<LoanEventEntity>

    @Query("SELECT * FROM loan_events ORDER BY id")
    suspend fun getAll(): List<LoanEventEntity>

    @Query("SELECT * FROM loan_events WHERE uid = :uid LIMIT 1")
    suspend fun getByUid(uid: String): LoanEventEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: LoanEventEntity): Long

    @Query("DELETE FROM loan_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM loan_events WHERE subscription_id = :subscriptionId")
    suspend fun deleteForSubscription(subscriptionId: Long)

    @Query("DELETE FROM loan_events")
    suspend fun deleteAll()
}
