package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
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
class RankedDonutVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun default_light() {
        setContent(darkTheme = false, categories = SIX)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun default_dark() {
        setContent(darkTheme = true, categories = SIX)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun selected_light() {
        var opened: String? = null
        setContent(darkTheme = false, categories = SIX, onCategoryClick = { opened = it.name })
        selectAndOpen("Office")
        assertEquals("Office", opened)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun selected_dark() {
        setContent(darkTheme = true, categories = SIX)
        composeTestRule.onNodeWithContentDescription("Office", substring = true).performClick()
        composeTestRule.onNodeWithContentDescription("Office", substring = true).assertIsSelected()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun many_with_tiny_light() {
        setContent(darkTheme = false, categories = MANY)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun many_with_tiny_dark() {
        setContent(darkTheme = true, categories = MANY)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun other_selected_dark() {
        setContent(darkTheme = true, categories = MANY)
        composeTestRule.onNodeWithTag("donut_legend")
            .performScrollToNode(hasContentDescription("Other", substring = true))
        composeTestRule.onNodeWithContentDescription("Other", substring = true).performClick()
        composeTestRule.onNodeWithContentDescription("Other", substring = true).assertIsSelected()
        composeTestRule.onRoot().captureRoboImage()
    }

    /** A swipe across the ring steps the selection slice by slice, largest first. */
    @Test
    fun swipe_steps_through_slices_light() {
        setContent(darkTheme = false, categories = SIX)
        composeTestRule.onNodeWithTag("donut_chart").performTouchInput { swipeRight(startX = centerX - 75f, endX = centerX + 75f) }
        composeTestRule.onNodeWithContentDescription("Repay interest", substring = true).assertIsSelected()
        composeTestRule.onNodeWithTag("donut_chart").performTouchInput { swipeRight(startX = centerX - 75f, endX = centerX + 75f) }
        composeTestRule.onNodeWithContentDescription("Office", substring = true).assertIsSelected()
        // Tapping the middle goes back to "All".
        composeTestRule.onNodeWithTag("donut_chart").performClick()
        composeTestRule.onNodeWithContentDescription("Office", substring = true).assertIsNotSelected()
    }

    /** Selecting a legend chip, then "View transactions", opens that category. */
    private fun selectAndOpen(name: String) {
        composeTestRule.onNodeWithContentDescription(name, substring = true).performClick()
        composeTestRule.onNodeWithContentDescription(name, substring = true).assertIsSelected()
        composeTestRule.onNodeWithText("View $name transactions").performClick()
    }

    private fun setContent(
        darkTheme: Boolean,
        categories: List<CategoryData>,
        onCategoryClick: (CategoryData) -> Unit = {},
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimensions.Padding.content),
                    ) {
                        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = Spacing.sm) {
                            CategoryPieChart(
                                categories = categories,
                                currency = "INR",
                                onCategoryClick = onCategoryClick,
                            )
                        }
                    }
                }
            }
        }
    }

    private companion object {
        fun cat(name: String, amount: Int) =
            CategoryData(name = name, amount = BigDecimal(amount), percentage = 0f, transactionCount = 1)

        val SIX = listOf(
            cat("Home", 12000),
            cat("Repay interest", 18000),
            cat("Office", 13000),
            cat("Personal Expenses", 5000),
            cat("Groceries", 3000),
            cat("Entertainment", 1500),
        )

        val MANY = listOf(
            cat("Home", 22000),
            cat("Repay interest", 16000),
            cat("Office", 12000),
            cat("Personal Expenses", 9000),
            cat("Groceries", 6000),
            cat("Transportation", 4000),
            cat("Entertainment", 2500),
            cat("Healthcare", 1200),
            cat("Gifts", 400),
            cat("Subscriptions", 200),
            cat("Snacks", 100),
        )
    }
}
