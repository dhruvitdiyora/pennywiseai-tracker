package com.pennywiseai.tracker.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

/** Home's "Owed to you" / "You owe" tiles with one, two and four currencies. Made-up names and amounts. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeLoanSummaryCardVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        AmountPrivacy.hidden = false
    }

    private fun money(amount: String, currency: String) = Money(BigDecimal(amount), currency)

    private fun fmt(amount: String, currency: String) = CurrencyFormatter.formatCurrency(BigDecimal(amount), currency, maskIfHidden = false)

    private val lentPeople = listOf(LoanPerson("Asha", "#4CAF50"), LoanPerson("Ben"))
    private val borrowedPeople = listOf(LoanPerson("Chris", "#3F51B5"))

    /** One currency: as the card looked before it showed several. */
    private val one = summary(listOf(money("1250.75", "USD")), listOf(money("980.50", "USD")))

    private val two = summary(
        lent = listOf(money("1250.75", "USD"), money("4200", "INR")),
        borrowed = listOf(money("980.50", "USD")),
    )

    private val four = summary(
        lent = listOf(money("1250.75", "USD"), money("85.20", "EUR"), money("40", "GBP"), money("4200", "INR")),
        borrowed = listOf(money("980.50", "USD"), money("15000", "JPY"), money("300", "AED")),
        lentPeople = lentPeople + listOf(LoanPerson("Dana", "#E91E63"), LoanPerson("Eli"), LoanPerson("Fay", "#FF9800")),
    )

    private val long = summary(
        lent = listOf(money("98765432.10", "INR"), money("1234567.89", "USD")),
        borrowed = listOf(money("45678901.25", "INR")),
        first = "INR",
    )

    private fun summary(
        lent: List<Money>,
        borrowed: List<Money>,
        first: String = "USD",
        lentPeople: List<LoanPerson> = this.lentPeople,
        borrowedPeople: List<LoanPerson> = this.borrowedPeople,
    ) = LoanSummary(
        activeLoans = emptyList(),
        owedToYou = lent,
        youOwe = borrowed,
        firstCurrency = first,
        lentPeople = lentPeople,
        borrowedPeople = borrowedPeople,
    )

    @Test
    fun dual_summary_light() {
        setContent(one, darkTheme = false)

        composeTestRule.onNodeWithText("Owed to you").assertIsDisplayed()
        composeTestRule.onNodeWithText("You owe").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun dual_summary_dark() {
        setContent(one, darkTheme = true)

        composeTestRule.onNodeWithText("Owed to you").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun twoCurrencies_light() {
        setContent(two, darkTheme = false)
        composeTestRule.onNodeWithText(fmt("4200", "INR")).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun twoCurrencies_dark() {
        setContent(two, darkTheme = true)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun fourCurrencies_light() {
        setContent(four, darkTheme = false)
        // Two amounts and "+2 more" on the side with four; all three on the side with three.
        composeTestRule.onNodeWithText("+2 more").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(fmt("40", "GBP")).assertCountEquals(0)
        composeTestRule.onNodeWithText(fmt("300", "AED")).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun fourCurrencies_dark() {
        setContent(four, darkTheme = true)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun longAmounts_light() {
        setContent(long, darkTheme = false)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun largestFont_light() {
        setContent(four, darkTheme = false, fontScale = 2f)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun largestFont_dark() {
        setContent(long, darkTheme = true, fontScale = 2f)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun largestFontOneCurrency_light() {
        setContent(one, darkTheme = false, fontScale = 2f)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun hiddenAmounts_light() {
        AmountPrivacy.hidden = true
        setContent(four, darkTheme = false)
        // One mask per tile: a mask per currency would still say how many there are.
        composeTestRule.onAllNodesWithText(AmountPrivacy.MASK).assertCountEquals(2)
        composeTestRule.onAllNodesWithText("+2 more").assertCountEquals(0)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun nothingBorrowed_dark() {
        // A side with nothing open shows zero in the first currency.
        setContent(summary(listOf(money("40", "GBP")), emptyList(), first = "INR", borrowedPeople = emptyList()), darkTheme = true)
        composeTestRule.onNodeWithText(fmt("0", "INR")).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun each_tile_opens_loans() {
        // Lent and Borrowed are two cards of their own (no card around them);
        // either one is a way into Loans.
        var clicks = 0
        setContent(four, darkTheme = false, onClick = { clicks++ })

        val tiles = composeTestRule.onAllNodes(hasClickAction())
        tiles.assertCountEquals(2)
        tiles[0].performClick()
        tiles[1].performClick()

        assertEquals(2, clicks)
    }

    private fun setContent(
        summary: LoanSummary,
        darkTheme: Boolean,
        fontScale: Float = 1f,
        onClick: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PennyWiseTheme(
                    darkTheme = darkTheme,
                    dynamicColor = false,
                    themeStyle = ThemeStyle.BRANDED,
                    blurEffects = false,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(
                            modifier = Modifier.padding(Dimensions.Padding.content),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            LendBorrowCard(
                                summary = summary,
                                currency = summary.firstCurrency,
                                onClick = onClick,
                            )
                        }
                    }
                }
            }
        }
    }
}
