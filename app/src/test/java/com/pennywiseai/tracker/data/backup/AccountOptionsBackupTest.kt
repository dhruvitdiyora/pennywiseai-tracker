package com.pennywiseai.tracker.data.backup

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/** Account options and a card's annual fee in the backup: they round-trip, and old backups restore. */
class AccountOptionsBackupTest {

    private val time = LocalDateTime.of(2026, 6, 1, 10, 0)

    @Test
    fun accountOptionsSurviveRoundtrip() {
        val balance = AccountBalanceEntity(
            id = 4, bankName = "Example Bank", accountLast4 = "0000", balance = BigDecimal("1500.00"),
            timestamp = time, createdAt = time, accountType = "INVESTMENT",
            includeInNetWorth = false, isHidden = true, isArchived = true,
            accountGroup = "Long term", accountIcon = "glyph:chart", accountNote = "Synthetic note",
        )
        val card = CardEntity(
            id = 3, cardLast4 = "0000", cardType = CardType.CREDIT, bankName = "Example Bank",
            createdAt = time, updatedAt = time, annualFee = BigDecimal("499.00"),
        )
        val backup = PennyWiseBackup(
            database = DatabaseSnapshot(accountBalances = listOf(balance), cards = listOf(card)),
        )

        val restored = backupJson.decodeFromString<PennyWiseBackup>(backupJson.encodeToString(backup))

        assertEquals(balance, restored.database.accountBalances.single())
        assertEquals(card, restored.database.cards.single())
    }

    /** A backup from before the account options: every account counted, listed, unarchived. */
    @Test
    fun oldBackupMissingAccountOptions_restoresDefaults() {
        val json = """
        {
          "_format": "PennyWise Backup v1.3",
          "metadata": { "export_id": "old", "app_version": "2.22.0" },
          "database": {
            "account_balances": [
              {
                "id": 7,
                "bankName": "Example Bank",
                "accountLast4": "0000",
                "balance": "2500.00",
                "timestamp": "2026-01-02T10:15:30",
                "accountType": "SAVINGS",
                "alias": "Synthetic savings"
              }
            ],
            "cards": [
              {
                "id": 2,
                "cardLast4": "0000",
                "cardType": "CREDIT",
                "bankName": "Example Bank",
                "anniversaryDate": "2025-03-01"
              }
            ]
          }
        }
        """.trimIndent()

        val restored = backupJson.decodeFromString<PennyWiseBackup>(json)
        val account = restored.database.accountBalances.single()

        assertTrue(account.includeInNetWorth)
        assertFalse(account.isHidden)
        assertFalse(account.isArchived)
        assertNull(account.accountGroup)
        assertNull(account.accountIcon)
        assertNull(account.accountNote)
        assertTrue(account.isListed)
        assertTrue(account.countsInNetWorth)
        assertEquals("Synthetic savings", account.alias)
        assertNull(restored.database.cards.single().annualFee)
    }
}
