package com.pennywiseai.tracker.presentation.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Needs a category" card sorts them all: its button never names a batch
 * size, however many are waiting.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeUnsortedCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var sorts = 0

    @Test
    fun manyWaitingReadsSortThem() {
        setContent(count = 57)

        composeTestRule.onNodeWithText("57 transactions this month need a category").assertExists()
        composeTestRule.onNodeWithText("Sort them").assertExists().performClick()
        composeTestRule.onNodeWithText("oldest", substring = true).assertDoesNotExist()
        assertEquals(1, sorts)
    }

    @Test
    fun oneWaitingReadsSortIt() {
        setContent(count = 1)

        composeTestRule.onNodeWithText("1 transaction this month needs a category").assertExists()
        composeTestRule.onNodeWithText("Sort it").assertExists()
    }

    private fun setContent(count: Int) {
        sorts = 0
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = false,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = false,
            ) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    HomeUnsortedCard(count = count, onSort = { sorts++ })
                }
            }
        }
    }
}
