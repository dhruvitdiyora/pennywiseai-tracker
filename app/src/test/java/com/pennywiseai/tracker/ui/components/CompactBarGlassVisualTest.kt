package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The collapsed top bar hides what scrolls under it (#101): a section header half
 * under the bar's bottom edge must not read through, and the fade under the bar
 * dissolves the rest. Three header positions: just below the bar's edge, cut by it, and mostly under it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CompactBarGlassVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun headerUnderBarIsHidden_light() = render(darkTheme = false)

    @Test
    @Config(qualifiers = "+night")
    fun headerUnderBarIsHidden_dark() = render(darkTheme = true)

    private fun render(darkTheme: Boolean) {
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = darkTheme,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = true,
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(verticalArrangement = Arrangement.spacedBy(48.dp)) {
                        listOf(72.dp, 56.dp, 44.dp).forEach { headerTop ->
                            Box(Modifier.fillMaxWidth().height(140.dp)) {
                                // A section header placed so the bar's lower edge cuts through it.
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = headerTop)
                                        .padding(horizontal = Dimensions.Padding.content),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Goals", style = MaterialTheme.typography.titleLarge)
                                    Text("View all", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    "Card content below",
                                    modifier = Modifier
                                        .padding(top = 108.dp)
                                        .padding(horizontal = Dimensions.Padding.content),
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .compactBarGlass(MaterialTheme.colorScheme.background),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("PennyWise", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
