package com.pennywiseai.tracker.data.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.BudgetCategoryEntity
import com.pennywiseai.tracker.data.database.entity.BudgetCategoryMonthSnapshotEntity
import com.pennywiseai.tracker.data.database.entity.BudgetEntity
import com.pennywiseai.tracker.data.database.entity.BudgetMonthSnapshotEntity
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.ExchangeRateEntity
import com.pennywiseai.tracker.data.database.entity.GoalContributionEntity
import com.pennywiseai.tracker.data.database.entity.GoalEntity
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.MerchantAliasEntity
import com.pennywiseai.tracker.data.database.entity.MerchantMappingEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupMemberEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.RecurringTransactionEntity
import com.pennywiseai.tracker.data.database.entity.RefundLinkEntity
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.database.entity.RuleApplicationEntity
import com.pennywiseai.tracker.data.database.entity.RuleEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.SyncIdEntity
import com.pennywiseai.tracker.data.database.entity.SyncOutboxEntity
import com.pennywiseai.tracker.data.database.entity.SyncStateEntity
import com.pennywiseai.tracker.data.database.entity.TagEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagCrossRef
import com.pennywiseai.tracker.data.database.entity.TripExclusionEntity
import com.pennywiseai.tracker.data.database.entity.UnrecognizedSmsEntity
import kotlinx.coroutines.flow.Flow

/**
 * Web sync's state, ids and outbox, and the synced rows read by key and written as they come
 * from the server. Upserts (insert, else update by key) never delete a row first, so a pulled
 * transaction doesn't cascade its splits and tags away the way REPLACE would.
 */
@Dao
interface SyncDao {
    // ── state ──
    @Query("SELECT `value` FROM sync_state WHERE name = :name")
    suspend fun state(name: String): String?

    @Query("INSERT OR REPLACE INTO sync_state (name, `value`) VALUES (:name, :value)")
    suspend fun setState(name: String, value: String?)

    @Query("DELETE FROM sync_state WHERE name = :name")
    suspend fun clearState(name: String)

    @Query("DELETE FROM sync_state")
    suspend fun clearAllState()

    @Query("SELECT * FROM sync_state")
    fun observeState(): Flow<List<SyncStateEntity>>

    // ── ids ──
    @Query("SELECT sync_id FROM sync_ids WHERE tbl = :tbl AND local_key = :localKey")
    suspend fun syncIdOf(tbl: String, localKey: String): String?

    @Query("SELECT * FROM sync_ids WHERE sync_id = :syncId")
    suspend fun bySyncId(syncId: String): SyncIdEntity?

    /** Binds a row to a sync id; an older binding of either side is replaced. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun bind(id: SyncIdEntity)

    @Query("DELETE FROM sync_ids WHERE tbl = :tbl AND local_key = :localKey")
    suspend fun unbind(tbl: String, localKey: String)

    @Query("SELECT local_key FROM sync_ids WHERE tbl = :tbl")
    suspend fun boundKeys(tbl: String): List<String>

    @Query("DELETE FROM sync_ids")
    suspend fun clearIds()

    // ── outbox ──
    @Query("SELECT * FROM sync_outbox ORDER BY seq LIMIT :limit")
    suspend fun outbox(limit: Int): List<SyncOutboxEntity>

    @Insert
    suspend fun addOutbox(entry: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE tbl = :tbl AND local_key = :localKey AND seq <= :maxSeq")
    suspend fun dropOutbox(tbl: String, localKey: String, maxSeq: Long)

    @Query("DELETE FROM sync_outbox WHERE seq <= :maxSeq")
    suspend fun dropOutboxUpTo(maxSeq: Long)

    /** A pulled version won over these older local changes. */
    @Query("DELETE FROM sync_outbox WHERE tbl = :tbl AND local_key = :localKey AND changed_at <= :changedAt")
    suspend fun dropOutboxOlder(tbl: String, localKey: String, changedAt: Long)

    @Query("SELECT MAX(changed_at) FROM sync_outbox WHERE tbl = :tbl AND local_key = :localKey")
    suspend fun pendingChangedAt(tbl: String, localKey: String): Long?

    @Query("SELECT COALESCE(MAX(seq), 0) FROM sync_outbox")
    suspend fun maxOutboxSeq(): Long

    @Query("DELETE FROM sync_outbox")
    suspend fun clearOutbox()

    /** Rows waiting to go up (many changes of one row count once). */
    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT tbl, local_key FROM sync_outbox)")
    fun observePending(): Flow<Int>

    /** [observePending], read once. */
    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT tbl, local_key FROM sync_outbox)")
    suspend fun pendingCount(): Int

    // ── rows by key ──
    @Query("SELECT * FROM transactions WHERE id IN (:ids)") suspend fun transactions(ids: List<Long>): List<TransactionEntity>
    @Query("SELECT * FROM categories WHERE id IN (:ids)") suspend fun categories(ids: List<Long>): List<CategoryEntity>
    @Query("SELECT * FROM cards WHERE id IN (:ids)") suspend fun cards(ids: List<Long>): List<CardEntity>
    @Query("SELECT * FROM account_balances WHERE id IN (:ids)") suspend fun accountBalances(ids: List<Long>): List<AccountBalanceEntity>
    @Query("SELECT * FROM subscriptions WHERE id IN (:ids)") suspend fun subscriptions(ids: List<Long>): List<SubscriptionEntity>
    @Query("SELECT * FROM merchant_mappings WHERE merchant_name IN (:keys)") suspend fun merchantMappings(keys: List<String>): List<MerchantMappingEntity>
    @Query("SELECT * FROM merchant_aliases WHERE merchant_name IN (:keys)") suspend fun merchantAliases(keys: List<String>): List<MerchantAliasEntity>
    @Query("SELECT * FROM unrecognized_sms WHERE id IN (:ids)") suspend fun unrecognizedSms(ids: List<Long>): List<UnrecognizedSmsEntity>
    @Query("SELECT * FROM transaction_rules WHERE id IN (:keys)") suspend fun rules(keys: List<String>): List<RuleEntity>
    @Query("SELECT * FROM rule_applications WHERE id IN (:keys)") suspend fun ruleApplications(keys: List<String>): List<RuleApplicationEntity>
    @Query("SELECT * FROM exchange_rates WHERE id IN (:ids)") suspend fun exchangeRates(ids: List<Long>): List<ExchangeRateEntity>
    @Query("SELECT * FROM budgets WHERE id IN (:ids)") suspend fun budgets(ids: List<Long>): List<BudgetEntity>
    @Query("SELECT * FROM budget_categories WHERE id IN (:ids)") suspend fun budgetCategories(ids: List<Long>): List<BudgetCategoryEntity>
    @Query("SELECT * FROM transaction_splits WHERE id IN (:ids)") suspend fun transactionSplits(ids: List<Long>): List<TransactionSplitEntity>
    @Query("SELECT * FROM loans WHERE id IN (:ids)") suspend fun loans(ids: List<Long>): List<LoanEntity>
    @Query("SELECT * FROM transaction_groups WHERE id IN (:ids)") suspend fun transactionGroups(ids: List<Long>): List<TransactionGroupEntity>
    @Query("SELECT * FROM trip_exclusions WHERE group_id IN (:groupIds)") suspend fun tripExclusions(groupIds: List<Long>): List<TripExclusionEntity>
    @Query("SELECT * FROM profiles WHERE id IN (:ids)") suspend fun profiles(ids: List<Long>): List<ProfileEntity>
    @Query("SELECT * FROM people WHERE id IN (:ids)") suspend fun people(ids: List<Long>): List<PersonEntity>
    @Query("SELECT * FROM budget_month_snapshots WHERE id IN (:ids)") suspend fun budgetMonthSnapshots(ids: List<Long>): List<BudgetMonthSnapshotEntity>
    @Query("SELECT * FROM budget_category_month_snapshots WHERE id IN (:ids)") suspend fun budgetCategoryMonthSnapshots(ids: List<Long>): List<BudgetCategoryMonthSnapshotEntity>
    @Query("SELECT * FROM tags WHERE id IN (:ids)") suspend fun tags(ids: List<Long>): List<TagEntity>
    @Query("SELECT * FROM transaction_tag_cross_ref WHERE transaction_id IN (:transactionIds)") suspend fun tagLinks(transactionIds: List<Long>): List<TransactionTagCrossRef>
    @Query("SELECT * FROM recurring_transactions WHERE id IN (:ids)") suspend fun recurringTransactions(ids: List<Long>): List<RecurringTransactionEntity>
    @Query("SELECT * FROM goals WHERE id IN (:ids)") suspend fun goals(ids: List<Long>): List<GoalEntity>
    @Query("SELECT * FROM goal_contributions WHERE id IN (:ids)") suspend fun goalContributions(ids: List<Long>): List<GoalContributionEntity>
    @Query("SELECT * FROM loan_shares WHERE id IN (:ids)") suspend fun loanShares(ids: List<Long>): List<LoanShareEntity>
    @Query("SELECT * FROM card_spend_goals WHERE id IN (:ids)") suspend fun cardSpendGoals(ids: List<Long>): List<CardSpendGoalEntity>
    @Query("SELECT * FROM reward_hints WHERE id IN (:ids)") suspend fun rewardHints(ids: List<Long>): List<RewardHintEntity>
    @Query("SELECT * FROM loan_events WHERE id IN (:ids)") suspend fun loanEvents(ids: List<Long>): List<LoanEventEntity>
    @Query("SELECT * FROM refund_links WHERE id IN (:ids)") suspend fun refundLinks(ids: List<Long>): List<RefundLinkEntity>
    @Query("SELECT * FROM people_groups WHERE id IN (:ids)") suspend fun peopleGroups(ids: List<Long>): List<PeopleGroupEntity>
    @Query("SELECT * FROM people_group_members WHERE group_id IN (:groupIds)")
    suspend fun peopleGroupMembers(groupIds: List<Long>): List<PeopleGroupMemberEntity>
    @Query("SELECT * FROM people_group_bills WHERE transaction_id IN (:ids)") suspend fun peopleGroupBills(ids: List<Long>): List<PeopleGroupBillEntity>
    @Query("SELECT * FROM borrowed_bills WHERE transaction_id IN (:ids)") suspend fun borrowedBills(ids: List<Long>): List<BorrowedBillEntity>

    // ── rows from the server (each returns the new row id on insert, -1 when it updated) ──
    @Upsert suspend fun upsert(row: TransactionEntity): Long
    @Upsert suspend fun upsert(row: CategoryEntity): Long
    @Upsert suspend fun upsert(row: CardEntity): Long
    @Upsert suspend fun upsert(row: AccountBalanceEntity): Long
    @Upsert suspend fun upsert(row: SubscriptionEntity): Long
    @Upsert suspend fun upsert(row: MerchantMappingEntity): Long
    @Upsert suspend fun upsert(row: MerchantAliasEntity): Long
    @Upsert suspend fun upsert(row: UnrecognizedSmsEntity): Long
    @Upsert suspend fun upsert(row: RuleEntity): Long
    @Upsert suspend fun upsert(row: RuleApplicationEntity): Long
    @Upsert suspend fun upsert(row: ExchangeRateEntity): Long
    @Upsert suspend fun upsert(row: BudgetEntity): Long
    @Upsert suspend fun upsert(row: BudgetCategoryEntity): Long
    @Upsert suspend fun upsert(row: TransactionSplitEntity): Long
    @Upsert suspend fun upsert(row: LoanEntity): Long
    @Upsert suspend fun upsert(row: TransactionGroupEntity): Long
    @Upsert suspend fun upsert(row: TripExclusionEntity): Long
    @Upsert suspend fun upsert(row: ProfileEntity): Long
    @Upsert suspend fun upsert(row: PersonEntity): Long
    @Upsert suspend fun upsert(row: BudgetMonthSnapshotEntity): Long
    @Upsert suspend fun upsert(row: BudgetCategoryMonthSnapshotEntity): Long
    @Upsert suspend fun upsert(row: TagEntity): Long
    @Upsert suspend fun upsert(row: TransactionTagCrossRef): Long
    @Upsert suspend fun upsert(row: RecurringTransactionEntity): Long
    @Upsert suspend fun upsert(row: GoalEntity): Long
    @Upsert suspend fun upsert(row: GoalContributionEntity): Long
    @Upsert suspend fun upsert(row: LoanShareEntity): Long
    @Upsert suspend fun upsert(row: CardSpendGoalEntity): Long
    @Upsert suspend fun upsert(row: RewardHintEntity): Long
    @Upsert suspend fun upsert(row: LoanEventEntity): Long
    @Upsert suspend fun upsert(row: RefundLinkEntity): Long
    @Upsert suspend fun upsert(row: PeopleGroupEntity): Long
    @Upsert suspend fun upsert(row: PeopleGroupMemberEntity): Long
    @Upsert suspend fun upsert(row: PeopleGroupBillEntity): Long
    @Upsert suspend fun upsert(row: BorrowedBillEntity): Long
}
