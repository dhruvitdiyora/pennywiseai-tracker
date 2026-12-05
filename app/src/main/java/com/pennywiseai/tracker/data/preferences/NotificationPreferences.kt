package com.pennywiseai.tracker.data.preferences

import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.domain.spending.BudgetAlertTier
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/**
 * Which notifications are on, and what each has already told the user. Backed by the single
 * user_preferences DataStore through [UserPreferencesRepository]; keys and defaults are pinned
 * by the UserPreferences golden tests.
 */
interface NotificationPreferences {
    val dailySummaryEnabled: Flow<Boolean>

    suspend fun setDailySummaryEnabled(enabled: Boolean)

    val weeklySummaryEnabled: Flow<Boolean>

    suspend fun setWeeklySummaryEnabled(enabled: Boolean)

    /** The first day of the last week the weekly recap has dealt with. */
    val weeklySummaryLastWeek: Flow<String?>

    suspend fun setWeeklySummaryLastWeek(weekStart: String)

    val budgetAlertsEnabled: Flow<Boolean>

    suspend fun setBudgetAlertsEnabled(enabled: Boolean)

    /** True at most once for this budget, [window] and [tier], across concurrent checks. */
    suspend fun claimBudgetAlert(budgetId: Long, window: String, tier: BudgetAlertTier): Boolean

    /** True once per dip of this account under its threshold; [isLow] false rearms it. */
    suspend fun claimLowBalanceAlert(bankName: String, accountLast4: String, isLow: Boolean): Boolean

    /** A rename is the same account in the same dip, so what it was told goes with it. */
    suspend fun moveLowBalanceAlert(oldBankName: String, accountLast4: String, newBankName: String)

    /** True at most once while [trip] is open-ended, 14 days on and not yet asked; records that it was. */
    suspend fun claimTripNudge(trip: TransactionGroupEntity, now: LocalDateTime): Boolean

    /** "Keep going": asks again 14 days from [now]; false when [trip] is no longer open-ended and running. */
    suspend fun keepTripGoing(trip: TransactionGroupEntity, now: LocalDateTime): Boolean

    suspend fun clearTripNudge(tripId: Long)
}
