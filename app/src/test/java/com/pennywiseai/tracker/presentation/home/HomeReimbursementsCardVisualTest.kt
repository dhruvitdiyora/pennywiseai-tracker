package com.pennywiseai.tracker.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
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
import java.time.LocalDateTime

/** Home's "Waiting to be paid back" card (#1789), in this fork's glass row. Made-up rows. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeReimbursementsCardVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun pending(amount: String, currency: String) = TransactionEntity(
        amount = BigDecimal(amount),
        merchantName = "Example",
        category = "Travel",
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 1, 1, 0, 0),
        transactionHash = "synthetic-$amount-$currency",
        currency = currency,
        reimbursementStatus = ReimbursementStatus.PENDING,
    )

    private val rows = listOf(pending("1200.00", "INR"), pending("350.50", "INR"), pending("40.00", "USD"))

    @Test
    fun two_currencies_light() {
        setContent(darkTheme = false)

        composeTestRule.onNodeWithText("Waiting to be paid back").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 expenses").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun two_currencies_dark() {
        setContent(darkTheme = true)

        composeTestRule.onNodeWithText("Waiting to be paid back").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun the_card_opens_reimbursements() {
        var opened = 0
        setContent(darkTheme = false, onOpen = { opened++ })

        composeTestRule.onNodeWithText("Waiting to be paid back").performClick()

        assertEquals(1, opened)
    }

    private fun setContent(darkTheme: Boolean, onOpen: () -> Unit = {}) {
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
                        HomeReimbursementsSection(
                            pending = rows,
                            onNavigateToReimbursements = onOpen,
                            blurEffects = false,
                        )
                    }
                }
            }
        }
    }
}
