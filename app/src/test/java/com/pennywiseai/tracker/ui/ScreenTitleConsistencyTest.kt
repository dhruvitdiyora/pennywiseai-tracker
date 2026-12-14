package com.pennywiseai.tracker.ui

import com.pennywiseai.tracker.data.preferences.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards screen naming so it can't drift again:
 * - every top-bar title is sentence case ("Smart rules", not "Smart Rules");
 * - every row that opens a screen carries the same words as that screen's title;
 * - Home's edit sheet names each section the way the card on Home names itself.
 *
 * Top-bar titles are found by scanning the sources for the app's top-bar
 * composables, so a new screen is covered without editing this test.
 */
class ScreenTitleConsistencyTest {

    private val appDir = (File("src/main").takeIf { it.isDirectory } ?: File("app/src/main")).absoluteFile
    private val repoDir = appDir.parentFile!!.parentFile!!.parentFile!!

    private val strings: Map<String, String> by lazy {
        val dirs = listOf(File(appDir, "res/values")) +
            (File(repoDir, "feature").listFiles().orEmpty().map { File(it, "src/main/res/values") })
        dirs.filter { it.isDirectory }
            .flatMap { it.listFiles { f -> f.extension == "xml" }.orEmpty().toList() }
            .flatMap { STRING.findAll(it.readText()).map { m -> m.groupValues[1] to unescape(m.groupValues[2]) }.toList() }
            .toMap()
    }

    private fun s(key: String): String = strings[key] ?: error("missing string $key")

    @Test
    fun topBarTitles_areSentenceCase() {
        val keys = topBarTitleKeys()
        assertTrue("found too few top-bar titles (${keys.size}): the scan is broken", keys.size > 40)
        val offenders = keys.mapNotNull { key -> strings[key]?.takeIf { !isSentenceCase(it) }?.let { "$key = \"$it\"" } }
        assertTrue("Top-bar titles must be sentence case:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun entryRows_matchTheTitleOfTheScreenTheyOpen() {
        val pairs = listOf(
            // Settings and its Planning / Accounts & categories pages
            "settings_manage_accounts_title" to "manage_accounts_title",
            "settings_categories_title" to "categories_title",
            "settings_smart_rules_title" to "rules_title",
            "settings_budgets_title" to "budgets_title",
            "settings_recurring_title" to "recurring_title",
            "settings_loans_title" to "loans_title",
            "settings_transaction_groups_title" to "groups_title",
            "settings_import_statement_title" to "import_statement_title",
            "settings_unrecognized_sms_title" to "unrecognized_title",
            "settings_appearance_title" to "appearance_title",
            "settings_help_faq_title" to "faq_title",
            "settings_webhooks_title" to "webhooks_title",
            "settings_exchange_rates_title" to "exchange_rates_title",
            "ai_access_settings_title" to "ai_access_title",
            // Home's More options sheet
            "home_menu_share_card" to "share_studio_title",
            "home_menu_edit_home" to "home_edit_title",
            "home_menu_settings" to "settings_title",
            // Personal dashboard shortcuts
            "lend_borrow_title" to "loans_title",
        )
        val mismatches = pairs.filter { (row, title) -> s(row) != s(title) }
            .map { (row, title) -> "$row \"${s(row)}\" opens $title \"${s(title)}\"" }
        assertTrue("Rows must match the title they open:\n" + mismatches.joinToString("\n"), mismatches.isEmpty())
    }

    @Test
    fun editHomeNames_matchTheHomeCards() {
        HomeSection.entries.forEach { section ->
            val res = s("home_section_" + section.name.lowercase())
            assertEquals("HomeSection.${section.name}.label", res, section.label)
            assertTrue("\"$res\" must be sentence case", isSentenceCase(res))
        }
        // Cards that print their own heading: the edit sheet uses the same words.
        assertEquals(s("safe_to_spend_title"), s("home_section_safe_to_spend"))
        assertEquals(s("home_recent_title"), s("home_section_recent_transactions"))
        assertEquals(s("cash_flow_title"), s("home_section_money_in_motion"))
        assertEquals(s("loans_title"), s("home_section_loans"))
        assertEquals(s("people_groups_title"), s("home_section_split_groups"))
        assertEquals(s("subscriptions_title"), s("home_section_subscriptions"))
        assertEquals(s("budgets_title"), s("home_section_budgets"))
    }

    @Test
    fun sentenceCaseCheck_flagsTitleCase() {
        assertTrue(isSentenceCase("Smart rules"))
        assertTrue(isSentenceCase("AI access"))
        assertTrue(isSentenceCase("Rate on Play Store"))
        assertTrue(!isSentenceCase("Transaction Groups"))
    }

    private fun topBarTitleKeys(): Set<String> {
        val sources = File(appDir, "java").walkTopDown().filter { it.extension == "kt" }
        val keys = sortedSetOf<String>()
        sources.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { i, line ->
                if (!TOP_BAR_CALL.containsMatchIn(line) || line.trimStart().startsWith("fun ") || line.contains(" fun ")) return@forEachIndexed
                val window = lines.subList(i + 1, minOf(lines.size, i + 40))
                val titleAt = window.indexOfFirst { TITLE_ARG.containsMatchIn(it) }
                if (titleAt < 0) return@forEachIndexed
                val indent = window[titleAt].indexOfFirst { !it.isWhitespace() }
                val arg = buildList {
                    add(window[titleAt])
                    for (next in window.drop(titleAt + 1)) {
                        val nextIndent = next.indexOfFirst { !it.isWhitespace() }
                        if (nextIndent in 0..indent) break
                        add(next)
                    }
                }.joinToString(" ")
                STRING_REF.findAll(arg).forEach { keys += it.groupValues[1] }
            }
        }
        return keys
    }

    private fun isSentenceCase(text: String): Boolean = text.split(' ').drop(1).all { raw ->
        val word = raw.trim { !it.isLetter() }
        word.isEmpty() || !word.first().isUpperCase() || word in PROPER || word.all { !it.isLetter() || it.isUpperCase() }
    }

    private fun unescape(raw: String) = raw.replace("&amp;", "&").replace("\\'", "'").replace("\\\"", "\"")

    private companion object {
        val STRING = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        val STRING_REF = Regex("""R\.string\.([a-z0-9_]+)""")
        val TITLE_ARG = Regex("""^\s*title\s*=""")
        val TOP_BAR_CALL = Regex(
            """\b(PennyWiseScaffold|SettingsSubScreen|SettingsPageScaffold|SetupScaffold|CustomTitleTopAppBar|""" +
                """TopAppBar|LargeTopAppBar|MediumTopAppBar|CenterAlignedTopAppBar)\("""
        )

        /** Names and products that keep their capitals mid-title. */
        val PROPER = setOf("Kharcha", "Paani", "Claude", "ChatGPT", "WebDAV", "Google", "Drive", "Discord", "Play", "Store")
    }
}
