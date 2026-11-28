package com.pennywiseai.tracker.presentation.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AnalyticsChartModeCardVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun line_chart_card_light() {
        setContent(darkTheme = false, chartType = ChartType.LINE)

        composeTestRule.onNodeWithTag(CHART_CARD_TAG).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun heatmap_card_dark() {
        setContent(darkTheme = true, chartType = ChartType.HEATMAP)

        composeTestRule.onNodeWithTag(CHART_CARD_TAG).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun switching_modes_keeps_the_chart_container_visible() {
        val chartType = mutableStateOf(ChartType.LINE)
        composeTestRule.setContent {
            TestTheme(darkTheme = false) {
                AnalyticsChartModeCard(
                    chartType = chartType.value,
                    selectedCurrency = "USD",
                    data = chartData,
                    modifier = Modifier.testTag(CHART_CARD_TAG),
                )
            }
        }

        ChartType.entries.forEach { type ->
            composeTestRule.runOnIdle { chartType.value = type }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(CHART_CARD_TAG).assertIsDisplayed()
        }
    }

    /**
     * At rest the trend card is sized to end above the floating nav bar, so its
     * x-axis labels are never under it (#21). The stand-in bar is drawn where the
     * real one floats, and the card must end above it.
     */
    @Test
    fun line_chart_fits_above_nav_bar_light() = fitsAboveNavBar(darkTheme = false)

    @Test
    @Config(qualifiers = "+night")
    fun line_chart_fits_above_nav_bar_dark() = fitsAboveNavBar(darkTheme = true)

    private fun fitsAboveNavBar(darkTheme: Boolean) {
        val above = 520.dp
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = darkTheme,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = false,
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val barTop = maxHeight - Dimensions.Component.bottomBarHeight
                        Column(Modifier.padding(horizontal = Dimensions.Padding.content)) {
                            Spacer(Modifier.height(above))
                            AnalyticsChartModeCard(
                                chartType = ChartType.LINE,
                                selectedCurrency = "USD",
                                data = chartData,
                                chartHeight = restingTrendChartHeight(barTop - Spacing.sm - above),
                                modifier = Modifier.testTag(CHART_CARD_TAG),
                            )
                        }
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = Spacing.sm)
                                .fillMaxWidth(0.8f)
                                .height(Dimensions.Component.bottomBarHeight - Spacing.sm)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .testTag("nav_bar")
                        )
                    }
                }
            }
        }
        val card = composeTestRule.onNodeWithTag(CHART_CARD_TAG).getBoundsInRoot()
        val bar = composeTestRule.onNodeWithTag("nav_bar").getBoundsInRoot()
        assertTrue("card ends at ${card.bottom}, bar starts at ${bar.top}", card.bottom <= bar.top)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun resting_height_fits_the_room_within_bounds() {
        assertEquals(240.dp, restingTrendChartHeight(280.dp))
        assertEquals(160.dp, restingTrendChartHeight(100.dp))
        assertEquals(280.dp, restingTrendChartHeight(600.dp))
    }

    private fun setContent(darkTheme: Boolean, chartType: ChartType) {
        composeTestRule.setContent {
            TestTheme(darkTheme = darkTheme) {
                AnalyticsChartModeCard(
                    chartType = chartType,
                    selectedCurrency = "USD",
                    data = chartData,
                    modifier = Modifier.testTag(CHART_CARD_TAG),
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun TestTheme(
        darkTheme: Boolean,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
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
                    content()
                }
            }
        }
    }

    private companion object {
        const val CHART_CARD_TAG = "analytics_chart_card"

        val chartData = listOf(
            BalancePoint(LocalDateTime.of(2026, 8, 1, 12, 0), BigDecimal("125.50"), "USD"),
            BalancePoint(LocalDateTime.of(2026, 8, 8, 12, 0), BigDecimal("410.75"), "USD"),
            BalancePoint(LocalDateTime.of(2026, 8, 15, 12, 0), BigDecimal("285.25"), "USD"),
            BalancePoint(LocalDateTime.of(2026, 8, 22, 12, 0), BigDecimal("530.00"), "USD"),
        )
    }
}
