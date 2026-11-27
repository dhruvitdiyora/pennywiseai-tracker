package com.pennywiseai.tracker.presentation.accounts

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/** Manage Accounts: each account lands in one place, ignored first, then archived, hidden, groups, types. */
class ManageAccountBucketsTest {
    private val at = LocalDateTime.of(2026, 11, 1, 9, 0)

    private fun account(
        last4: String,
        hidden: Boolean = false,
        archived: Boolean = false,
        group: String? = null,
    ) = AccountBalanceEntity(
        bankName = "Test Bank", accountLast4 = last4, balance = BigDecimal.TEN, timestamp = at,
        isHidden = hidden, isArchived = archived, accountGroup = group,
    )

    @Test
    fun `every account lands in exactly one bucket`() {
        val accounts = listOf(
            account("1111"),
            account("2222", hidden = true),
            account("3333", archived = true),
            account("4444", hidden = true, archived = true),
            account("5555", group = "Long term"),
            account("6666", group = "Long term", hidden = true),
            account("7777"),
        )

        val buckets = manageAccountBuckets(accounts) { it.accountLast4 == "7777" }

        assertEquals(listOf("7777"), buckets.ignored.map { it.accountLast4 })
        assertEquals(listOf("3333", "4444"), buckets.archived.map { it.accountLast4 })
        assertEquals(listOf("2222", "6666"), buckets.hidden.map { it.accountLast4 })
        assertEquals(listOf("Long term" to listOf("5555")), buckets.groups.map { (name, list) -> name to list.map { it.accountLast4 } })
        assertEquals(listOf("1111"), buckets.ungrouped.map { it.accountLast4 })
    }

    @Test
    fun `groups match case-insensitively and sort by name`() {
        val accounts = listOf(
            account("1111", group = "pf"),
            account("2222", group = " PF "),
            account("3333", group = "Inv"),
            account("4444", group = "  "),
        )

        val buckets = manageAccountBuckets(accounts) { false }

        assertEquals(listOf("Inv", "pf"), buckets.groups.map { it.first })
        assertEquals(listOf("1111", "2222"), buckets.groups.last().second.map { it.accountLast4 })
        // A blank group is no group.
        assertEquals(listOf("4444"), buckets.ungrouped.map { it.accountLast4 })
        assertEquals(listOf("Inv", "pf"), accountGroupNames(accounts))
    }

    @Test
    fun `listed means neither hidden nor archived`() {
        assertTrue(account("1111").isListed)
        assertFalse(account("2222", hidden = true).isListed)
        assertFalse(account("3333", archived = true).isListed)
        assertFalse(account("3333", archived = true).countsInNetWorth)
        assertTrue(account("2222", hidden = true).countsInNetWorth)
    }
}
