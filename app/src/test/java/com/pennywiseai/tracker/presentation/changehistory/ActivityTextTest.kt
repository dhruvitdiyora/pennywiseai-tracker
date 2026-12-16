package com.pennywiseai.tracker.presentation.changehistory

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.data.sync.SyncApi
import com.pennywiseai.tracker.utils.AmountPrivacy
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The website's words for its change history, on the phone (activity-text.ts). Made-up entries. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class ActivityTextTest {
    private val text = ActivityText(ApplicationProvider.getApplicationContext<android.content.Context>().resources)

    @After
    fun tearDown() {
        AmountPrivacy.hidden = false
    }

    private fun info(json: String) = SyncApi.json.parseToJsonElement(json) as JsonObject

    private fun entry(
        action: String = "changed",
        kind: String = "change",
        tbl: String = "transactions",
        label: String? = "Example Cafe",
        info: String = "{}",
        deviceName: String? = "Test phone",
        deviceId: String? = "d1",
        fromSms: Boolean = false,
        undoOf: Long? = null,
    ) = ActivityEntry(
        id = 1, at = "2026-12-15T08:35:00.000Z", deviceId = deviceId, deviceName = deviceName, kind = kind, action = action,
        tbl = tbl, label = label, fromSms = fromSms, info = info(info), undoOf = undoOf,
    )

    @Test
    fun `a field change reads before and after, with the amount in its currency`() {
        val t = text.entry(entry(info = """{"amount":"12.50","currency":"EUR","fields":{"category":["Food","Travel"]},"also":["balance"]}"""))
        assertEquals("Category: Food → Travel", t.title)
        assertEquals("Example Cafe", t.subject)
        assertEquals("12,50\u00A0€", t.amount)
        assertEquals("Account balance updated too", t.note)
        assertEquals("Test phone", t.by)
        assertEquals(EntryDot.CHANGE, t.dot)
    }

    @Test
    fun `amounts are masked while hidden, in lines too`() {
        AmountPrivacy.hidden = true
        val t = text.entry(entry(info = """{"amount":"12.50","currency":"EUR","fields":{"amount":["10.00","12.50"]}}"""))
        assertEquals(AmountPrivacy.MASK, t.amount)
        assertEquals("Amount: ${AmountPrivacy.MASK} → ${AmountPrivacy.MASK}", t.title)
    }

    @Test
    fun `an amount without its currency is never shown bare`() {
        val t = text.entry(entry(tbl = "budgets", label = "Monthly", info = """{"fields":{"amount":["100","200"]}}"""))
        assertEquals("Amount: a different amount → a different amount", t.title)
        assertNull(text.entry(entry(info = """{"amount":"12.50"}""")).amount)
    }

    @Test
    fun `SMS text never shows, even if a field carries it`() {
        val t = text.entry(entry(info = """{"fields":{"smsBody":["Spent 12.50 at a shop","x"]}}"""))
        assertFalse(t.title.contains("Spent"))
        assertEquals("Sms body changed", t.title)
    }

    @Test
    fun `values read as a person says them`() {
        val t = text.entry(
            entry(
                info = """{"fields":{"description":[null,"Lunch with a friend and a very long note that goes on and on"],
                "excludedFromAnalytics":[false,true],"dateTime":["2026-12-14T13:10:00","2026-12-15T09:00:00"],"color":["#111","#222"]}}""",
            ),
        )
        assertEquals(
            "Note: none → Lunch with a friend and a very long not…; Exclude from analytics: off → on; " +
                "Date: 2026-12-14 13:10 → 2026-12-15 09:00; Colour changed",
            t.title,
        )
    }

    @Test
    fun `adds, trashes and restores, and who made them`() {
        assertEquals("Added from SMS", text.entry(entry(action = "added", kind = "add", fromSms = true)).title)
        assertEquals(EntryDot.ADD, text.entry(entry(action = "added", kind = "add")).dot)
        assertEquals("Moved to trash", text.entry(entry(action = "trashed", kind = "delete")).title)
        assertEquals(EntryDot.DELETE, text.entry(entry(action = "trashed", kind = "delete")).dot)
        assertEquals("Restored from trash", text.entry(entry(action = "restored", kind = "add")).title)
        assertEquals("Website", text.entry(entry(deviceName = null, deviceId = null)).by)
        assertEquals("A phone", text.entry(entry(deviceName = null)).by)
        assertEquals("Import", text.entry(entry(action = "imported", kind = "bulk", deviceName = null, deviceId = null)).by)
        assertEquals("Undo · Moved to trash", text.entry(entry(action = "trashed", kind = "delete", undoOf = 7)).title)
    }

    @Test
    fun `summaries count and say what's among them`() {
        val first = text.entry(entry(action = "synced", kind = "bulk", label = "", info = """{"first":true,"rows":1250,"transactions":1}"""))
        assertEquals("First sync: 1,250 changes", first.title)
        assertEquals("1 transaction among them", first.note)
        assertEquals("", first.subject)
        assertEquals(EntryDot.BULK, first.dot)
        val import = text.entry(entry(action = "imported", kind = "bulk", label = "", info = """{"transactions":3}"""))
        assertEquals("Backup imported: 3 transactions", import.title)
        assertEquals("Earlier changes can't be undone after this.", import.note)
    }

    @Test
    fun `loans settle, get paid off and open again`() {
        val settled = text.entry(
            entry(tbl = "loans", label = "Example Person", info = """{"currency":"INR","fields":{"status":["ACTIVE","SETTLED"],"remainingAmount":["250","0"]}}"""),
        )
        assertEquals("Settled up", settled.title)
        assertEquals("₹250 was still owed", settled.note)
        assertEquals("Loan · Example Person", settled.subject)
        assertNull(text.entry(entry(tbl = "loans", info = """{"currency":"INR","byRepayment":true,"fields":{"status":["ACTIVE","SETTLED"]}}""")).note)
        val reopened = text.entry(entry(tbl = "loans", info = """{"currency":"INR","fields":{"status":["SETTLED","ACTIVE"],"remainingAmount":["0","250"]}}"""))
        assertEquals("Opened again", reopened.title)
        assertEquals("₹250 owed", reopened.note)
    }

    @Test
    fun `a transaction's links read one phrase each`() {
        val t = text.entry(
            entry(
                info = """{"amount":"30","currency":"EUR","links":{"splits":3,"tagsAdded":["Trip"],"tagsRemoved":["Work"],"people":0,
                "moneyBack":[{"amount":"5","linked":true}],"goals":[{"name":"Holiday","amount":"30","currency":"EUR","removed":false}],
                "group":{"name":"Flat","removed":false},"paidBy":{"amount":"10","removed":true},"trip":{"name":"Goa","left":true}}}""",
            ),
        )
        assertEquals(
            "Split into 3 categories; Tags: +Trip −Work; Split with people removed; Money back linked: 5\u00A0€; " +
                "Counted toward “Holiday”: 30\u00A0€; Split with group “Flat”; No longer paid by someone else; Left out of trip “Goa”",
            t.title,
        )
    }

    @Test
    fun `what it doesn't know reads as a plain line`() {
        val t = text.entry(entry(action = "merged", kind = "merge", tbl = "wallet_things", label = "", info = """{"weird":[1,2]}"""))
        assertEquals("Changed", t.title)
        assertEquals("Wallet things", t.subject)
        assertEquals(EntryDot.BULK, t.dot)
        assertEquals("Settings changed", text.entry(entry(tbl = "preferences", info = """{"plain":true,"rows":3}""")).title)
        assertEquals("Transaction details changed", text.entry(entry(tbl = "loan_shares", info = """{"plain":true}""")).title)
        assertEquals("Wallet things changed", text.entry(entry(tbl = "wallet_things", info = """{"plain":true}""")).title)
        assertEquals("Some new field: a → b", text.entry(entry(info = """{"fields":{"someNewField":["a","b"]}}""")).title)
        // Nothing at all: still a line, never a crash.
        assertEquals("Changed", text.entry(ActivityEntry(id = 2)).title)
    }

    @Test
    fun `the undo dialog says what will happen`() {
        assertTrue(
            text.undoText(entry(action = "added", kind = "add"), redo = false)
                .startsWith("“Example Cafe” moves to the trash, as Delete does. You can restore it from Trash, or Redo here. Its account balance"),
        )
        assertTrue(text.undoText(entry(action = "trashed", kind = "delete", label = null), redo = false).startsWith("It comes back from the trash"))
        assertEquals(
            "The category of “Example Cafe” goes back to what it was. Nothing else changes.",
            text.undoText(entry(info = """{"fields":{"category":["Food","Travel"]}}"""), redo = false),
        )
        assertEquals(
            "The category, note of “Example Cafe” go back to what they were. Nothing else changes.",
            text.undoText(entry(info = """{"fields":{"category":["a","b"],"description":["c","d"]}}"""), redo = false),
        )
        assertTrue(text.undoText(entry(tbl = "categories", label = "Food", info = """{"fields":{"name":["Food","Meals"]}}"""), redo = false).contains("every transaction, budget and rule"))
        assertEquals("The loan with Example Person is settled again, as Settle up does.", text.undoText(entry(tbl = "loans", label = "Example Person"), redo = true))
        assertEquals("This makes the change again, as a new change made now.", text.undoText(entry(), redo = true))
    }
}
