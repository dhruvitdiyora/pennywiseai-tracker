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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * A balance shift never sums across currencies: a transaction in another currency than its
 * SMS-tracked account's (or card's, or a transfer leg's) moves nothing, where it used to move
 * the balance by the bare number ($10 off a ₹ balance as ₹10). Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BalanceShiftCurrencyTest {
    private lateinit var db: PennyWiseDatabase
    private lateinit var balances: AccountBalanceRepository

    private val bank = "Example Bank"
    private val anchored = LocalDateTime.of(2026, 12, 1, 9, 0)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java).allowMainThreadQueries().build()
        balances = AccountBalanceRepository(
            db.accountBalanceDao(), db.transactionDao(), db, mockk(relaxed = true), CoroutineScope(Dispatchers.Unconfined),
        )
        runBlocking {
            for ((last4, card) in listOf("0001" to false, "0002" to false, "0003" to true)) {
                db.accountBalanceDao().insertBalance(
                    AccountBalanceEntity(
                        bankName = bank, accountLast4 = last4, balance = BigDecimal("1000.00"), timestamp = anchored,
                        smsSource = "Made-up balance notice", sourceType = "SMS_BALANCE", currency = "INR",
                        isCreditCard = card, accountType = if (card) "CREDIT" else "SAVINGS",
                    )
                )
            }
        }
    }

    @After
    fun tearDown() = db.close()

    private var hash = 0

    private fun tx(amount: String, currency: String, last4: String = "0001", type: TransactionType = TransactionType.EXPENSE) =
        TransactionEntity(
            amount = BigDecimal(amount), merchantName = "Example Shop", category = "Shopping", transactionType = type,
            dateTime = LocalDateTime.of(2026, 12, 8, 12, 0), transactionHash = "currency-test-${hash++}",
            bankName = bank, accountNumber = last4, currency = currency,
        )

    private suspend fun balance(last4: String = "0001") = db.accountBalanceDao().getLatestBalance(bank, last4)!!.balance

    private fun assertBalance(expected: String, actual: BigDecimal) =
        assertEquals("expected $expected, was ${actual.toPlainString()}", 0, BigDecimal(expected).compareTo(actual))

    private suspend fun add(t: TransactionEntity): TransactionEntity {
        val id = balances.insertTransactionWithBalance(t, t.bankName, t.accountNumber)
        assertTrue(id > 0)
        return t.copy(id = id)
    }

    @Test
    fun `an add, trash and restore in another currency leave the account alone`() = runBlocking {
        val usd = add(tx("10", "USD"))
        assertBalance("1000.00", balance())
        balances.deleteWithBalanceShift(usd) { db.transactionDao().softDeleteTransaction(usd.id) }
        assertBalance("1000.00", balance())
        balances.restoreWithBalanceShift(usd) { db.transactionDao().updateTransaction(usd.copy(isDeleted = false)) }
        assertBalance("1000.00", balance())

        // The account's own currency still moves it, both ways.
        val inr = add(tx("250.50", "INR"))
        assertBalance("749.50", balance())
        balances.deleteWithBalanceShift(inr) { db.transactionDao().softDeleteTransaction(inr.id) }
        assertBalance("1000.00", balance())
    }

    @Test
    fun `a card in another currency stays as it was`() = runBlocking {
        add(tx("40", "EUR", last4 = "0003"))
        assertBalance("1000.00", balance("0003"))
        add(tx("40", "INR", last4 = "0003"))
        assertBalance("1040.00", balance("0003"))
    }

    @Test
    fun `an edit counts only the versions in the account's currency`() = runBlocking {
        val usd = add(tx("100", "USD"))
        // Its currency corrected to the account's: it moves the balance now, once.
        val inr = usd.copy(currency = "INR")
        balances.reflectTransactionEdit(usd, inr)
        assertBalance("900.00", balance())
        // An amount edit while in another currency moves nothing; back to USD gives the money back.
        balances.reflectTransactionEdit(inr, inr.copy(currency = "USD"))
        assertBalance("1000.00", balance())
        balances.reflectTransactionEdit(inr.copy(currency = "USD"), inr.copy(currency = "USD", amount = BigDecimal("300")))
        assertBalance("1000.00", balance())
        // Moving an INR row to another account in USD: the old account gets it back, the new one doesn't move.
        val moved = add(tx("50", "INR"))
        assertBalance("950.00", balance())
        balances.reflectTransactionEdit(moved, moved.copy(accountNumber = "0002", currency = "USD"))
        assertBalance("1000.00", balance())
        assertBalance("1000.00", balance("0002"))
    }

    @Test
    fun `a transfer in another currency moves neither leg`() = runBlocking {
        val transfer = tx("75", "USD", type = TransactionType.TRANSFER).copy(fromAccount = "0001", toAccount = "0002")
        assertTrue(balances.insertTransferWithBalance(transfer, bank, "0001", bank, "0002") > 0)
        assertBalance("1000.00", balance("0001"))
        assertBalance("1000.00", balance("0002"))

        val inr = tx("75", "INR", type = TransactionType.TRANSFER).copy(fromAccount = "0001", toAccount = "0002")
        val id = balances.insertTransferWithBalance(inr, bank, "0001", bank, "0002")
        assertBalance("925.00", balance("0001"))
        assertBalance("1075.00", balance("0002"))
        val stored = db.transactionDao().getTransactionById(id)!!
        balances.deleteWithBalanceShift(stored) { db.transactionDao().softDeleteTransaction(id) }
        assertBalance("1000.00", balance("0001"))
        assertBalance("1000.00", balance("0002"))
    }
}
