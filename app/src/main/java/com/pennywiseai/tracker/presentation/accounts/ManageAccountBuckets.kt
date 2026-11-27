package com.pennywiseai.tracker.presentation.accounts

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity

/**
 * How Manage Accounts sorts its accounts, apart from the type sections:
 * - [ignored]: SMS no longer tracked (IgnoredAccountsStore), in their own block as before;
 * - [archived]: closed accounts, restorable;
 * - [hidden]: out of lists and pickers, restorable;
 * - [groups]: the rest with a user-named group, one section per group;
 * - [ungrouped]: the rest, shown in today's type sections.
 * Each account is in exactly one of them, in that order of precedence.
 */
internal data class ManageAccountBuckets(
    val ignored: List<AccountBalanceEntity> = emptyList(),
    val archived: List<AccountBalanceEntity> = emptyList(),
    val hidden: List<AccountBalanceEntity> = emptyList(),
    /** Group name (as first written) to its accounts, names in alphabetical order. */
    val groups: List<Pair<String, List<AccountBalanceEntity>>> = emptyList(),
    val ungrouped: List<AccountBalanceEntity> = emptyList(),
)

internal fun manageAccountBuckets(
    accounts: List<AccountBalanceEntity>,
    isIgnored: (AccountBalanceEntity) -> Boolean,
): ManageAccountBuckets {
    val (ignored, tracked) = accounts.partition(isIgnored)
    val (archived, open) = tracked.partition { it.isArchived }
    val (hidden, listed) = open.partition { it.isHidden }
    val (grouped, ungrouped) = listed.partition { it.groupName != null }
    // "Savings" and "savings " are one group, shown as first written.
    val groups = grouped
        .groupBy { it.groupName!!.lowercase() }
        .values
        .map { members -> members.first().groupName!! to members }
        .sortedBy { (name, _) -> name.lowercase() }
    return ManageAccountBuckets(ignored, archived, hidden, groups, ungrouped)
}

/** The account's group, trimmed; null when it has none. */
internal val AccountBalanceEntity.groupName: String?
    get() = accountGroup?.trim()?.takeIf { it.isNotEmpty() }

/** Every group name in use, once each (case-insensitive), alphabetically: the editor's picker. */
internal fun accountGroupNames(accounts: List<AccountBalanceEntity>): List<String> =
    accounts.mapNotNull { it.groupName }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }
