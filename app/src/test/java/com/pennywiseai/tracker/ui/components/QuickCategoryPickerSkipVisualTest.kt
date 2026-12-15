package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Skip in the "Needs a category" walk (#1786): at the end of the "2 of 3" line. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class QuickCategoryPickerSkipVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val categories = listOf(
        CategoryEntity(id = 1, name = "Food & Dining", color = "#4CAF50"),
        CategoryEntity(id = 2, name = "Transportation", color = "#2196F3"),
        CategoryEntity(id = 3, name = "Shopping", color = "#9C27B0"),
    )

    @Test
    fun walk_with_skip_light() {
        setContent(darkTheme = false)

        composeTestRule.onNodeWithText("Skip").assertIsDisplayed()
        captureScreenRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun walk_with_skip_dark() {
        setContent(darkTheme = true)

        composeTestRule.onNodeWithText("Skip").assertIsDisplayed()
        captureScreenRoboImage()
    }

    @Test
    fun skip_moves_on_without_a_pick() {
        var skipped = 0
        var picked: String? = null
        setContent(darkTheme = false, onSkip = { skipped++ }, onPick = { picked = it })

        composeTestRule.onNodeWithText("Skip").performClick()

        assertEquals(1, skipped)
        assertEquals(null, picked)
    }

    private fun setContent(darkTheme: Boolean, onSkip: () -> Unit = {}, onPick: (String) -> Unit = {}) {
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = darkTheme,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = false,
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    QuickCategoryPickerSheet(
                        currentCategory = "Others",
                        categories = categories,
                        onCategorySelected = onPick,
                        onDismiss = {},
                        progress = "2 of 3",
                        onSkip = onSkip,
                        subject = "Example Store · 25 Nov",
                    )
                }
            }
        }
    }
}
