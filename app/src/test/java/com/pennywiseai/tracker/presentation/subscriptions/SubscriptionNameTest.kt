package com.pennywiseai.tracker.presentation.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SubscriptionNameTest {

    @Test
    fun `a leading emoji and space are dropped from the shown name`() {
        assertEquals("Home loan", "🏠 Home loan".withoutLeadingSymbols())
    }

    @Test
    fun `a name without a leading symbol is unchanged`() {
        assertEquals("Music 2 Go", "Music 2 Go".withoutLeadingSymbols())
    }

    @Test
    fun `a name that is only symbols is kept as written`() {
        assertEquals("✨", "✨".withoutLeadingSymbols())
    }

    @Test
    fun `a joined emoji with no space is dropped too`() {
        assertEquals("Laptop EMI", "👨‍💻Laptop EMI".withoutLeadingSymbols())
    }

    /**
     * Every place that prints a plan's name (the list row, the EMI schedule, the
     * mark-as-paid and loan-event sheets, Home's "Next" line) strips the prefix:
     * none prints the raw stored name.
     */
    @Test
    fun `no screen prints the raw stored plan name`() {
        val root = (File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")).absoluteFile
        val raw = Regex("""text = \w+\.merchantName[,)]""")
        val offenders = root.walkTopDown()
            .filter { it.extension == "kt" && it.invariantSeparatorsPath.contains("/presentation/subscriptions/") }
            .filter { raw.containsMatchIn(it.readText()) }
            .map { it.name }
            .toList()
        assertTrue("Raw plan names shown in: $offenders", offenders.isEmpty())
        val home = File(root, "com/pennywiseai/tracker/presentation/home/HomeScreen.kt").readText()
        assertTrue(home.contains("nextDue.merchantName.withoutLeadingSymbols()"))
    }
}
