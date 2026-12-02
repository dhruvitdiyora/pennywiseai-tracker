package com.pennywiseai.tracker.presentation.accounts

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.ui.components.dataAxis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** #502, #503: the account's balance trend and its axis. */
class BalanceTrendTest {
    private val today = LocalDate.of(2026, 3, 20)

    private fun row(on: LocalDate, hour: Int, balance: String) = AccountBalanceEntity(
        bankName = "Test Bank",
        accountLast4 = "0000",
        balance = BigDecimal(balance),
        timestamp = on.atTime(hour, 0),
        currency = "INR",
    )

    @Test
    fun oneClosingPointADay_endingTodayAtTheCurrentBalance() {
        val day = today.minusDays(5)
        val latest = row(day, 18, "700")
        // Newest first, as the DAO returns them.
        val trend = balanceTrend(listOf(latest, row(day, 9, "16000"), row(day.minusDays(2), 9, "0")), latest, today)

        assertEquals(listOf("0", "700", "700"), trend.map { it.balance.toPlainString() })
        assertEquals(listOf(day.minusDays(2), day, today), trend.map { it.timestamp.toLocalDate() })
    }

    @Test
    fun todaysRow_isNotRepeated() {
        val latest = row(today, 9, "500")
        assertEquals(listOf("500"), balanceTrend(listOf(latest), latest, today).map { it.balance.toPlainString() })
    }

    @Test
    fun axisFitsTheData() {
        val (low, high) = dataAxis(listOf(3_400_000.0, 3_440_000.0))
        assertTrue(low > 3_000_000.0 && low < 3_400_000.0)
        assertTrue(high > 3_440_000.0 && high < 3_500_000.0)
        assertEquals(0.0, dataAxis(listOf(0.0, 700.0)).first, 0.0)
        assertTrue(dataAxis(listOf(100.0, 100.0)).let { it.first < it.second })
    }
}
