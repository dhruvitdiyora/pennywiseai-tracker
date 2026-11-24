package com.pennywiseai.tracker.data.backup

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.LoanEventDao
import com.pennywiseai.tracker.data.database.entity.LoanEventEffect
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** EMI loan events in the backup: they round-trip, old backups restore, merge remaps plans. */
class LoanEventsBackupTest {

    private val time = LocalDateTime.of(2026, 6, 1, 10, 0)

    private fun event(id: Long, uid: String, subscriptionId: Long) = LoanEventEntity(
        id = id, uid = uid, subscriptionId = subscriptionId, date = LocalDate.of(2026, 3, 10),
        type = LoanEventType.RATE_CHANGE, newRate = BigDecimal("9.5"),
        effect = LoanEventEffect.KEEP_EMI_EXTEND_TENURE, transactionId = 4, note = "Synthetic reset", createdAt = time,
    )

    @Test
    fun loanEventsAndBaseTermsSurviveRoundtrip() {
        val plan = SubscriptionEntity(
            id = 5, merchantName = "Synthetic Loan", amount = BigDecimal("9100.00"), nextPaymentDate = LocalDate.of(2026, 4, 5),
            totalPayments = 14, loanPrincipal = BigDecimal("100000"), interestRate = BigDecimal("12"),
            emiBaseAmount = BigDecimal("8884.88"), emiBaseTotalPayments = 12,
        )
        val loanEvent = event(1, "u1", 5)
        val backup = PennyWiseBackup(database = DatabaseSnapshot(subscriptions = listOf(plan), loanEvents = listOf(loanEvent)))

        val text = backupJson.encodeToString(backup)
        val restored = backupJson.decodeFromString<PennyWiseBackup>(text)

        assertEquals(plan, restored.database.subscriptions.single())
        assertEquals(loanEvent, restored.database.loanEvents.single())
        assertTrue(text.contains("\"loan_events\""))
    }

    @Test
    fun oldBackupMissingLoanEvents_stillRestores() {
        // A v74 backup: an EMI plan with no base-term keys and no loan_events table.
        val old = """
            {
              "_format": "PennyWise Backup v1.3",
              "database": {
                "subscriptions": [
                  { "id": 1, "merchantName": "Synthetic Loan", "amount": "8884.88",
                    "nextPaymentDate": "2026-04-05", "totalPayments": 12, "interestRate": "12" }
                ]
              }
            }
        """.trimIndent()

        val restored = backupJson.decodeFromString<PennyWiseBackup>(old)

        val plan = restored.database.subscriptions.single()
        assertNull(plan.emiBaseAmount)
        assertNull(plan.emiBaseTotalPayments)
        assertTrue(restored.database.loanEvents.isEmpty())
    }

    @Test
    fun loanEventWithOnlyDefaultsDecodes() {
        val decoded = backupJson.decodeFromString<LoanEventEntity>("{}")
        assertEquals(LoanEventType.PREPAYMENT, decoded.type)
        assertNull(decoded.amount)
        assertNull(decoded.effect)
    }

    @Test
    fun mergeAddsEventsOnlyToPlansItInsertedAndDedupsOnUid() = runBlocking {
        val dao = mockk<LoanEventDao>(relaxed = true)
        val database = mockk<PennyWiseDatabase> { every { loanEventDao() } returns dao }
        val importer = BackupImporter(mockk(relaxed = true), database, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true))
        coEvery { dao.getAll() } returns listOf(event(50, "already-here", 31))

        importer.importLoanEventsWithMerge(
            events = listOf(event(1, "new", 5), event(2, "already-here", 5), event(3, "matched-plan", 6)),
            // Plan 5 was inserted as local 31; plan 6 matched a local plan.
            insertedSubscriptionIds = mapOf(5L to 31L),
            transactionIdMap = mapOf(4L to 40L),
        ) { error("nothing should be counted as skipped") }

        coVerify(exactly = 1) { dao.insert(any()) }
        coVerify { dao.insert(match { it.uid == "new" && it.subscriptionId == 31L && it.id == 0L && it.transactionId == 40L }) }
    }
}
