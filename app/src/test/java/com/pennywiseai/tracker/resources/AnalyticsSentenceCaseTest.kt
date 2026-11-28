package com.pennywiseai.tracker.resources

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Headers, buttons and labels on the Analytics, Insights and Calendar screens are
 * sentence case ("Top categories", "Line chart"), not Title Case (#204).
 *
 * Every English string the three screens' sources reference is checked: two Title
 * Case words in a row ("Top Categories") fail. All-caps overlines ("TOTAL") and
 * single capitalised words are fine.
 */
class AnalyticsSentenceCaseTest {

    private val root = if (File("settings.gradle.kts").isFile) File(".") else File("..")
    private val sources = listOf("analytics", "insights", "calendar")
        .map { File(root, "app/src/main/java/com/pennywiseai/tracker/presentation/$it") }

    private val reference = Regex("""R\.string\.([a-z0-9_]+)""")

    /** Two capitalised words in a row, each with lower-case letters after the capital. */
    private val titleCase = Regex("""\b\p{Lu}\p{Ll}+\s+\p{Lu}\p{Ll}+""")

    private fun englishStrings(): Map<String, String> {
        val builder = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        return File(root, "app/src/main/res/values").listFiles { f -> f.name.endsWith(".xml") }.orEmpty()
            .flatMap { file ->
                val nodes = builder.parse(file).getElementsByTagName("string")
                (0 until nodes.length).map { nodes.item(it) as Element }
                    .map { it.getAttribute("name") to it.textContent }
            }.toMap()
    }

    @Test
    fun `analytics, insights and calendar strings are sentence case`() {
        val ids = sources.flatMap { dir -> dir.walkTopDown().filter { it.extension == "kt" }.toList() }
            .flatMap { file -> reference.findAll(file.readText()).map { it.groupValues[1] }.toList() }
            .toSortedSet()
        assertTrue("found no string references", ids.isNotEmpty())
        val strings = englishStrings()
        val offenders = ids.mapNotNull { id ->
            strings[id]?.takeIf { titleCase.containsMatchIn(it) }?.let { "$id = \"$it\"" }
        }
        assertTrue("Title Case strings:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
