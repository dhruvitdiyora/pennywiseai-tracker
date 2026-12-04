package com.pennywiseai.tracker.data.repository

import com.pennywiseai.shared.data.bootstrap.DefaultCategoryData
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.CategoryDao
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.builtinKey
import com.pennywiseai.tracker.data.database.entity.hierarchical
import com.pennywiseai.tracker.data.database.withTransaction
import com.pennywiseai.tracker.data.mapper.BuiltinCategoryNames
import com.pennywiseai.tracker.domain.repository.RuleRepository
import com.pennywiseai.tracker.data.database.entity.RuleEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao,
    private val database: PennyWiseDatabase,
    private val ruleRepository: RuleRepository
) {
    fun getAllCategories(): Flow<List<CategoryEntity>> {
        return categoryDao.getAllCategories().map { it.hierarchical() }
    }

    fun getExpenseCategories(): Flow<List<CategoryEntity>> {
        return categoryDao.getExpenseCategories().map { it.hierarchical() }
    }

    // Visible-only variants for pickers — hidden categories are excluded (#736).
    fun getVisibleCategories(): Flow<List<CategoryEntity>> {
        return categoryDao.getVisibleCategories().map { it.hierarchical() }
    }

    fun getVisibleExpenseCategories(): Flow<List<CategoryEntity>> {
        return categoryDao.getVisibleExpenseCategories().map { it.hierarchical() }
    }

    fun getVisibleIncomeCategories(): Flow<List<CategoryEntity>> {
        return categoryDao.getVisibleIncomeCategories().map { it.hierarchical() }
    }

    /**
     * Flips a category's hidden flag and returns the row as it now stands.
     * See [CategoryDao.toggleCategoryHidden] for why this isn't a read,
     * flip and write from the caller.
     */
    suspend fun toggleCategoryHidden(categoryId: Long): CategoryEntity? =
        categoryDao.toggleCategoryHiddenCascading(categoryId)

    suspend fun getCategoryByName(categoryName: String): CategoryEntity? {
        return categoryDao.getCategoryByName(categoryName)
    }

    suspend fun createCategory(
        name: String,
        color: String,
        isIncome: Boolean = false,
        icon: String? = null,
        parentId: Long? = null
    ): Long {
        val category = CategoryEntity(
            name = name,
            color = color,
            icon = icon,
            parentId = parentId,
            isSystem = false,
            isIncome = isIncome,
            displayOrder = 999
        )
        return categoryDao.insertCategory(category)
    }

    /**
     * Saves an edited category. When its name changed, every transaction,
     * split, budget, merchant mapping, recurring entry, subscription and rule
     * that stored [previousName] moves to the new name in the same transaction,
     * so nothing is left pointing at a name that no longer exists.
     */
    suspend fun updateCategory(category: CategoryEntity, previousName: String = category.name) {
        // The built-in name mirror switches inside the transaction, before commit, so
        // nothing classified after this rename can still get the old name (#823); a
        // row saved under the new name before commit waits on the write lock and
        // finds it once the rename lands. If the rename fails, the mirror is rebuilt
        // from what is actually committed — not from a snapshot, which an overlapping
        // save that did commit would make stale.
        try {
            database.withTransaction {
                categoryDao.updateCategory(category.copy(updatedAt = LocalDateTime.now()))
                if (previousName != category.name) {
                    categoryDao.renameReferences(previousName, category.name)
                    ruleRepository.renameCategory(previousName, category.name)
                    BuiltinCategoryNames.update(categoryDao.getAllCategoriesList())
                }
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) { BuiltinCategoryNames.update(categoryDao.getAllCategoriesList()) }
            throw e
        }
    }

    suspend fun deleteCategory(categoryId: Long): Boolean {
        // Legacy callers do not have a replacement-selection UI. Keeping this
        // overload safe means it can only delete an unreferenced custom row.
        return deleteOrReassignCategory(categoryId, null) is CategoryDeletionResult.Deleted
    }

    /** Returns all in-scope references before the confirmation UI is shown. */
    suspend fun getCategoryDeletionImpact(categoryId: Long): CategoryDeletionImpact? {
        val category = categoryDao.getCategoryById(categoryId) ?: return null
        return inspectCategory(category).impact
    }

    /**
     * Deletes a custom category, optionally retargeting all references to an
     * explicitly selected category of the same income/expense kind.
     */
    suspend fun deleteOrReassignCategory(
        categoryId: Long,
        targetCategoryId: Long?
    ): CategoryDeletionResult = database.withTransaction {
        deleteOrReassignCategoryInTransaction(categoryId, targetCategoryId)
    }

    /** Runs only while [deleteOrReassignCategory] holds the Room transaction. */
    private suspend fun deleteOrReassignCategoryInTransaction(
        categoryId: Long,
        targetCategoryId: Long?
    ): CategoryDeletionResult {
        val source = categoryDao.getCategoryById(categoryId)
            ?: return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.NOT_FOUND)
        if (source.isSystem) {
            return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.SYSTEM_CATEGORY)
        }
        if (targetCategoryId == categoryId) {
            return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.SAME_TARGET)
        }

        val inspection = inspectCategory(source)
        val impact = inspection.impact
        if (inspection.unreadableRuleCount > 0) {
            return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.UNREADABLE_RULES, impact)
        }

        val target = targetCategoryId?.let { categoryDao.getCategoryById(it) }
        if (targetCategoryId != null && target == null) {
            return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.TARGET_NOT_FOUND, impact)
        }
        if (target != null && target.isIncome != source.isIncome) {
            return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.TYPE_MISMATCH, impact)
        }

        if (target == null && impact.hasReferences) {
            return CategoryDeletionResult.TargetRequired(impact)
        }

        val conflictingBudgets = if (target != null) {
            categoryDao.getActiveBudgetConflicts(source.name, target.name)
        } else {
            emptyList()
        }
        if (target != null && conflictingBudgets.isNotEmpty()) {
            return CategoryDeletionResult.TargetBudgetConflict(
                impact = impact,
                targetCategoryId = target.id,
                conflictingBudgetIds = conflictingBudgets,
                conflictingBudgetNames = categoryDao.getActiveBudgetConflictNames(source.name, target.name)
            )
        }

        val updatedRules = if (target != null) {
            inspection.rules.mapNotNull { rewriteRule(it, source.name, target.name) }
        } else {
            emptyList()
        }
        val applied = categoryDao.applyCategoryDeletion(
            categoryId = source.id,
            sourceCategoryName = source.name,
            targetCategoryName = target?.name,
            updatedRules = updatedRules,
            updatedAt = LocalDateTime.now()
        )
        if (applied) return CategoryDeletionResult.Deleted(impact)

        // The transaction rechecks the budget conflict and source row. Return
        // a useful conflict if another writer added the target bucket while
        // the confirmation dialog was open.
        val retryConflicts = if (target != null) {
            categoryDao.getActiveBudgetConflicts(source.name, target.name)
        } else {
            emptyList()
        }
        if (target != null && retryConflicts.isNotEmpty()) {
            return CategoryDeletionResult.TargetBudgetConflict(
                impact = impact,
                targetCategoryId = target.id,
                conflictingBudgetIds = retryConflicts,
                conflictingBudgetNames = categoryDao.getActiveBudgetConflictNames(source.name, target.name)
            )
        }
        return CategoryDeletionResult.Rejected(CategoryDeletionResult.RejectionReason.CHANGED_CONCURRENTLY, impact)
    }

    /** Convenience overload for callers that already use the old method name. */
    suspend fun deleteCategory(
        categoryId: Long,
        targetCategoryId: Long?
    ): CategoryDeletionResult = deleteOrReassignCategory(categoryId, targetCategoryId)

    private data class CategoryInspection(
        val impact: CategoryDeletionImpact,
        val rules: List<RuleEntity>,
        val unreadableRuleCount: Int
    )

    private suspend fun inspectCategory(category: CategoryEntity): CategoryInspection {
        val rules = categoryDao.getAllRulesForCategoryDeletion()
        var conditionReferences = 0
        var actionReferences = 0
        var unreadableRules = 0
        for (rule in rules) {
            val conditions = inspectRuleJson(rule.conditions, category.name)
            val actions = inspectRuleJson(rule.actions, category.name)
            if (conditions.invalid || actions.invalid) unreadableRules++
            conditionReferences += conditions.references
            actionReferences += actions.references
        }

        val impact = CategoryDeletionImpact(
            categoryId = category.id,
            categoryName = category.name,
            isIncome = category.isIncome,
            transactionCount = categoryDao.countTransactionsForCategory(category.name),
            transactionSplitCount = categoryDao.countTransactionSplitsForCategory(category.name),
            subscriptionCount = categoryDao.countSubscriptionsForCategory(category.name),
            recurringTransactionCount = categoryDao.countRecurringTransactionsForCategory(category.name),
            merchantMappingCount = categoryDao.countMerchantMappingsForCategory(category.name),
            ruleConditionCount = conditionReferences,
            ruleActionCount = actionReferences,
            activeBudgetCategoryCount = categoryDao.countActiveBudgetCategoriesForCategory(category.name),
            activeBudgetIds = categoryDao.getActiveBudgetIdsForCategory(category.name),
            unreadableRuleCount = unreadableRules
        )
        return CategoryInspection(impact, rules, unreadableRules)
    }

    private data class RuleJsonInspection(
        val references: Int = 0,
        val invalid: Boolean = false
    )

    private data class RuleJsonRewrite(
        val json: String,
        val references: Int
    )

    private fun inspectRuleJson(raw: String, sourceCategoryName: String): RuleJsonInspection {
        // A rule we can't read only blocks deletion when it might mention this
        // category; otherwise one bad row would block every category delete.
        val invalid = if (mayMentionCategory(raw, sourceCategoryName)) {
            RuleJsonInspection(invalid = true)
        } else {
            RuleJsonInspection()
        }
        val parsed = runCatching { ruleJson.parseToJsonElement(raw) }.getOrNull()
            ?: return invalid
        val array = parsed as? JsonArray ?: return invalid
        var references = 0
        for (element in array) {
            val objectElement = element as? JsonObject ?: return invalid
            val field = objectElement["field"].asStringOrNull()
            if (!field.equals(CATEGORY_FIELD, ignoreCase = true)) continue
            val value = objectElement["value"].asStringOrNull()
                ?: return invalid
            val operator = objectElement["operator"].asStringOrNull()
            references += countCategoryValueReferences(value, sourceCategoryName, operator)
        }
        return RuleJsonInspection(references = references)
    }

    private fun mayMentionCategory(raw: String, sourceCategoryName: String): Boolean {
        val escaped = ruleJson.encodeToString(sourceCategoryName).removeSurrounding("\"")
        return raw.contains(sourceCategoryName, ignoreCase = true) ||
            raw.contains(escaped, ignoreCase = true)
    }

    private fun rewriteRule(
        rule: RuleEntity,
        sourceCategoryName: String,
        targetCategoryName: String
    ): RuleEntity? {
        val conditions = rewriteRuleJson(rule.conditions, sourceCategoryName, targetCategoryName)
            ?: return null
        val actions = rewriteRuleJson(rule.actions, sourceCategoryName, targetCategoryName)
            ?: return null
        if (conditions.references == 0 && actions.references == 0) return null
        return rule.copy(
            conditions = conditions.json,
            actions = actions.json,
            updatedAt = LocalDateTime.now()
        )
    }

    private fun rewriteRuleJson(
        raw: String,
        sourceCategoryName: String,
        targetCategoryName: String
    ): RuleJsonRewrite? {
        val parsed = runCatching { ruleJson.parseToJsonElement(raw) }.getOrNull() ?: return null
        val array = parsed as? JsonArray ?: return null
        var references = 0
        val rewritten = mutableListOf<JsonElement>()
        for (element in array) {
            val objectElement = element as? JsonObject ?: return null
            val field = objectElement["field"].asStringOrNull()
            if (!field.equals(CATEGORY_FIELD, ignoreCase = true)) {
                rewritten += element
                continue
            }
            val value = objectElement["value"].asStringOrNull() ?: return null
            val operator = objectElement["operator"].asStringOrNull()
            val replacement = replaceCategoryValue(value, sourceCategoryName, targetCategoryName, operator)
            references += replacement.references
            rewritten += if (replacement.value == value) {
                element
            } else {
                JsonObject(objectElement + ("value" to JsonPrimitive(replacement.value)))
            }
        }
        return RuleJsonRewrite(ruleJson.encodeToString(JsonArray(rewritten)), references)
    }

    private data class CategoryValueReplacement(val value: String, val references: Int)

    private fun replaceCategoryValue(
        value: String,
        sourceCategoryName: String,
        targetCategoryName: String,
        operator: String?
    ): CategoryValueReplacement {
        if (operator.equals("IN", ignoreCase = true) || operator.equals("NOT_IN", ignoreCase = true)) {
            var references = 0
            val replaced = value.split(",").joinToString(",") { token ->
                val trimmed = token.trim()
                if (!trimmed.equals(sourceCategoryName, ignoreCase = true)) return@joinToString token
                references++
                val prefixLength = token.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                val suffixStart = token.indexOfLast { !it.isWhitespace() }.let { if (it < 0) token.length else it + 1 }
                token.substring(0, prefixLength) + targetCategoryName + token.substring(suffixStart)
            }
            return CategoryValueReplacement(replaced, references)
        }
        return if (value.equals(sourceCategoryName, ignoreCase = true)) {
            CategoryValueReplacement(targetCategoryName, 1)
        } else {
            CategoryValueReplacement(value, 0)
        }
    }

    private fun countCategoryValueReferences(value: String, sourceCategoryName: String, operator: String?): Int =
        if (operator.equals("IN", ignoreCase = true) || operator.equals("NOT_IN", ignoreCase = true)) {
            value.split(",").count { it.trim().equals(sourceCategoryName, ignoreCase = true) }
        } else {
            if (value.equals(sourceCategoryName, ignoreCase = true)) 1 else 0
        }

    private fun JsonElement?.asStringOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull

    private companion object {
        const val CATEGORY_FIELD = "CATEGORY"
        val ruleJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            // Preserve the compact rule shape already emitted by RuleEngine;
            // rewriting a category must not add unrelated default keys.
            encodeDefaults = false
        }
    }

    suspend fun categoryExists(categoryName: String): Boolean {
        return categoryDao.categoryExists(categoryName)
    }

    /**
     * Makes [name] a category a transaction of this type can be filed under, from a
     * picker's "Add category": creates it, or brings back a hidden one of that name
     * (with its sub-categories / parent, like Settings, #374). Refuses a name taken
     * by the other type, which the picker would filter out, or by a category under
     * another parent, which would drop the parent the user picked.
     */
    suspend fun addForPick(name: String, color: String, isIncome: Boolean, icon: String?, parentId: Long?): AddForPick =
        // One transaction: the startup built-in sync can't add this name (as the other
        // type) between the check and the insert, which the unique name would then ignore.
        database.withTransaction {
            val existing = categoryDao.getCategoryByName(name)
            when {
                existing == null -> createCategory(name, color, isIncome, icon, parentId)
                existing.isIncome != isIncome -> return@withTransaction AddForPick.OtherType(existing.isIncome)
                parentId != null && existing.parentId != parentId -> return@withTransaction AddForPick.OtherParent
                // Shown, not toggled: a second tap on Save must not hide it again.
                existing.isHidden -> {
                    categoryDao.setCategoryHidden(existing.id, false)
                    categoryDao.setChildrenHidden(existing.id, false)
                    existing.parentId?.let { categoryDao.setCategoryHidden(it, false) }
                }
            }
            AddForPick.Ready
        }

    /**
     * Adds the built-ins this install was seeded without (Charity, Rent, …) and
     * moves every built-in into the seed order, so they sit with their kind and
     * Others stays last. A built-in can't be deleted, so one missing was never
     * added. Runs at each start; a no-op once nothing is missing.
     */
    suspend fun addMissingBuiltins() {
        database.withTransaction {
            val sync = builtinSync(categoryDao.getAllCategoriesList())
            if (sync.added.isEmpty()) return@withTransaction
            categoryDao.insertCategories(sync.added)
            sync.reordered.forEach { categoryDao.updateCategory(it) }
        }
    }
}

/** What a picker's "Add category" came to ([CategoryRepository.addForPick]). */
sealed interface AddForPick {
    /** The name is now a visible category of the transaction's type. */
    data object Ready : AddForPick
    /** Taken by a category of the other type; [isIncome] is that one's. */
    data class OtherType(val isIncome: Boolean) : AddForPick
    /** Taken by a category under another parent. */
    data object OtherParent : AddForPick
}

/** Built-ins to insert, and existing built-in rows with their new display order. */
internal data class BuiltinSync(val added: List<CategoryEntity>, val reordered: List<CategoryEntity>)

/**
 * The seeds [existing] lacks — neither a built-in by that key (maybe renamed) nor
 * a category of that name in any case ("rent"), which stays the user's — and, when any are added,
 * the system rows whose order differs from the seed order. User categories keep
 * theirs (999, after the built-ins).
 */
internal fun builtinSync(existing: List<CategoryEntity>): BuiltinSync {
    val keys = existing.mapNotNullTo(HashSet()) { it.builtinKey }
    val names = existing.mapTo(HashSet()) { it.name.lowercase() }
    val order = DefaultCategoryData.ALL.withIndex().associate { (i, seed) -> seed.name to i + 1 }
    val added = DefaultCategoryData.ALL
        .filter { it.name !in keys && it.name.lowercase() !in names }
        .map {
            CategoryEntity(
                name = it.name,
                color = it.colorHex,
                isSystem = true,
                systemName = it.name,
                isIncome = it.isIncome,
                displayOrder = order.getValue(it.name)
            )
        }
    if (added.isEmpty()) return BuiltinSync(emptyList(), emptyList())
    val reordered = existing.mapNotNull { row ->
        val wanted = row.builtinKey?.takeIf { row.isSystem }?.let(order::get)
        if (wanted == null || wanted == row.displayOrder) null else row.copy(displayOrder = wanted)
    }
    return BuiltinSync(added, reordered)
}
