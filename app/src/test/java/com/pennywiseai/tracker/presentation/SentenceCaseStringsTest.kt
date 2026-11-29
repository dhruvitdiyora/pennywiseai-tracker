package com.pennywiseai.tracker.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * #304 / #307 / #312: the English strings the look pass moved to sentence case stay
 * that way, nothing says "(Optional)" with a capital, and the card bill copy no longer
 * leans on the Safe to spend section (which the user can switch off).
 */
class SentenceCaseStringsTest {

    private val strings: Map<String, String> by lazy {
        val dir = listOf(File("src/main/res/values"), File("app/src/main/res/values")).first { it.isDirectory }
        val entry = Regex("""<(string|item)\s+(?:name="([^"]+)"|quantity="([^"]+)")[^>]*>([^<]*)</(string|item)>""")
        val plural = Regex("""<plurals\s+name="([^"]+)"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
        buildMap {
            dir.listFiles { f -> f.extension == "xml" }!!.forEach { file ->
                val text = file.readText()
                entry.findAll(text).forEach { m -> m.groupValues[2].takeIf { it.isNotEmpty() }?.let { put(it, m.groupValues[4]) } }
                plural.findAll(text).forEach { p ->
                    Regex("""<item\s+quantity="([^"]+)"[^>]*>([^<]*)</item>""").findAll(p.groupValues[2]).forEach { q ->
                        put("${p.groupValues[1]}#${q.groupValues[1]}", q.groupValues[2])
                    }
                }
            }
        }
    }

    @Test
    fun lookPassStringsAreSentenceCase() {
        mapOf(
            "add_field_notes" to "Notes (optional)",
            "add_receipt" to "Receipt (optional)",
            "account_type_credit_card" to "Credit card",
            "analytics_summary_txns#other" to "%1\$d transactions",
            "analytics_summary_txns#one" to "%1\$d transaction",
            "rule_template_small_payments_name" to "Small payments to food",
            "subscription_cycle_annual" to "Yearly",
            "add_sub_cycle_annual" to "Yearly",
            "subscriptions_yearly_label" to "Yearly",
            "txn_list_sort_newest" to "Newest first",
        ).forEach { (key, expected) ->
            assertEquals(key, expected, strings[key])
        }
    }

    @Test
    fun noCapitalisedOptionalOrShoutedCounts() {
        strings.forEach { (key, value) ->
            assertFalse("$key still says (Optional): $value", value.contains("(Optional)"))
            assertFalse("$key shouts TXNS: $value", value.contains("TXN"))
        }
    }

    @Test
    fun cardBillCopyDoesNotNameSafeToSpend() {
        listOf("card_bill_add", "card_bill_confirm_worked_out", "card_bill_clear_message").forEach { key ->
            val value = strings.getValue(key)
            assertFalse("$key mentions Safe to spend: $value", value.contains("Safe to spend"))
        }
    }

    @Test
    fun homeAccountCardNameIsNotUpperCased() {
        val src = listOf(
            File("src/main/java/com/pennywiseai/tracker/ui/components/cards/AccountCarousel.kt"),
            File("app/src/main/java/com/pennywiseai/tracker/ui/components/cards/AccountCarousel.kt"),
        ).first { it.isFile }.readText()
        assertTrue(src.contains("val captionText = account.shownName\n") || src.contains("val captionText = account.shownName\r\n"))
    }
}
