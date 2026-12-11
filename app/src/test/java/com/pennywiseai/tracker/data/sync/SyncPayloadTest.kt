package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.di.DatabaseCallback
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Every synced table's rows travel as the backup writes them: row → JSON → row is the same row,
 * the JSON uses the backup's property names, and the Kotlin key matches the triggers' key.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncPayloadTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver()).addCallback(DatabaseCallback()).build()

    @After fun close() = db.close()

    @Test
    fun `the fixture covers every synced table`() {
        assertEquals(SyncTables.ALL.map { it.name }.toSet(), ROWS.keys)
        assertEquals(SyncTables.ALL.map { it.name }, SyncRowTypes.ALL.map { it.name })
    }

    @Test
    fun `row to JSON to row, for every synced table`() = runBlocking {
        db.useWriterConnection { c ->
            // The create callback's default categories and profiles would hold these ids and names.
            c.usePrepared("DELETE FROM categories") { it.step() }
            c.usePrepared("DELETE FROM profiles") { it.step() }
            c.usePrepared("INSERT INTO sync_state (name, value) VALUES ('capture', '1')") { it.step() }
        }
        for (type in SyncRowTypes.ALL) {
            val data = Json.parseToJsonElement(ROWS.getValue(type.name)).jsonObject
            val decoded = type.decode(data) as Any
            type.writeAny(db.syncDao(), decoded)
            val key = type.keyOfAny(decoded)
            val stored = type.load(db.syncDao(), listOf(key))[key]
            assertNotNull("${type.name} $key wasn't stored", stored)

            val json: JsonObject = type.encodeAny(stored!!)
            // The backup's names, not the columns'.
            data.keys.forEach { assertNotNull("${type.name}.$it", json[it]) }
            assertEquals(type.name, stored, type.decode(json))
        }
        // The key the triggers wrote is the key Kotlin computes.
        val recorded = db.useWriterConnection { c ->
            c.usePrepared("SELECT tbl, local_key FROM sync_outbox ORDER BY seq") { st ->
                buildList { while (st.step()) add(st.getText(0) to st.getText(1)) }
            }
        }
        val expected = SyncRowTypes.ALL.map { type ->
            type.name to type.keyOfAny(type.decode(Json.parseToJsonElement(ROWS.getValue(type.name)).jsonObject) as Any)
        }
        assertEquals(expected, recorded)
    }

    @Test
    fun `seed ids match the server's`() {
        // RFC 9562's own example, and ids the server's seedSyncId gives (src/server/sync/tables.ts).
        assertEquals(
            "2ed6657d-e927-568b-95e1-2665a8aea6a2",
            SyncIds.uuidV5(UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8"), "www.example.com").toString(),
        )
        assertEquals("9b870277-b289-5ddb-996f-505968dd296c", SyncIds.PREFERENCES_ID)
        assertEquals("b7306c57-988c-56d8-b137-12d44a793f4d", SyncIds.seed("transactions", "1"))
        assertEquals("5b36d559-7c42-5865-a619-3caed85f4b58", SyncIds.seed("categories", "3"))
        assertEquals("8afc4d0e-942f-5326-849f-f7e8b3bc973b", SyncIds.seed("transaction_tag_cross_refs", "12:3"))
    }

    @Test
    fun `pairing input`() {
        assertEquals("https://pennywise.example.test", SyncPairingInput.url(" https://pennywise.example.test/ ", false))
        assertEquals(null, SyncPairingInput.url("http://pennywise.example.test", true))
        assertEquals("http://10.0.2.2:3410", SyncPairingInput.url("http://10.0.2.2:3410", true))
        assertEquals(null, SyncPairingInput.url("http://10.0.2.2:3410", false))
        assertEquals(null, SyncPairingInput.url("https://pennywise.example.test/?a=1", false))
        assertEquals(null, SyncPairingInput.url("pennywise.example.test", false))
        assertEquals("K7QM-4XRT", SyncPairingInput.code("k7qm 4xrt"))
        assertEquals(null, SyncPairingInput.code("K7QM-4XR"))
        assertEquals(null, SyncPairingInput.code("O0IL-1234"))
        assertEquals(
            "https://pennywise.example.test" to "K7QM4XRT",
            SyncPairingInput.qr("""{"url":"https://pennywise.example.test","code":"K7QM4XRT"}"""),
        )
    }

    private companion object {
        const val AT = "2026-12-08T13:10:00"

        /** One made-up row per synced table, in the backup's shape; parents first (ids 1). */
        val ROWS = mapOf(
            "profiles" to """{"id":1,"name":"Personal","colorHex":"#4CAF50"}""",
            "people" to """{"id":1,"name":"Alex Example"}""",
            "categories" to """{"id":1,"name":"Food","color":"#4caf50"}""",
            "tags" to """{"id":1,"name":"Trip"}""",
            "cards" to """{"id":1,"bankName":"Example Bank","cardLast4":"0000","cardType":"CREDIT"}""",
            "account_balances" to """{"id":1,"bankName":"Example Bank","accountLast4":"0000","balance":"2500.00","timestamp":"$AT"}""",
            "subscriptions" to """{"id":1,"merchantName":"Example Stream","amount":"9.99","nextPaymentDate":"2026-12-20"}""",
            "loans" to """{"id":1,"personName":"Alex Example","direction":"LENT","originalAmount":"500","remainingAmount":"250"}""",
            "transaction_groups" to """{"id":1,"name":"Example trip"}""",
            "rules" to """{"id":"rule-1","name":"Food rule","description":null,"priority":1,"conditions":"[]","actions":"[]",
                |"isActive":true,"createdAt":"$AT","updatedAt":"$AT"}""".trimMargin(),
            "budgets" to """{"id":1,"name":"Monthly","limitAmount":"800","periodType":"MONTHLY","startDate":"2026-12-01",
                |"endDate":"2026-12-31"}""".trimMargin(),
            "goals" to """{"id":1,"uid":"goal-1","name":"Holiday"}""",
            "transactions" to """{"id":1,"amount":"12.50","merchantName":"Example Cafe","category":"Food","transactionType":"EXPENSE",
                |"dateTime":"$AT","transactionHash":"h1","currency":"EUR","smsBody":"Made-up SMS text"}""".trimMargin(),
            "transaction_splits" to """{"id":1,"transactionId":1,"amount":"5.00","category":"Food"}""",
            "transaction_tag_cross_refs" to """{"transactionId":1,"tagId":1}""",
            "rule_applications" to """{"id":"app-1","ruleId":"rule-1","ruleName":"Food rule","transactionId":"1",
                |"fieldsModified":"[]","appliedAt":"$AT"}""".trimMargin(),
            "loan_shares" to """{"id":1,"loanId":1,"transactionId":1,"amount":"6.25"}""",
            "goal_contributions" to """{"id":1,"uid":"gc-1","goalId":1,"amount":"20"}""",
            "trip_exclusions" to """{"groupId":1,"transactionHash":"h1"}""",
            "budget_categories" to """{"id":1,"budgetId":1,"categoryName":"Food"}""",
            "budget_month_snapshots" to """{"id":1,"budgetId":1,"year":2026,"month":11,"budgetName":"Monthly","limitAmount":"800"}""",
            "budget_category_month_snapshots" to """{"id":1,"budgetId":1,"year":2026,"month":11,"categoryName":"Food",
                |"budgetAmount":"300"}""".trimMargin(),
            "merchant_mappings" to """{"merchantName":"Example Cafe","category":"Food"}""",
            "merchant_aliases" to """{"merchantName":"EXAMPLE*CAFE","alias":"Example Cafe"}""",
            "unrecognized_sms" to """{"id":1,"sender":"EX-BANK","smsBody":"Made-up message","receivedAt":"$AT"}""",
            "exchange_rates" to """{"id":1,"fromCurrency":"EUR","toCurrency":"INR","rate":"90.5","provider":"example",
                |"updatedAt":"$AT","expiresAt":"$AT"}""".trimMargin(),
            "recurring_transactions" to """{"id":1,"uid":"rec-1","merchantName":"Example Gym","amount":"30"}""",
            "card_spend_goals" to """{"id":1,"cardId":1,"goalKey":"milestone"}""",
            "reward_hints" to """{"id":1,"cardId":1,"merchant":"Example Cafe"}""",
            "loan_events" to """{"id":1,"uid":"ev-1","subscriptionId":1,"date":"2026-12-01","createdAt":"$AT"}""",
            "refund_links" to """{"id":1,"purchaseId":1,"refundId":1,"amount":"40.00","createdAt":"$AT"}""",
            "people_groups" to """{"id":1,"uid":"pg-1","name":"Example flat","createdAt":"$AT","updatedAt":"$AT"}""",
            "people_group_members" to """{"groupId":1,"personId":1}""",
            "people_group_bills" to """{"transactionId":1,"groupId":1}""",
            "borrowed_bills" to """{"transactionId":1,"loanId":1,"amount":"4.00","billTotal":"12.50"}""",
        )
    }
}
