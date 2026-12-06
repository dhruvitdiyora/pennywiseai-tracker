package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Chart selection on our Analytics charts (upstream #1617): a picked trend bar with its
 * readout under the card, and a picked period bar in the summary's history.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class AnalyticsSelectionVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun pickedTrendBar_light() = trend(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun pickedTrendBar_dark() = trend(dark = true)

    @Test
    fun pickedPeriod_light() = periods(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun pickedPeriod_dark() = periods(dark = true)

    private val start = LocalDate.of(2026, 11, 1)

    private fun trend(dark: Boolean) {
        val data = listOf("120", "0", "340", "80", "510", "60", "220", "0", "95", "410").mapIndexed { i, a ->
            BalancePoint(start.plusDays(i.toLong()).atStartOfDay(), BigDecimal(a), "INR")
        }
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AnalyticsChartModeCard(
                        chartType = ChartType.BAR,
                        selectedCurrency = "INR",
                        data = data,
                        selection = TrendSelection(start.plusDays(4), start.plusDays(4)),
                        onSelect = {},
                        modifier = Modifier.padding(Spacing.md),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("See transactions").assertExists()
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun periods(dark: Boolean) {
        val periods = listOf("18200", "22400", "16900", "25100", "19800", "12300").mapIndexed { i, a ->
            val from = start.minusMonths(5L - i)
            PeriodSpend(from, from.plusMonths(1).minusDays(1), BigDecimal(a), true)
        }
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    GlassCard(modifier = Modifier.padding(Spacing.md)) {
                        Column {
                            PeriodHistorySection(
                                history = PeriodHistory(PeriodKind.CYCLE, "INR", periods, change = null),
                                typeFilter = TransactionTypeFilter.EXPENSE,
                                selectedStart = periods[3].start,
                                onSelect = {},
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage()
    }
}
