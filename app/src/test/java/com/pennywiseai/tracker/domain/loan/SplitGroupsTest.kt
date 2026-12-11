package com.pennywiseai.tracker.domain.loan

import com.pennywiseai.tracker.data.backup.DatabaseSnapshot
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.canMarkReimbursable
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.ledger.countedAmount
import com.pennywiseai.tracker.presentation.split.FormPerson
import com.pennywiseai.tracker.presentation.split.SplitDraft
import com.pennywiseai.tracker.presentation.split.SplitForm
import com.pennywiseai.tracker.presentation.split.SplitMode
import com.pennywiseai.tracker.presentation.split.canSplit
import com.pennywiseai.tracker.presentation.split.BillBlock
import com.pennywiseai.tracker.presentation.split.reimburseBlock
import com.pennywiseai.tracker.presentation.split.splitBlock
import com.pennywiseai.tracker.presentation.split.withPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/** Splitting with people and groups: share math, drafts, bills others paid, pay-back matching. */
class SplitGroupsTest {
    private fun d(v: String) = BigDecimal(v)
    private val day = LocalDateTime.of(2026, 10, 1, 20, 0)

    private fun txn(
        amount: String,
        merchant: String = "Dinner",
        type: TransactionType = TransactionType.EXPENSE,
        currency: String = "INR",
        at: LocalDateTime = day,
    ) = TransactionEntity(
        id = 1, amount = d(amount), merchantName = merchant, category = "Food", transactionType = type,
        dateTime = at, transactionHash = "synthetic", currency = currency,
    )

    private fun draft(vararg names: String, payer: String? = null) =
        SplitDraft(SplitForm(people = names.map { FormPerson(it) }, payer = payer))

    @Test
    fun `500 between five people is 100 each and only 100 counts`() {
        val shares = SplitRules.equalShares(d("500"), 4, "INR")
        assertTrue(shares.all { it.compareTo(d("100")) == 0 })
        assertEquals(0, SplitRules.yourPart(d("500"), shares).compareTo(d("100")))
        val bill = txn("500").copy(lentSharesTotal = shares.fold(BigDecimal.ZERO, BigDecimal::add))
        assertEquals(0, bill.countedAmount().compareTo(d("100")))
    }

    @Test
    fun `100 between three leaves the extra paisa with you`() {
        val shares = SplitRules.equalShares(d("100"), 2, "INR")
        assertEquals(listOf(d("33.33"), d("33.33")), shares)
        assertEquals(d("33.34"), SplitRules.yourPart(d("100"), shares))
    }

    @Test
    fun `an equal draft follows the amount`() {
        val split = draft("Person A", "Person B", "Person C", "Person D")
        assertEquals(0, split.yourPart(d("500"), "INR").compareTo(d("100")))
        assertEquals(0, split.yourPart(d("1000"), "INR").compareTo(d("200")))
        assertEquals(d("500"), split.amountToSave(d("500"), "INR"))
    }

    @Test
    fun `a custom draft that no longer adds up does not fit`() {
        val form = SplitForm(people = listOf(FormPerson("Person A", "200")), mode = SplitMode.CUSTOM, yourPart = "300")
        assertTrue(SplitDraft(form).fits(d("500"), "INR"))
        assertFalse(SplitDraft(form).fits(d("600"), "INR"))
    }

    @Test
    fun `a bill somebody else paid is saved as your part`() {
        val split = draft("Person A", "Person B", "Person C", "Person D", payer = "Person A")
        assertTrue(split.fits(d("500"), "INR"))
        assertEquals(0, split.amountToSave(d("500"), "INR").compareTo(d("100")))
        // With no part of yours there is nothing to add.
        val none = SplitForm(people = listOf(FormPerson("Person A", "500")), mode = SplitMode.CUSTOM, yourPart = "0", payer = "Person A")
        assertFalse(SplitDraft(none).fits(d("500"), "INR"))
    }

    @Test
    fun `adding people skips blanks, repeats and overflow`() {
        assertEquals(listOf("Person A"), withPerson(listOf("Person A"), " person a "))
        assertEquals(listOf("Person A"), withPerson(listOf("Person A"), "  "))
        val full = (1..SplitRules.MAX_PEOPLE).map { "P$it" }
        assertEquals(full, withPerson(full, "One more"))
    }

    private fun loan(name: String, remaining: String, id: Long = 1, currency: String = "INR") = LoanEntity(
        id = id, personName = name, direction = LoanDirection.LENT, originalAmount = d(remaining), remainingAmount = d(remaining),
        currency = currency, createdAt = day,
    )

    private fun received(amount: String, from: String, currency: String = "INR") =
        txn(amount, from, TransactionType.INCOME, currency, day.plusDays(2))

    @Test
    fun `a pay back needs the name and the amount`() {
        val asha = loan("Asha Example", "100")
        assertEquals(asha, PaybackMatcher.match(received("100", "UPI ASHA E"), listOf(asha), emptyMap())?.loan)
        assertNull(PaybackMatcher.match(received("100", "Someone"), listOf(asha), emptyMap()))
        assertNull(PaybackMatcher.match(received("90", "Asha"), listOf(asha), emptyMap()))
        // A name inside another word is not the name.
        assertNull(PaybackMatcher.match(received("100", "Ashany Stores"), listOf(asha), emptyMap()))
    }

    @Test
    fun `one share of a bigger debt matches`() {
        val asha = loan("Asha", "350")
        assertEquals(asha, PaybackMatcher.match(received("100", "Asha"), listOf(asha), mapOf(1L to listOf(d("250"), d("100.00"))))?.loan)
    }

    @Test
    fun `no suggestion across currencies, for settled loans, or when two people fit`() {
        val asha = loan("Asha", "100")
        assertNull(PaybackMatcher.match(received("100", "Asha", "USD"), listOf(asha), emptyMap()))
        assertNull(PaybackMatcher.match(received("100", "Asha"), listOf(asha.copy(status = LoanStatus.SETTLED)), emptyMap()))
        assertNull(PaybackMatcher.match(received("100", "Asha"), listOf(asha, loan("Asha Other", "100", id = 2)), emptyMap())?.takeIf { it.loan.id == 2L })
        val two = listOf(loan("Asha One", "100"), loan("Asha Two", "100", id = 2))
        assertEquals(2L, PaybackMatcher.match(received("100", "Asha Two"), two, emptyMap())?.loan?.id)
        assertNull(PaybackMatcher.match(received("100", "Asha"), two, emptyMap()))
        assertNull(PaybackMatcher.match(received("100", "Asha").copy(loanId = 9), listOf(asha), emptyMap()))
        assertNull(PaybackMatcher.match(txn("100", "Asha"), listOf(asha), emptyMap()))
    }

    @Test
    fun oldBackupMissingPeopleGroups_restoresEmpty() {
        val snapshot = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString(DatabaseSnapshot.serializer(), "{}")
        assertTrue(snapshot.peopleGroups.isEmpty())
        assertTrue(snapshot.peopleGroupMembers.isEmpty())
        assertTrue(snapshot.peopleGroupBills.isEmpty())
        assertTrue(snapshot.borrowedBills.isEmpty())
    }

    @Test
    fun `money back on the incoming side is never offered as a pay back`() {
        val asha = loan("Asha", "100")
        assertEquals(asha, PaybackMatcher.match(received("100", "Asha"), listOf(asha), emptyMap())?.loan)
        assertNull(PaybackMatcher.match(received("100", "Asha").copy(refundLinkedTotal = d("40")), listOf(asha), emptyMap()))
    }

    @Test
    fun `one model per bill - split, reimbursable, money back or paid by somebody else`() {
        val plain = txn("500")
        val card = txn("500", type = TransactionType.CREDIT)
        assertTrue(canSplit(card))
        assertNull(splitBlock(plain, paidByOther = false))
        // Money back linked: not split, not marked reimbursable, and the menu says why.
        val withMoneyBack = plain.copy(refundedTotal = d("100"))
        assertFalse(canSplit(withMoneyBack))
        assertFalse(canMarkReimbursable(withMoneyBack))
        assertEquals(BillBlock.MONEY_BACK, splitBlock(withMoneyBack, paidByOther = false))
        assertEquals(BillBlock.MONEY_BACK, reimburseBlock(withMoneyBack, paidByOther = false))
        // Reimbursable: the split item explains; the reimbursable item isn't offered again.
        val pending = card.copy(reimbursementStatus = ReimbursementStatus.PENDING)
        assertEquals(BillBlock.REIMBURSABLE, splitBlock(pending, paidByOther = false))
        assertNull(reimburseBlock(pending, paidByOther = false))
        // Split: "Edit split" stays, reimbursable explains.
        val split = plain.copy(lentSharesTotal = d("400"))
        assertTrue(canSplit(split))
        assertEquals(BillBlock.SPLIT, reimburseBlock(split, paidByOther = false))
        // Somebody else paid: neither, both explained.
        assertEquals(BillBlock.PAID_BY_OTHER, splitBlock(plain, paidByOther = true))
        assertEquals(BillBlock.PAID_BY_OTHER, reimburseBlock(plain, paidByOther = true))
        // Not a bill at all: nothing offered, nothing to explain.
        assertNull(splitBlock(txn("500", type = TransactionType.INCOME), paidByOther = false))
        assertNull(reimburseBlock(txn("500", type = TransactionType.INCOME), paidByOther = false))
        assertNull(splitBlock(plain.copy(loanId = 3), paidByOther = false))
    }

    @Test
    fun `a split group's net is per currency, never added across, and settled leaves nothing`() {
        val net = com.pennywiseai.tracker.presentation.split.groupNet(
            listOf(
                com.pennywiseai.tracker.presentation.split.MemberBalance(1, "Person A", mapOf("INR" to d("300")), mapOf("USD" to d("10"))),
                com.pennywiseai.tracker.presentation.split.MemberBalance(2, "Person B", mapOf("inr" to d("200"), "EUR" to d("5")), mapOf("EUR" to d("5"))),
            ),
        )
        assertEquals(mapOf("INR" to d("500"), "USD" to d("-10")), net)
        assertTrue(com.pennywiseai.tracker.presentation.split.groupNet(emptyList()).isEmpty())
    }

    @Test
    fun `a bill is either split or reimbursable, never both`() {
        val plain = txn("500")
        assertTrue(canSplit(plain))
        assertTrue(canMarkReimbursable(plain))
        assertFalse(canSplit(plain.copy(reimbursementStatus = ReimbursementStatus.PENDING)))
        assertFalse(canMarkReimbursable(plain.copy(lentSharesTotal = d("400"))))
    }
}
