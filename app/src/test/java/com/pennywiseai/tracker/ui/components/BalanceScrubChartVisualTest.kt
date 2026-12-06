package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * An account's balance chart (upstream #1617 on our card): a point selected, read out under
 * the chart with its date, its amount in its own currency and See transactions.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h600dp-440dpi")
class BalanceScrubChartVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun selectedPoint_light() = render(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun selectedPoint_dark() = render(dark = true)

    private fun render(dark: Boolean) {
        val history = listOf("42000", "39500", "40100", "36800", "51200", "48900", "45300", "47750").mapIndexed { i, b ->
            BalancePoint(LocalDateTime.of(2026, 11, 3 + i * 3, 9, 0), BigDecimal(b), "INR")
        }
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    GlassCard(modifier = Modifier.padding(Spacing.md)) {
                        Column {
                            val buckets = rememberBalanceBuckets(history)
                            BalanceScrubChart(
                                buckets = buckets,
                                primaryCurrency = "INR",
                                selectedIndex = 4,
                                onSelect = {},
                                // As the account screen draws it.
                                fitToData = true
                            )
                            val (dates, amount) = buckets[4].readout(PointSpan.DAY) { it.toString() }
                            ChartSelectionReadout(
                                readout = ChartReadout(
                                    label = dates,
                                    amount = amount,
                                    primaryAction = ChartReadoutAction("See transactions") {}
                                ),
                                onClear = {},
                                modifier = Modifier.padding(top = Spacing.md)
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
