package com.pennywiseai.tracker.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pennywiseai.tracker.MainActivity
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.dao.CategoryDao
import com.pennywiseai.tracker.data.database.dao.TransactionDao
import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionState
import com.pennywiseai.tracker.data.repository.SubscriptionRepository
import com.pennywiseai.tracker.domain.spending.Bill
import com.pennywiseai.tracker.domain.spending.BillSource
import com.pennywiseai.tracker.domain.spending.RecurringCharge
import com.pennywiseai.tracker.domain.spending.UpcomingPaymentsLoader
import com.pennywiseai.tracker.receiver.BillReminderActionReceiver
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.bidiIsolate
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * The morning heads-up for a bill due tomorrow: one notification per active
 * expense subscription, with "Mark paid" and "Skip this time" actions so the
 * schedule stays right without opening the app. A bill the bank reports paying
 * (one created from a mandate SMS, or one an SMS charge already paid) gets the heads-up without
 * them: its SMS marks it paid, and a manual payment on top would count it twice. Users silence it from the system's
 * notification settings (channel "Bill reminders"). It is also the daily run that asks about a
 * trip with no end date ([TripNudgeChecker]).
 *
 * Credit card bills get a heads-up too, three days and one day before they fall
 * due ([cardBillsDueSoon]), with no actions: a card payment is read from the
 * transfer that pays it.
 */
@HiltWorker
class BillReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val subscriptionRepository: SubscriptionRepository,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val upcomingPaymentsLoader: UpcomingPaymentsLoader,
    private val tripNudgeChecker: TripNudgeChecker
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Pin the next run back to 9 AM local, as DailySummaryWorker does for 9 PM.
        runCatching {
            WorkManager.getInstance(applicationContext).updateWork(
                PeriodicWorkRequestBuilder<BillReminderWorker>(1, TimeUnit.DAYS)
                    .setId(id)
                    .setNextScheduleTimeOverride(nextRun(ZonedDateTime.now()).toInstant().toEpochMilli())
                    .build()
            )
        }

        val context = applicationContext
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return Result.success()
        // The same morning run also asks whether a trip with no end date is still on.
        runCatching { tripNudgeChecker.check() }.onFailure { Log.e(TAG, "Trip nudge check failed", it) }
        // Recurring income added by hand is stored as EXPENSE today; its category
        // still says income, so it isn't reminded (or booked) as a bill.
        val today = LocalDate.now()
        val due = dueTomorrow(subscriptionRepository.getActiveSubscriptions().first(), today)
            .filterNot { sub -> sub.category?.let { categoryDao.getCategoryByName(it)?.isIncome } == true }
        // In the active profile's scope, leaving out ignored and hidden cards, as the
        // calendar and Safe to spend count them.
        val cardBills = cardBillsDueSoon(
            upcomingPaymentsLoader.observe(today, today.plusDays(CARD_LEAD_DAYS.max().toLong())).first(),
            today
        )
        if (due.isEmpty() && cardBills.isEmpty()) return Result.success()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.bill_reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.bill_reminder_channel_description) }
        )
        due.forEach { sub ->
            val notificationId = notificationId(sub.id)
            val dueDate = sub.nextPaymentDate ?: return@forEach
            // Paid by a bank debit or a transfer the bank reports: its SMS records
            // the payment, so a manual one would count it twice. A mandate shows
            // as its UMN or, for parsers that have none (HDFC, Federal), the SMS
            // it was created from; a manual bill keeps notes there instead, told
            // apart the way the Subscriptions screen does ("Manual Entry").
            val paidBySms = sub.umn != null ||
                (sub.smsBody != null && sub.bankName != "Manual Entry") ||
                transactionDao.getBankChargedRecurringMerchants(sub.currency).any { RecurringCharge.sameMerchant(it, sub.merchantName) }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.bill_reminder_title, context.bidiIsolate(sub.merchantName)))
                .setContentText(
                    context.getString(
                        R.string.bill_reminder_text,
                        CurrencyFormatter.formatCurrency(sub.amount, sub.currency, maskIfHidden = false),
                        cycleLabel(context, sub.billingCycle)
                    )
                )
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        notificationId,
                        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                // Figures stay off the lock screen, like the other alerts (#734).
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            if (!paidBySms) {
                builder
                    .addAction(
                        0,
                        context.getString(R.string.bill_reminder_action_paid),
                        BillReminderActionReceiver.actionIntent(context, BillReminderActionReceiver.ACTION_PAID, sub.id, dueDate, notificationId)
                    )
                    .addAction(
                        0,
                        context.getString(R.string.bill_reminder_action_skip),
                        BillReminderActionReceiver.actionIntent(context, BillReminderActionReceiver.ACTION_SKIP, sub.id, dueDate, notificationId)
                    )
            }
            notificationManager.notify(notificationId, builder.build())
        }
        cardBills.forEach { (bill, days) -> notifyCardBill(context, notificationManager, bill, days) }
        return Result.success()
    }

    private fun notifyCardBill(context: Context, notificationManager: NotificationManager, bill: Bill, days: Int) {
        val card = bill.source as? BillSource.Card ?: return
        val name = context.bidiIsolate(bill.name)
        val title = if (days == 1) {
            context.getString(R.string.card_bill_reminder_title_tomorrow, name)
        } else {
            context.resources.getQuantityString(R.plurals.card_bill_reminder_title_in_days, days, name, days)
        }
        val text = context.getString(
            R.string.card_bill_reminder_text,
            CurrencyFormatter.formatCurrency(bill.amount.amount, bill.amount.currency, maskIfHidden = false),
            bill.dueDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        )
        val tag = cardNotificationTag(card)
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_ACCOUNT_BANK, card.bankName)
            .putExtra(MainActivity.EXTRA_OPEN_ACCOUNT_LAST4, card.accountLast4)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    tag.hashCode(),
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            // Figures stay off the lock screen, like the other alerts (#734).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        notificationManager.notify(tag, CARD_NOTIFICATION_ID, builder.build())
    }

    companion object {
        private const val TAG = "BillReminderWorker"
        private const val WORK_NAME = "bill_reminders"
        private const val CHANNEL_ID = "bill_reminders"
        private const val REMINDER_HOUR = 9

        /**
         * One id per subscription so a re-run replaces rather than stacks. Negative
         * and below the fixed ids (-2, -3): transaction alerts use the transaction id.
         */
        fun notificationId(subscriptionId: Long): Int = (-1000L - subscriptionId).toInt()

        /** How many days ahead of a card bill's due date it is reminded. */
        internal val CARD_LEAD_DAYS = setOf(3, 1)

        /**
         * A card's reminder is told apart by its tag (one per card, so a re-run
         * replaces it), under one fixed id: the tag keeps it clear of the untagged
         * subscription and transaction ids.
         */
        private const val CARD_NOTIFICATION_ID = 1

        internal fun cardNotificationTag(card: BillSource.Card): String = "card_bill:${card.bankName}|${card.accountLast4}"

        /**
         * The card bills to remind of on [today], each with how many days are left:
         * those still owing that fall due in exactly one of [CARD_LEAD_DAYS] days.
         * Overdue bills and the due day itself get no reminder.
         */
        internal fun cardBillsDueSoon(bills: List<Bill>, today: LocalDate): List<Pair<Bill, Int>> =
            bills.mapNotNull { bill ->
                if (!bill.isCardBill || bill.amount.amount.signum() <= 0) return@mapNotNull null
                val days = ChronoUnit.DAYS.between(today, bill.dueDate).toInt()
                if (days in CARD_LEAD_DAYS) bill to days else null
            }

        /** Active expense subscriptions whose next payment falls on the day after [today]. */
        internal fun dueTomorrow(subscriptions: List<SubscriptionEntity>, today: LocalDate): List<SubscriptionEntity> {
            val tomorrow = today.plusDays(1)
            return subscriptions.filter {
                it.state == SubscriptionState.ACTIVE &&
                    it.direction == SubscriptionDirection.EXPENSE &&
                    it.nextPaymentDate == tomorrow
            }
        }

        /** The next local 9 AM strictly after [now]; zone-aware, so DST shifts keep it at 9 AM. */
        internal fun nextRun(now: ZonedDateTime): ZonedDateTime {
            val today = now.toLocalDate().atTime(REMINDER_HOUR, 0).atZone(now.zone)
            return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(REMINDER_HOUR, 0).atZone(now.zone)
        }

        /** Billing cycles are stored as English keys; only the label is translated. */
        private fun cycleLabel(context: Context, cycle: String): String = when (cycle) {
            "Monthly" -> context.getString(R.string.add_sub_cycle_monthly)
            "Quarterly" -> context.getString(R.string.add_sub_cycle_quarterly)
            "Semi-Annual" -> context.getString(R.string.add_sub_cycle_semi_annual)
            "Annual" -> context.getString(R.string.add_sub_cycle_annual)
            "Weekly" -> context.getString(R.string.add_sub_cycle_weekly)
            else -> cycle
        }

        /** Daily at 9 AM local. KEEP so re-enqueuing on every app start doesn't reset the schedule. */
        // ponytail: WorkManager, not an exact alarm: under Doze the reminder can land a little after 9 AM.
        fun enqueuePeriodic(context: Context) {
            val now = ZonedDateTime.now()
            val request = PeriodicWorkRequestBuilder<BillReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, nextRun(now)))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
