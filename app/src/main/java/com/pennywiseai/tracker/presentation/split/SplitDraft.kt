package com.pennywiseai.tracker.presentation.split

import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.domain.loan.SplitShare
import java.math.BigDecimal

/**
 * A split chosen before its transaction exists (Add screen). Only the form is
 * kept: an equal split follows the amount, a custom one must still add up.
 */
data class SplitDraft(val form: SplitForm) {
    /** Whether the split can be applied to a bill of [total]. */
    fun fits(total: BigDecimal, currency: String): Boolean {
        if (form.preview(total, currency).error != null) return false
        // A bill somebody else paid needs a part of yours to add as spending.
        return form.payer == null || yourPart(total, currency).signum() > 0
    }

    fun yourPart(total: BigDecimal, currency: String): BigDecimal = form.preview(total, currency).yours

    /** What the transaction is saved as: the whole bill, or your part when somebody else paid. */
    fun amountToSave(total: BigDecimal, currency: String): BigDecimal =
        if (form.payer == null) total else yourPart(total, currency)
}

/** Attaches this draft to the just-saved [transactionId]; [billTotal] is the whole bill. */
suspend fun SplitDraft.applyTo(
    transactionId: Long,
    billTotal: BigDecimal,
    currency: String,
    loans: LoanRepository,
    groups: PeopleGroupRepository,
) {
    val payer = form.payer
    if (payer != null) {
        loans.saveBorrowedBill(transactionId, payer, billTotal)
    } else {
        val shares = form.preview(billTotal, currency).shares
        loans.saveSplit(transactionId, form.people.zip(shares) { p, a -> SplitShare(p.name, a) })
    }
    groups.setBillGroup(transactionId, form.groupId)
}
