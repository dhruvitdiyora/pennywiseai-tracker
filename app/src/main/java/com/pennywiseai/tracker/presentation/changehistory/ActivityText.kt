package com.pennywiseai.tracker.presentation.changehistory

import android.content.res.Resources
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.CurrencyFormatter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.math.BigDecimal
import java.text.NumberFormat

/** The dot beside an entry: what kind of change it was. */
internal enum class EntryDot { ADD, CHANGE, DELETE, BULK }

/** How an entry reads. */
internal data class EntryText(
    /** What happened: "Category: Food → Travel", "Moved to trash". */
    val title: String,
    /** What it happened to: the merchant, or "Category · Food". Empty for a summary or a plain line. */
    val subject: String,
    /** The amount with its currency (masked while amounts are hidden), for a transaction's entry. */
    val amount: String?,
    /** What else moved. */
    val note: String?,
    /** A phone's name, "Website" or "Import". */
    val by: String,
    val dot: EntryDot,
)

/**
 * The website's words for its change history (pennywise-web-app/src/components/activity-text.ts),
 * on the phone. What it doesn't know (a new kind, table or field) reads as a plain line, never a
 * crash. SMS text never shows: a field about the SMS only says it changed. Amounts always carry
 * their currency and are masked while the person hides amounts.
 */
internal class ActivityText(private val res: Resources) {

    fun entry(e: ActivityEntry): EntryText {
        val info = e.info ?: JsonObject(emptyMap())
        val tx = e.tbl == TRANSACTIONS
        val by = e.deviceName?.takeIf { it.isNotBlank() } ?: when {
            e.action == "imported" -> res.getString(R.string.history_by_import)
            e.deviceId != null -> res.getString(R.string.history_by_phone)
            else -> res.getString(R.string.history_by_website)
        }
        val amount = if (tx) money(info["amount"], info["currency"]) else null
        val plain = info.bool("plain") == true
        val label = e.label?.takeIf { it.isNotBlank() }
        val subject = when {
            e.kind == "bulk" || plain -> ""
            tx -> label ?: res.getString(R.string.history_subject_transaction)
            label != null -> res.getString(R.string.history_subject, tableLabel(e.tbl), label)
            else -> tableLabel(e.tbl)
        }
        var note: String? = null
        var title = when (e.action) {
            "added" -> when {
                tx && e.fromSms -> res.getString(R.string.history_added_sms)
                e.tbl == "account_balances" -> res.getString(R.string.history_account_added)
                else -> res.getString(R.string.history_added)
            }
            "trashed" -> res.getString(R.string.history_trashed)
            "restored" -> res.getString(R.string.history_restored)
            "deleted" -> res.getString(R.string.history_deleted)
            "synced" -> {
                val rows = info.int("rows")
                note = info.int("transactions").takeIf { it > 0 }?.let { plural(R.plurals.history_among, it) }
                plural(if (info.bool("first") == true) R.plurals.history_first_sync else R.plurals.history_synced, rows)
            }
            "imported" -> {
                note = res.getString(R.string.history_import_note)
                info.int("transactions").takeIf { it > 0 }?.let { plural(R.plurals.history_imported, it) }
                    ?: res.getString(R.string.history_account_started)
            }
            else -> {
                val loan = if (e.tbl == "loans" && !plain) loanTitle(info) else null
                when {
                    plain -> plainTitle(e.tbl)
                    loan != null -> {
                        note = loan.second
                        loan.first
                    }
                    else -> (changeLines(info) + linkLines(info)).joinToString("; ").ifEmpty { res.getString(R.string.history_changed) }
                }
            }
        }
        // What followed; a bare count of rows means nothing to a person, so it's said only for a rename.
        val also = (info["also"] as? JsonArray).orEmpty().mapNotNull { k -> ALSO[(k as? JsonPrimitive)?.content]?.let(res::getString) }
        val followers = info.int("followers")
        if (also.isNotEmpty() && e.kind != "bulk") {
            note = also.joinToString(" · ")
        } else if (followers > 0 && e.tbl == "categories" && e.kind != "bulk") {
            note = plural(R.plurals.history_followers, followers)
        }
        if (e.undoOf != null) title = res.getString(R.string.history_undo_prefix, title)
        val dot = when (e.kind) {
            "add" -> EntryDot.ADD
            "change" -> EntryDot.CHANGE
            "delete" -> EntryDot.DELETE
            else -> EntryDot.BULK
        }
        return EntryText(title, subject, amount, note, by, dot)
    }

    /** What the Undo (or Redo) dialog says will happen. */
    fun undoText(e: ActivityEntry, redo: Boolean): String {
        val info = e.info ?: JsonObject(emptyMap())
        val tx = e.tbl == TRANSACTIONS
        val label = e.label?.takeIf { it.isNotBlank() }
        // Only moving a transaction in or out of the trash moves a balance; a field change moves nothing else.
        val moves = tx && e.action in setOf("added", "restored", "trashed")
        val back = if (moves) " " + res.getString(R.string.history_undo_moves) else ""
        val loan = label?.let { res.getString(R.string.history_loan_with, it) } ?: res.getString(R.string.history_loan_plain)
        if (redo) {
            return (if (e.tbl == "loans") res.getString(R.string.history_redo_loan, loan) else res.getString(R.string.history_redo_plain)) + back
        }
        if (e.tbl == "loans") return res.getString(R.string.history_undo_loan, loan) + back
        val quoted = label?.let { res.getString(R.string.history_name_quoted, it) }
        return when (e.action) {
            "added", "restored" -> res.getString(R.string.history_undo_to_trash, quoted ?: res.getString(R.string.history_name_it_start)) + back
            "trashed" -> res.getString(R.string.history_undo_from_trash, quoted ?: res.getString(R.string.history_name_it_start)) + back
            else -> {
                val keys = (info["fields"] as? JsonObject)?.keys.orEmpty()
                val fields = keys.map { fieldLabel(it).lowercase() }
                val list = fields.joinToString(", ")
                val what = if (e.tbl == "categories" && "name" in keys) res.getString(R.string.history_undo_category_names, list) else list
                val name = quoted ?: res.getString(R.string.history_name_it)
                res.getString(if (fields.size == 1) R.string.history_undo_fields_one else R.string.history_undo_fields_many, what, name) + back
            }
        }
    }

    // ── pieces ──

    fun tableLabel(tbl: String): String = TABLES[tbl]?.let(res::getString) ?: words(tbl.replace('_', ' '))

    fun fieldLabel(key: String): String = FIELDS[key]?.let(res::getString)
        ?: words(key.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").lowercase())

    private fun plainTitle(tbl: String): String = PLAIN[tbl]?.let(res::getString)
        ?: if (tbl in LINK_TABLES) res.getString(R.string.history_link_table_changed) else res.getString(R.string.history_table_changed, tableLabel(tbl))

    /** "Category: Food → Travel" for each changed field. */
    private fun changeLines(info: JsonObject): List<String> {
        val fields = info["fields"] as? JsonObject ?: return emptyList()
        return fields.entries.map { (key, pair) ->
            CHANGED_ONLY[key]?.let(res::getString) ?: if (SMS.containsMatchIn(key)) {
                // Never the SMS text itself.
                res.getString(R.string.history_table_changed, fieldLabel(key))
            } else {
                val values = pair as? JsonArray
                res.getString(
                    R.string.history_change_line,
                    fieldLabel(key),
                    valueText(key, values?.getOrNull(0), info["currency"]),
                    valueText(key, values?.getOrNull(1), info["currency"]),
                )
            }
        }
    }

    /** A transaction's links, one phrase each. */
    private fun linkLines(info: JsonObject): List<String> {
        val l = info["links"] as? JsonObject ?: return emptyList()
        val out = mutableListOf<String>()
        val currency = info["currency"]
        l.number("splits")?.let { out += if (it > 0) plural(R.plurals.history_link_splits, it) else res.getString(R.string.history_link_splits_removed) }
        val added = (l["tagsAdded"] as? JsonArray).orEmpty().map { "+" + it.text() }
        val removed = (l["tagsRemoved"] as? JsonArray).orEmpty().map { "−" + it.text() }
        if (added.isNotEmpty() || removed.isNotEmpty()) out += res.getString(R.string.history_link_tags, (added + removed).joinToString(" "))
        l.number("people")?.let { out += if (it > 0) plural(R.plurals.history_link_people, it) else res.getString(R.string.history_link_people_removed) }
        (l["moneyBack"] as? JsonArray)?.let { moneyBack ->
            for (linked in listOf(true, false)) {
                val amounts = moneyBack.mapNotNull { it as? JsonObject }.filter { it.bool("linked") == linked }.map { money(it["amount"], currency) }
                if (amounts.isEmpty()) continue
                out += if (amounts.all { it != null }) {
                    res.getString(
                        if (linked) R.string.history_link_money_back_linked_amounts else R.string.history_link_money_back_unlinked_amounts,
                        amounts.joinToString(", "),
                    )
                } else {
                    res.getString(if (linked) R.string.history_link_money_back_linked else R.string.history_link_money_back_unlinked)
                }
            }
        }
        (l["goals"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.forEach { g ->
            val name = g.string("name")
            val amount = money(g["amount"], g["currency"])
            out += when {
                g.bool("removed") == true && name != null -> res.getString(R.string.history_link_goal_removed, name)
                g.bool("removed") == true -> res.getString(R.string.history_link_goal_removed_any)
                name != null && amount != null -> res.getString(R.string.history_link_goal_amount, name, amount)
                name != null -> res.getString(R.string.history_link_goal, name)
                amount != null -> res.getString(R.string.history_link_goal_any_amount, amount)
                else -> res.getString(R.string.history_link_goal_any)
            }
        }
        (l["group"] as? JsonObject)?.let { group ->
            val name = group.string("name")
            out += when {
                group.bool("removed") == true -> res.getString(R.string.history_link_group_removed)
                name != null -> res.getString(R.string.history_link_group, name)
                else -> res.getString(R.string.history_link_group_any)
            }
        }
        (l["paidBy"] as? JsonObject)?.let { paid ->
            val amount = money(paid["amount"], currency)
            out += when {
                paid.bool("removed") == true -> res.getString(R.string.history_link_paid_removed)
                amount != null -> res.getString(R.string.history_link_paid_amount, amount)
                else -> res.getString(R.string.history_link_paid)
            }
        }
        (l["trip"] as? JsonObject)?.let { trip ->
            val name = trip.string("name")
            val left = trip.bool("left") == true
            out += when {
                left && name != null -> res.getString(R.string.history_link_trip_left, name)
                left -> res.getString(R.string.history_link_trip_left_any)
                name != null -> res.getString(R.string.history_link_trip_back, name)
                else -> res.getString(R.string.history_link_trip_back_any)
            }
        }
        return out
    }

    /** A loan's settle or reopen, as a person says it (title and note); null for any other loan change. */
    private fun loanTitle(info: JsonObject): Pair<String, String?>? {
        val fields = info["fields"] as? JsonObject ?: return null
        val status = fields["status"] as? JsonArray ?: return null
        val before = status.getOrNull(0)?.text()
        val after = status.getOrNull(1)?.text()
        val left = fields["remainingAmount"] as? JsonArray
        val currency = info["currency"]
        if (after == "SETTLED" && before != "SETTLED") {
            // Paid off: the repayment cleared it, nothing was forgiven, so no "still owed".
            if (info.bool("byRepayment") == true) return res.getString(R.string.history_paid_off) to null
            val owedValue = left?.getOrNull(0)
            val owed = money(owedValue, currency)
            val note = owed?.takeIf { amountOf(owedValue)?.signum() != 0 }?.let { res.getString(R.string.history_still_owed, it) }
            return res.getString(R.string.history_settled) to note
        }
        if (before == "SETTLED" && after != "SETTLED") {
            val owed = money(left?.getOrNull(1), currency)
            return res.getString(R.string.history_opened_again) to owed?.let { res.getString(R.string.history_owed, it) }
        }
        return null
    }

    /** One value of a field, as a person reads it. */
    private fun valueText(field: String, v: JsonElement?, currency: JsonElement?): String {
        if (v == null || v is JsonNull || (v is JsonPrimitive && v.isString && v.content.isEmpty())) return res.getString(R.string.history_value_none)
        if (MONEYISH.containsMatchIn(field) && amountOf(v) != null) {
            return money(v, currency) ?: if (AmountPrivacy.hidden) AmountPrivacy.MASK else res.getString(R.string.history_value_other_amount)
        }
        if (v !is JsonPrimitive) return res.getString(R.string.history_value_changed)
        val flag = if (v.isString) null else v.booleanOrNull
        if (field == "isIncome") {
            val income = flag ?: (v.content == "true" || v.content == "1")
            return res.getString(if (income) R.string.history_value_income else R.string.history_value_expense)
        }
        if (flag != null) return res.getString(if (flag) R.string.history_value_on else R.string.history_value_off)
        if (field == "dateTime" || field == "settledAt") return v.content.replace('T', ' ').take(16)
        val t = v.content
        return if (t.length > 40) t.take(39) + "…" else t
    }

    /** An amount in its currency, or the mask. Never without its currency: null when the currency isn't known. */
    private fun money(amount: JsonElement?, currency: JsonElement?): String? {
        val value = amountOf(amount) ?: return null
        val code = (currency as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { CurrencyFormatter.formatCurrency(value, code) }
            .getOrElse { if (AmountPrivacy.hidden) AmountPrivacy.MASK else "${value.toPlainString()} $code" }
    }

    private fun amountOf(v: JsonElement?): BigDecimal? {
        val p = v as? JsonPrimitive ?: return null
        if (p is JsonNull || (!p.isString && p.booleanOrNull != null)) return null
        return p.content.takeIf { AMOUNT.matches(it) }?.toBigDecimalOrNull()
    }

    private fun plural(id: Int, n: Int): String = res.getQuantityString(id, n, NumberFormat.getIntegerInstance().format(n))

    private fun words(text: String): String = text.replaceFirstChar { it.uppercaseChar() }

    private fun JsonElement.text(): String = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content ?: ""

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

    private fun JsonObject.number(key: String): Int? = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toDoubleOrNull()?.toInt()

    private fun JsonObject.int(key: String): Int = number(key) ?: 0

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    companion object {
        const val TRANSACTIONS = "transactions"

        private val AMOUNT = Regex("""^-?\d+(\.\d+)?$""")

        /** Money and the like stay masked while amounts are hidden. */
        private val MONEYISH = Regex("amount|balance|limit|threshold|total|contribution|price", RegexOption.IGNORE_CASE)
        private val SMS = Regex("sms", RegexOption.IGNORE_CASE)

        private val LINK_TABLES = setOf(
            "transaction_splits", "transaction_tag_cross_refs", "loan_shares", "refund_links", "people_group_bills", "borrowed_bills", "trip_exclusions",
        )

        private val ALSO = mapOf(
            "balance" to R.string.history_also_balance,
            "moneyBack" to R.string.history_also_money_back,
            "loan" to R.string.history_also_loan,
        )

        private val CHANGED_ONLY = mapOf(
            "color" to R.string.history_colour_changed,
            "colorHex" to R.string.history_colour_changed,
            "accountIcon" to R.string.history_icon_changed,
            "avatar" to R.string.history_picture_changed,
        )

        private val PLAIN = mapOf(
            "preferences" to R.string.history_plain_preferences,
            "budget_categories" to R.string.history_plain_budget_categories,
            "people_group_members" to R.string.history_plain_people_group_members,
            "loan_events" to R.string.history_plain_loan_events,
            "card_spend_goals" to R.string.history_plain_card_spend_goals,
            "goal_contributions" to R.string.history_plain_goal_contributions,
        )

        private val TABLES = mapOf(
            "transactions" to R.string.history_table_transactions,
            "categories" to R.string.history_table_categories,
            "loans" to R.string.history_table_loans,
            "people" to R.string.history_table_people,
            "budgets" to R.string.history_table_budgets,
            "goals" to R.string.history_table_goals,
            "subscriptions" to R.string.history_table_subscriptions,
            "tags" to R.string.history_table_tags,
            "rules" to R.string.history_table_rules,
            "recurring_transactions" to R.string.history_table_recurring_transactions,
            "people_groups" to R.string.history_table_people_groups,
            "cards" to R.string.history_table_cards,
            "account_balances" to R.string.history_table_account_balances,
            "merchant_mappings" to R.string.history_table_merchant_mappings,
            "merchant_aliases" to R.string.history_table_merchant_aliases,
            "transaction_groups" to R.string.history_table_transaction_groups,
            "profiles" to R.string.history_table_profiles,
            "exchange_rates" to R.string.history_table_exchange_rates,
        )

        private val FIELDS = mapOf(
            "category" to R.string.history_field_category,
            "description" to R.string.history_field_description,
            "excludedFromAnalytics" to R.string.history_field_excludedFromAnalytics,
            "merchantName" to R.string.history_field_merchantName,
            "amount" to R.string.history_field_amount,
            "transactionType" to R.string.history_field_transactionType,
            "dateTime" to R.string.history_field_dateTime,
            "currency" to R.string.history_field_currency,
            "accountNumber" to R.string.history_field_accountNumber,
            "bankName" to R.string.history_field_bankName,
            "name" to R.string.history_field_name,
            "color" to R.string.history_field_color,
            "isIncome" to R.string.history_field_isIncome,
            "status" to R.string.history_field_status,
            "remainingAmount" to R.string.history_field_remainingAmount,
            "settledAt" to R.string.history_field_settledAt,
            "budgetCategory" to R.string.history_field_budgetCategory,
            "profileId" to R.string.history_field_profileId,
            "isRecurring" to R.string.history_field_isRecurring,
            "loanId" to R.string.history_field_loanId,
            "groupId" to R.string.history_field_groupId,
            "reference" to R.string.history_field_reference,
            "personName" to R.string.history_field_personName,
            "note" to R.string.history_field_note,
            "balance" to R.string.history_field_balance,
            "openingBalance" to R.string.history_field_openingBalance,
            "alias" to R.string.history_field_alias,
            "isHidden" to R.string.history_field_isHidden,
            "isArchived" to R.string.history_field_isArchived,
            "accountGroup" to R.string.history_field_accountGroup,
            "includeInNetWorth" to R.string.history_field_includeInNetWorth,
            "creditLimit" to R.string.history_field_creditLimit,
            "statementDay" to R.string.history_field_statementDay,
            "cardDueDay" to R.string.history_field_cardDueDay,
            "cardBillAmount" to R.string.history_field_cardBillAmount,
            "lowBalanceThreshold" to R.string.history_field_lowBalanceThreshold,
            "accountNote" to R.string.history_field_accountNote,
            "accountType" to R.string.history_field_accountType,
            "isCustomRate" to R.string.history_field_isCustomRate,
            "rate" to R.string.history_field_rate,
        )
    }
}
