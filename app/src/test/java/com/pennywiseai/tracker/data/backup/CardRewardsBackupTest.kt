package com.pennywiseai.tracker.data.backup

import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Card rewards in the backup: new fields round-trip, and old backups still restore. */
class CardRewardsBackupTest {

    private val time = LocalDateTime.of(2026, 6, 1, 10, 0)

    @Test
    fun cardRewardFieldsSurviveRoundtrip() {
        val card = CardEntity(
            id = 3, cardLast4 = "0000", cardType = CardType.CREDIT, bankName = "Example Bank",
            createdAt = time, updatedAt = time,
            catalogCardId = "sbi-cashback", anniversaryDate = LocalDate.of(2025, 2, 14),
            capPeriodOverride = "STATEMENT_CYCLE", customRewardProgram = "{\"tiers\":[]}"
        )
        val goal = CardSpendGoalEntity(
            id = 1, cardId = 3, goalKey = "fee-waiver", kind = "FEE_WAIVER",
            target = BigDecimal("200000"), currency = "INR", period = "CARD_YEAR",
            benefit = "Annual fee waived", repeatable = true, fromCatalog = true, createdAt = time
        )
        val hint = RewardHintEntity(
            id = 2, cardId = 3, merchant = "corner cafe", tierId = "online-spend",
            channel = "ONLINE", excluded = false, timesConfirmed = 2, updatedAt = time
        )
        val transaction = TransactionEntity(
            id = 9, amount = BigDecimal("450.00"), merchantName = "Corner Cafe", category = "Food & Dining",
            transactionType = TransactionType.CREDIT, dateTime = time, transactionHash = "synthetic-reward-backup",
            createdAt = time, updatedAt = time,
            rewardTierId = "online-spend", rewardChannel = "ONLINE", rewardExcluded = false
        )
        val backup = PennyWiseBackup(
            database = DatabaseSnapshot(
                transactions = listOf(transaction),
                cards = listOf(card),
                cardSpendGoals = listOf(goal),
                rewardHints = listOf(hint)
            )
        )

        val text = backupJson.encodeToString(backup)
        val restored = backupJson.decodeFromString<PennyWiseBackup>(text)

        assertEquals(card, restored.database.cards.single())
        assertEquals(goal, restored.database.cardSpendGoals.single())
        assertEquals(hint, restored.database.rewardHints.single())
        assertEquals(transaction, restored.database.transactions.single())
        assertTrue(text.contains("\"anniversaryDate\":\"2025-02-14\""))
        assertTrue(text.contains("\"card_spend_goals\""))
        assertTrue(text.contains("\"reward_hints\""))
    }

    @Test
    fun backupFromBeforeCardRewardsStillRestores() {
        // A v68 backup: no reward keys on the card or the transaction, no reward tables.
        val old = """
            {
              "_format": "PennyWise Backup v1.3",
              "database": {
                "transactions": [
                  { "amount": "120.00", "merchantName": "Sample Store", "category": "Shopping",
                    "transactionType": "CREDIT", "dateTime": "2026-01-02T10:15:30",
                    "transactionHash": "synthetic-old-backup" }
                ],
                "cards": [
                  { "id": 1, "cardLast4": "0000", "cardType": "CREDIT", "bankName": "Example Bank" }
                ]
              }
            }
        """.trimIndent()

        val restored = backupJson.decodeFromString<PennyWiseBackup>(old)

        val card = restored.database.cards.single()
        assertNull(card.catalogCardId)
        assertNull(card.anniversaryDate)
        assertNull(card.capPeriodOverride)
        assertNull(card.customRewardProgram)
        val transaction = restored.database.transactions.single()
        assertNull(transaction.rewardTierId)
        assertNull(transaction.rewardChannel)
        assertNull(transaction.rewardExcluded)
        assertTrue(restored.database.cardSpendGoals.isEmpty())
        assertTrue(restored.database.rewardHints.isEmpty())
    }

    @Test
    fun rewardRowsWithOnlyDefaultsDecode() {
        val goal = backupJson.decodeFromString<CardSpendGoalEntity>("{}")
        assertEquals(BigDecimal.ZERO, goal.target)
        assertEquals("CARD_YEAR", goal.period)
        val hint = backupJson.decodeFromString<RewardHintEntity>("{}")
        assertEquals(1, hint.timesConfirmed)
        assertNull(hint.tierId)
    }
}
