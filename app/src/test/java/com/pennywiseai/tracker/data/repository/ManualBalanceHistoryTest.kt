package com.pennywiseai.tracker.data.repository

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** A new transaction on an account kept by hand must not change what its past days show. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ManualBalanceHistoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repository = AccountBalanceRepository(
        accountBalanceDao = db.accountBalanceDao(),
        transactionDao = db.transactionDao(),
        database = db,
        userPreferencesRepository = mockk(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
    )
    private val today = LocalDate.now()
    private val recorded = today.minusDays(20).atTime(9, 0)

    @After fun close() = db.close()

    @Test
    fun `past days keep their balance when a transaction is added`() = runBlocking {
        seedSavings()
        assertEquals("1000", shownOn(today.minusDays(10)))

        add("income", "50", TransactionType.INCOME, today.minusDays(5).atStartOfDay())

        // The opening is 300 (1000 less the 700 earned before): no day may show that.
        assertEquals("1000", shownOn(today.minusDays(20)))
        assertEquals("1000", shownOn(today.minusDays(6)))
        assertEquals("1050", shownOn(today.minusDays(5)))
        assertEquals("1050", shownOn(today))
    }

    @Test
    fun `a window that starts later carries in the balance of the day before`() = runBlocking {
        seedSavings()
        add("income", "50", TransactionType.INCOME, today.minusDays(8).atStartOfDay())
        add("spent", "20", TransactionType.EXPENSE, today.minusDays(2).atStartOfDay())

        val rows = rows(from = today.minusDays(4))

        assertEquals(listOf("1050", "1030", "1030"), rows.map { it.balance.stripTrailingZeros().toPlainString() })
        assertEquals(1, rows.count { it.timestamp < today.minusDays(4).atStartOfDay() })
    }

    @Test
    fun `other currencies and future dates leave the past alone, and the end is the headline`() = runBlocking {
        seedSavings()
        add("usd", "5", TransactionType.EXPENSE, today.minusDays(5).atStartOfDay(), currency = "USD")
        add("planned", "10", TransactionType.EXPENSE, today.plusDays(3).atStartOfDay())

        assertEquals("1000", shownOn(today.minusDays(4)))
        val headline = repository.getLatestBalance("Savings pot", "S001")!!.balance
        assertEquals(0, headline.compareTo(BigDecimal(shownOn(today))))
        assertEquals(0, headline.compareTo(BigDecimal("990")))
    }

    @Test
    fun `an account the bank reports on is left as stored`() = runBlocking {
        val stored = listOf(today.minusDays(9) to "80", today.minusDays(3) to "65").map { (day, balance) ->
            balance("Synthetic Bank", "1111", balance, day.atTime(12, 0)).copy(sourceType = "SMS_BALANCE", smsSource = "Synthetic")
        }
        stored.forEach { db.accountBalanceDao().insertBalance(it) }
        seedSavings()
        add("income", "50", TransactionType.INCOME, today.minusDays(5).atStartOfDay())

        val bank = rows().filter { it.bankName == "Synthetic Bank" }

        assertEquals(stored.map { it.timestamp to it.balance }, bank.map { it.timestamp to it.balance })
    }

    /** A hand-kept account as a restore leaves it: one MANUAL row, and older transactions. */
    private suspend fun seedSavings() {
        db.accountBalanceDao().insertBalance(balance("Savings pot", "S001", "1000", recorded))
        db.transactionDao().insertTransaction(transaction("old", "700", TransactionType.INCOME, today.minusDays(90).atStartOfDay()))
    }

    private suspend fun add(hash: String, amount: String, type: TransactionType, at: LocalDateTime, currency: String = "INR") {
        repository.insertTransactionWithBalance(transaction(hash, amount, type, at, currency), "Savings pot", "S001")
        repository.recomputeManualBalance("Savings pot", "S001")
    }

    private suspend fun rows(from: LocalDate = today.minusDays(60)) =
        repository.getBalanceTrendRows(from.atStartOfDay(), today.atTime(23, 59, 59, 999_999_999)).first()

    private suspend fun shownOn(day: LocalDate): String = rows()
        .last { it.bankName == "Savings pot" && it.timestamp.toLocalDate() <= day }
        .balance.stripTrailingZeros().toPlainString()

    private fun balance(bank: String, last4: String, amount: String, at: LocalDateTime) = AccountBalanceEntity(
        bankName = bank, accountLast4 = last4, balance = BigDecimal(amount), timestamp = at,
        sourceType = AccountBalanceRepository.SOURCE_MANUAL, currency = "INR",
    )

    private fun transaction(hash: String, amount: String, type: TransactionType, at: LocalDateTime, currency: String = "INR") =
        TransactionEntity(
            amount = BigDecimal(amount), merchantName = "Synthetic", category = "Others", transactionType = type,
            dateTime = at, transactionHash = hash, bankName = "Savings pot", accountNumber = "S001", currency = currency,
        )
}
