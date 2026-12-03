package com.pennywiseai.tracker.data.repository

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.presentation.accounts.rewards.parseGoalAmount
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Settings a user changes after picking a card: goals, statement day, cap reset, learned merchants. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CardRewardsSettingsTest {
    private lateinit var database: PennyWiseDatabase
    private lateinit var repository: CardRewardsRepository
    private lateinit var catalog: CardCatalogRepository

    private val bank = "Example Bank"
    private val last4 = "0000"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        catalog = CardCatalogRepository(context)
        val accounts = AccountBalanceRepository(database.accountBalanceDao(), database.transactionDao(), database, io.mockk.mockk(relaxed = true), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        repository = CardRewardsRepository(
            database = database,
            cardDao = database.cardDao(),
            rewardsDao = database.cardRewardsDao(),
            transactionDao = database.transactionDao(),
            accountBalanceRepository = accounts,
            cardRepository = CardRepository(database.cardDao(), database.cardRewardsDao()),
            catalog = catalog,
        )
        runBlocking {
            database.accountBalanceDao().insertBalance(
                AccountBalanceEntity(
                    bankName = bank, accountLast4 = last4, balance = BigDecimal.ZERO,
                    timestamp = LocalDateTime.now(), isCreditCard = true, currency = "INR",
                )
            )
        }
    }

    @After
    fun tearDown() = database.close()

    private suspend fun rewards() = repository.observe(bank, last4).filterNotNull().first()

    private suspend fun cardWithGoals() = catalog.catalog().cards.first { it.spendGoals.isNotEmpty() }

    @Test
    fun editedCatalogTargetSurvivesPickingTheSameCardAgain() = runBlocking {
        val card = cardWithGoals()
        repository.linkCatalogCard(bank, last4, card.id, null)
        val goal = rewards().goals.first { it.fromCatalog }

        repository.updateGoal(goal, BigDecimal("12345"), RewardPeriod.CARD_YEAR, "ignored for catalog goals")
        repository.linkCatalogCard(bank, last4, card.id, LocalDate.of(2026, 1, 15))

        val after = rewards().goals.first { it.goalKey == goal.goalKey }
        assertEquals(0, BigDecimal("12345").compareTo(after.target))
        assertEquals(goal.benefit, after.benefit)
        assertEquals(LocalDate.of(2026, 1, 15), rewards().card.anniversaryDate)
    }

    @Test
    fun pickingAnotherCardBringsItsOwnTargets() = runBlocking {
        val cards = catalog.catalog().cards.filter { it.spendGoals.isNotEmpty() }
        val first = cards[0]
        val second = cards.first { it.id != first.id }
        repository.linkCatalogCard(bank, last4, first.id, null)
        val goal = rewards().goals.first { it.fromCatalog }
        repository.updateGoalTarget(goal, BigDecimal("1"))

        repository.linkCatalogCard(bank, last4, second.id, null)

        val targets = rewards().goals.filter { it.fromCatalog }.map { it.target.toDouble() }.sorted()
        assertEquals(second.spendGoals.map { it.target }.sorted(), targets)
    }

    @Test
    fun userGoalCanBeAddedEditedAndDeleted() = runBlocking {
        repository.addGoal(bank, last4, SpendGoalKind.TARGET, BigDecimal("50000"), "INR", RewardPeriod.CALENDAR_YEAR, "Lounge access")
        val goal = rewards().goals.single()
        assertEquals("Lounge access", goal.benefit)
        assertFalse(goal.fromCatalog)

        repository.updateGoal(goal, BigDecimal("75000"), RewardPeriod.CALENDAR_QUARTER, "  Vouchers  ")
        val edited = rewards().goals.single()
        assertEquals(0, BigDecimal("75000").compareTo(edited.target))
        assertEquals("CALENDAR_QUARTER", edited.period)
        assertEquals("Vouchers", edited.benefit)

        repository.deleteGoal(edited.id)
        assertNull(repository.observe(bank, last4).first())
    }

    @Test
    fun statementDayAndCapResetReachTheSnapshot() = runBlocking {
        val card = catalog.catalog().cards.first { c ->
            c.reward.capBuckets.any { it.period == RewardPeriod.STATEMENT_CYCLE || it.period == RewardPeriod.CALENDAR_MONTH }
        }
        repository.linkCatalogCard(bank, last4, card.id, null)
        assertTrue(rewards().hasMonthlyCaps)

        repository.setStatementDay(bank, last4, 10)
        repository.setCapPeriodOverride(bank, last4, RewardPeriod.CALENDAR_MONTH)

        val r = rewards()
        assertEquals(10, r.statementDay)
        assertEquals("CALENDAR_MONTH", r.card.capPeriodOverride)
        assertFalse(r.snapshot.cycle.approximate)
        r.snapshot.buckets
            .filter { it.bucket.period == RewardPeriod.STATEMENT_CYCLE || it.bucket.period == RewardPeriod.CALENDAR_MONTH }
            .forEach { assertEquals(1, it.window!!.start.dayOfMonth) }
    }

    @Test
    fun cycleSpendsCoverTheWholeCycleAndHintsCanBeForgotten() = runBlocking {
        val card = catalog.catalog().cards.first()
        repository.linkCatalogCard(bank, last4, card.id, null)
        val now = LocalDateTime.now()
        val txnId = database.transactionDao().insertTransaction(
            TransactionEntity(
                amount = BigDecimal("500"), merchantName = "Corner Cafe", category = "Food & Dining",
                transactionType = TransactionType.CREDIT, dateTime = now, transactionHash = "synthetic-settings-1",
                bankName = bank, accountNumber = last4, currency = "INR", createdAt = now, updatedAt = now,
            )
        )
        val r = rewards()
        assertEquals(listOf(txnId), r.cycleSpends.map { it.id })

        repository.answer(r.card.id, r.cycleSpends.single(), RewardAnswer(excluded = true))
        val hint = rewards().hints.single()
        repository.forgetHint(hint)
        assertTrue(rewards().hints.isEmpty())
    }

    @Test
    fun goalAmountParsing() {
        assertEquals(0, BigDecimal("150000").compareTo(parseGoalAmount("1,50,000")))
        assertEquals(0, BigDecimal("2000.5").compareTo(parseGoalAmount(" 2000.50 ")))
        assertNull(parseGoalAmount("0"))
        assertNull(parseGoalAmount(""))
        assertNull(parseGoalAmount("1.2.3"))
    }
}
