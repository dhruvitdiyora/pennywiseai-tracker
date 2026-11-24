package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.dao.LoanEventDao
import com.pennywiseai.tracker.data.database.dao.SubscriptionDao
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionState
import com.pennywiseai.tracker.domain.spending.EmiSchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.RoundingMode
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loan events of fixed-term plans (prepayments, rate changes, foreclosure,
 * statement re-base). Every change re-syncs the plan's stored EMI, instalment
 * count and state with the replayed schedule, so the list, reminders and
 * mark-paid keep working from the subscription row alone.
 */
@Singleton
class LoanEventRepository @Inject constructor(
    private val loanEventDao: LoanEventDao,
    private val subscriptionDao: SubscriptionDao,
) {
    /** Every plan's events, by subscription id, in date order. */
    fun observeByPlan(): Flow<Map<Long, List<LoanEventEntity>>> =
        loanEventDao.observeAll().map { all -> all.groupBy { it.subscriptionId } }

    suspend fun eventsFor(subscriptionId: Long): List<LoanEventEntity> =
        loanEventDao.getForSubscription(subscriptionId)

    /** Records [event] on its plan, keeping the plan's base terms on the first one. */
    suspend fun add(event: LoanEventEntity) {
        val sub = subscriptionDao.getSubscriptionById(event.subscriptionId) ?: return
        val based = if (sub.emiBaseAmount == null) {
            sub.copy(emiBaseAmount = sub.amount, emiBaseTotalPayments = sub.totalPayments)
        } else {
            sub
        }
        loanEventDao.insert(event.copy(id = 0))
        subscriptionDao.updateSubscription(synced(based, loanEventDao.getForSubscription(sub.id), reopen = false))
    }

    /** Undoes [event]; removing a foreclosure reopens the plan if instalments are left. */
    suspend fun remove(event: LoanEventEntity) {
        loanEventDao.deleteById(event.id)
        val sub = subscriptionDao.getSubscriptionById(event.subscriptionId) ?: return
        val reopen = event.type == LoanEventType.FORECLOSURE
        subscriptionDao.updateSubscription(synced(sub, loanEventDao.getForSubscription(sub.id), reopen))
    }

    /** Removes a plan's foreclosure, if it has one (the plan is being reactivated). */
    suspend fun removeForeclosure(subscriptionId: Long) {
        loanEventDao.getForSubscription(subscriptionId)
            .filter { it.type == LoanEventType.FORECLOSURE }
            .forEach { remove(it) }
    }

    /** Re-syncs a plan after its terms were edited (e.g. payments made). */
    suspend fun resync(subscriptionId: Long) {
        val events = loanEventDao.getForSubscription(subscriptionId)
        if (events.isEmpty()) return
        val sub = subscriptionDao.getSubscriptionById(subscriptionId) ?: return
        subscriptionDao.updateSubscription(synced(sub, events, reopen = false))
    }

    /** A deleted plan takes its events with it (no foreign key, see LoanEventEntity). */
    suspend fun deleteForPlan(subscriptionId: Long) = loanEventDao.deleteForSubscription(subscriptionId)

    companion object {
        /**
         * [sub] with its stored EMI, instalment count and state matching the
         * schedule replayed over [events]. With no events left it goes back to
         * its base terms. [reopen]: a foreclosure was just undone.
         */
        fun synced(sub: SubscriptionEntity, events: List<LoanEventEntity>, reopen: Boolean): SubscriptionEntity {
            val now = LocalDateTime.now()
            if (events.isEmpty()) {
                val baseAmount = sub.emiBaseAmount ?: return sub
                val total = sub.emiBaseTotalPayments ?: sub.totalPayments
                return sub.copy(
                    amount = baseAmount,
                    totalPayments = total,
                    emiBaseAmount = null,
                    emiBaseTotalPayments = null,
                    state = reopened(sub, total, reopen),
                    updatedAt = now,
                )
            }
            val plan = EmiSchedule.of(sub, events) ?: return sub
            val total = plan.regularPayments
            return if (plan.isForeclosed) {
                sub.copy(
                    totalPayments = total,
                    paymentsMade = sub.paymentsMade.coerceAtMost(total),
                    state = SubscriptionState.ENDED,
                    updatedAt = now,
                )
            } else {
                sub.copy(
                    amount = (plan.currentEmi ?: sub.amount).setScale(2, RoundingMode.HALF_UP),
                    totalPayments = total,
                    paymentsMade = sub.paymentsMade.coerceAtMost(total),
                    state = reopened(sub, total, reopen),
                    updatedAt = now,
                )
            }
        }

        private fun reopened(sub: SubscriptionEntity, total: Int?, reopen: Boolean): SubscriptionState =
            if (reopen && sub.state == SubscriptionState.ENDED && total != null && sub.paymentsMade < total) {
                SubscriptionState.ACTIVE
            } else {
                sub.state
            }
    }
}
