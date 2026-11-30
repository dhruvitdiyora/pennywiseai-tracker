package com.pennywiseai.tracker.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeLoanSummaryCardVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun dual_summary_light() {
        setContent(darkTheme = false)

        composeTestRule.onNodeWithText("Owed to you").assertIsDisplayed()
        composeTestRule.onNodeWithText("You owe").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun dual_summary_dark() {
        setContent(darkTheme = true)

        composeTestRule.onNodeWithText("Owed to you").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun each_tile_opens_loans() {
        // Lent and Borrowed are two cards of their own (no card around them);
        // either one is a way into Loans.
        var clicks = 0
        setContent(darkTheme = false, onClick = { clicks++ })

        val tiles = composeTestRule.onAllNodes(hasClickAction())
        tiles.assertCountEquals(2)
        tiles[0].performClick()
        tiles[1].performClick()

        assertEquals(2, clicks)
    }

    private fun setContent(
        darkTheme: Boolean,
        onClick: () -> Unit = {},
    ) {
        composeTestRule.setContent {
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
                            summary = LoanSummary(
                                activeLoans = emptyList(),
                                totalLentRemaining = BigDecimal("1250.75"),
                                totalBorrowedRemaining = BigDecimal("980.50"),
                                lentPeople = listOf(
                                    LoanPerson("Asha", "#4CAF50"),
                                    LoanPerson("Ben"),
                                ),
                                borrowedPeople = listOf(LoanPerson("Chris", "#3F51B5")),
                            ),
                            currency = "USD",
                            onClick = onClick,
                        )
                    }
                }
            }
        }
    }
}
