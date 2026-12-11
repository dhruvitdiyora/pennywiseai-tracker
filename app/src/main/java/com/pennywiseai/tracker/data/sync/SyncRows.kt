package com.pennywiseai.tracker.data.sync

import androidx.room3.PooledConnection
import com.pennywiseai.tracker.data.backup.backupJson
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.SyncDao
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
import com.pennywiseai.tracker.data.database.entity.TagEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagCrossRef
import com.pennywiseai.tracker.data.database.entity.TripExclusionEntity
import com.pennywiseai.tracker.data.database.entity.UnrecognizedSmsEntity
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * How one synced table's rows travel: read by local key, turned into the backup's JSON
 * ([backupJson], the same serializers a backup file uses) and back, and written as they come
 * from the server. One place per table; the engine is generic over these.
 */
internal class SyncRowType<E : Any>(
    val spec: SyncTableSpec,
    private val serializer: KSerializer<E>,
    /** The row's local key as text, as the triggers write it. */
    val keyOf: (E) -> String,
    private val loader: suspend SyncDao.(List<String>) -> List<E>,
    private val writer: suspend SyncDao.(E) -> Long,
    /** False for a row in the trash (soft-deleted): it goes up as a delete. */
    val isLive: (E) -> Boolean = { true },
    /** A row made on the web: it has no local id yet, so it gets one here. */
    val needsId: (E) -> Boolean = { false },
    /** Deletes a pulled tombstone's row by moving it to the trash, as the app does, instead of removing it. */
    private val trash: (suspend PennyWiseDatabase.(String) -> Unit)? = null,
) {
    val name: String get() = spec.name

    /** The rows with these keys that exist (a missing key is simply absent from the map). */
    suspend fun load(dao: SyncDao, keys: Collection<String>): Map<String, E> =
        keys.distinct().chunked(CHUNK).flatMap { dao.loader(it) }.associateBy(keyOf).filterKeys { it in keys }

    fun encode(row: E): JsonObject = backupJson.encodeToJsonElement(serializer, row).jsonObject

    fun decode(data: JsonObject): E = backupJson.decodeFromJsonElement(serializer, data)

    /** Inserts or updates [row] by its key; the new row id on insert, -1 on update. */
    suspend fun write(dao: SyncDao, row: E): Long = dao.writer(row)

    @Suppress("UNCHECKED_CAST")
    fun encodeAny(row: Any): JsonObject = encode(row as E)

    @Suppress("UNCHECKED_CAST")
    fun keyOfAny(row: Any): String = keyOf(row as E)

    @Suppress("UNCHECKED_CAST")
    fun isLiveAny(row: Any): Boolean = isLive(row as E)

    @Suppress("UNCHECKED_CAST")
    fun needsIdAny(row: Any): Boolean = needsId(row as E)

    @Suppress("UNCHECKED_CAST")
    suspend fun writeAny(dao: SyncDao, row: Any): Long = write(dao, row as E)

    /** Removes (or trashes) the row with [key]; nothing when it isn't there. */
    suspend fun delete(database: PennyWiseDatabase, connection: PooledConnection, key: String) {
        val t = trash
        if (t != null) {
            database.t(key)
            return
        }
        val parts = if (spec.keyColumns.size == 1) listOf(key) else key.split(":", limit = spec.keyColumns.size)
        if (parts.size != spec.keyColumns.size) return
        val where = spec.keyColumns.joinToString(" AND ") { "`$it` = ?" }
        connection.usePrepared("DELETE FROM `${spec.sqlTable}` WHERE $where") { st ->
            parts.forEachIndexed { i, part -> st.bindText(i + 1, part) }
            st.step()
        }
    }

    private companion object {
        // SQLite's default bound-argument limit is 999.
        const val CHUNK = 500
    }
}

private fun List<String>.ids(): List<Long> = mapNotNull { it.toLongOrNull() }

/** Keys like `12:3` as (12, 3); [first] is always a number here. */
private fun List<String>.firstParts(): List<Long> = mapNotNull { it.substringBefore(':').toLongOrNull() }.distinct()

internal object SyncRowTypes {
    val ALL: List<SyncRowType<*>> = listOf(
        SyncRowType(spec("profiles"), ProfileEntity.serializer(), { it.id.toString() }, { profiles(it.ids()) }, { upsert(it) }),
        SyncRowType(spec("people"), PersonEntity.serializer(), { it.id.toString() }, { people(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("categories"), CategoryEntity.serializer(), { it.id.toString() }, { categories(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("tags"), TagEntity.serializer(), { it.id.toString() }, { tags(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("cards"), CardEntity.serializer(), { it.id.toString() }, { cards(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("account_balances"), AccountBalanceEntity.serializer(), { it.id.toString() }, { accountBalances(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("subscriptions"), SubscriptionEntity.serializer(), { it.id.toString() }, { subscriptions(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("loans"), LoanEntity.serializer(), { it.id.toString() }, { loans(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("transaction_groups"), TransactionGroupEntity.serializer(), { it.id.toString() },
            { transactionGroups(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("rules"), RuleEntity.serializer(), { it.id }, { rules(it) }, { upsert(it) }),
        SyncRowType(spec("budgets"), BudgetEntity.serializer(), { it.id.toString() }, { budgets(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("goals"), GoalEntity.serializer(), { it.id.toString() }, { goals(it.ids()) }, { upsert(it) },
            needsId = { it.id == 0L }),
        SyncRowType(spec("transactions"), TransactionEntity.serializer(), { it.id.toString() }, { transactions(it.ids()) },
            { upsert(it) }, isLive = { !it.isDeleted }, needsId = { it.id == 0L },
            trash = { key -> key.toLongOrNull()?.let { transactionDao().softDeleteTransaction(it) } }),
        SyncRowType(spec("transaction_splits"), TransactionSplitEntity.serializer(), { it.id.toString() },
            { transactionSplits(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("transaction_tag_cross_refs"), TransactionTagCrossRef.serializer(), { "${it.transactionId}:${it.tagId}" },
            { tagLinks(it.firstParts()) }, { upsert(it) }),
        SyncRowType(spec("rule_applications"), RuleApplicationEntity.serializer(), { it.id }, { ruleApplications(it) },
            { upsert(it) }),
        SyncRowType(spec("loan_shares"), LoanShareEntity.serializer(), { it.id.toString() }, { loanShares(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("goal_contributions"), GoalContributionEntity.serializer(), { it.id.toString() },
            { goalContributions(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("trip_exclusions"), TripExclusionEntity.serializer(), { "${it.groupId}:${it.transactionHash}" },
            { tripExclusions(it.firstParts()) }, { upsert(it) }),
        SyncRowType(spec("budget_categories"), BudgetCategoryEntity.serializer(), { it.id.toString() },
            { budgetCategories(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("budget_month_snapshots"), BudgetMonthSnapshotEntity.serializer(), { it.id.toString() },
            { budgetMonthSnapshots(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("budget_category_month_snapshots"), BudgetCategoryMonthSnapshotEntity.serializer(), { it.id.toString() },
            { budgetCategoryMonthSnapshots(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("merchant_mappings"), MerchantMappingEntity.serializer(), { it.merchantName }, { merchantMappings(it) },
            { upsert(it) }),
        SyncRowType(spec("merchant_aliases"), MerchantAliasEntity.serializer(), { it.merchantName }, { merchantAliases(it) },
            { upsert(it) }),
        SyncRowType(spec("unrecognized_sms"), UnrecognizedSmsEntity.serializer(), { it.id.toString() },
            { unrecognizedSms(it.ids()) }, { upsert(it) }, isLive = { !it.isDeleted }, needsId = { it.id == 0L },
            trash = { key -> key.toLongOrNull()?.let { unrecognizedSmsDao().softDeleteById(it) } }),
        SyncRowType(spec("exchange_rates"), ExchangeRateEntity.serializer(), { it.id.toString() }, { exchangeRates(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("recurring_transactions"), RecurringTransactionEntity.serializer(), { it.id.toString() },
            { recurringTransactions(it.ids()) }, { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("card_spend_goals"), CardSpendGoalEntity.serializer(), { it.id.toString() }, { cardSpendGoals(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("reward_hints"), RewardHintEntity.serializer(), { it.id.toString() }, { rewardHints(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("loan_events"), LoanEventEntity.serializer(), { it.id.toString() }, { loanEvents(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("refund_links"), RefundLinkEntity.serializer(), { it.id.toString() }, { refundLinks(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("people_groups"), PeopleGroupEntity.serializer(), { it.id.toString() }, { peopleGroups(it.ids()) },
            { upsert(it) }, needsId = { it.id == 0L }),
        SyncRowType(spec("people_group_members"), PeopleGroupMemberEntity.serializer(), { "${it.groupId}:${it.personId}" },
            { peopleGroupMembers(it.firstParts()) }, { upsert(it) }),
        SyncRowType(spec("people_group_bills"), PeopleGroupBillEntity.serializer(), { it.transactionId.toString() },
            { peopleGroupBills(it.ids()) }, { upsert(it) }),
        SyncRowType(spec("borrowed_bills"), BorrowedBillEntity.serializer(), { it.transactionId.toString() },
            { borrowedBills(it.ids()) }, { upsert(it) }),
    )

    private val byName = ALL.associateBy { it.name }

    fun of(name: String): SyncRowType<*>? = byName[name]

    /** Position in push / apply order: parents first. */
    fun order(name: String): Int = ALL.indexOfFirst { it.name == name }.let { if (it < 0) Int.MAX_VALUE else it }

    private fun spec(name: String) = requireNotNull(SyncTables.spec(name)) { "not synced: $name" }
}
