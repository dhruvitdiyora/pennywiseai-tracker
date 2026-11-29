package com.pennywiseai.tracker.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.presentation.calendar.calendarDayInk
import com.pennywiseai.tracker.presentation.subscriptions.lookAlikeSubscriptionIds
import com.pennywiseai.tracker.ui.components.cards.isGreySlab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate

/** The small rules behind the sixth look pass (#303, #306, #307, #310, #302). */
class LookPassSixHelpersTest {

    @Test
    fun calendarDayInkFollowsFillLuminance() {
        // Dark and mid browns take white numbers, pale shades black (#310).
        assertEquals(Color.White, calendarDayInk(Color(0xFF5A3A22)))
        assertEquals(Color.White, calendarDayInk(Color(0xFF8A5A36)))
        assertEquals(Color.Black, calendarDayInk(Color(0xFFF1E3D3)))
        assertEquals(Color.Black, calendarDayInk(Color.White))
    }

    @Test
    fun selectedSegmentIsLighterThanItsTrackInDark() {
        val track = Color(0xFF2A2A2A)
        val indicator = segmentedIndicatorColor(track, onSurface = Color(0xFFE6E6E6), dark = true)
        assertTrue(indicator.luminance() > track.luminance())
        assertEquals(Color.White, segmentedIndicatorColor(Color(0xFFEDEDED), Color.Black, dark = false))
    }

    @Test
    fun onlyLookAlikePlansGetAnIdentityLine() {
        fun plan(id: Long, name: String, cycle: String = "Monthly") = SubscriptionEntity(
            id = id,
            merchantName = name,
            amount = BigDecimal("500"),
            nextPaymentDate = LocalDate.of(2026, 12, 1),
            billingCycle = cycle,
        )
        val ids = lookAlikeSubscriptionIds(
            listOf(plan(1, "Salary"), plan(2, "salary "), plan(3, "Salary", "Yearly"), plan(4, "Grocer")),
        )
        assertEquals(setOf(1L, 2L), ids)
    }

    @Test
    fun greySlabsAreCaughtButTonalDiscsAreNot() {
        assertTrue(Color.Black.isGreySlab())
        assertTrue(Color(0xFF888888).isGreySlab())
        assertFalse(Color(0xFFE1E1E1).isGreySlab())
        assertFalse(Color(0xFF3F51B5).isGreySlab())
    }

    @Test
    fun everySwitchUsesTheSharedCalmColours() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val call = Regex("""(?<![\w.])Switch\(""")
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                val text = file.readText()
                call.findAll(text).mapNotNull { match ->
                    // The call's argument list, up to its matching parenthesis.
                    var depth = 0
                    var end = match.range.last
                    while (end < text.length) {
                        when (text[end]) {
                            '(' -> depth++
                            ')' -> if (--depth == 0) break
                        }
                        end++
                    }
                    val args = text.substring(match.range.last, end)
                    if ("pennyWiseSwitchColors()" in args) null else "${file.name}: ${args.take(60)}"
                }
            }
            .toList()
        assertTrue("Switch without pennyWiseSwitchColors(): $offenders", offenders.isEmpty())
    }
}
