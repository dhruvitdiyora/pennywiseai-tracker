package com.pennywiseai.tracker.presentation.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.backup.ImportStrategy
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5, sdk = [35])
class LocalRestoreChoiceTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val chosen = mutableListOf<ImportStrategy>()

    @Test
    fun merge_restoresStraightAway() {
        setContent(darkTheme = false)
        composeTestRule.onNode(isDialog()).captureRoboImage()

        composeTestRule.onNodeWithText("Merge").performClick()

        assertEquals(listOf(ImportStrategy.MERGE), chosen)
    }

    @Test
    @Config(qualifiers = "+night")
    fun replace_asksOnceMore() {
        setContent(darkTheme = true)
        composeTestRule.onNode(isDialog()).captureRoboImage()

        composeTestRule.onNodeWithText("Replace").performClick()
        assertEquals(emptyList<ImportStrategy>(), chosen)
        composeTestRule.onNodeWithText("Replace all data?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Replace all data").performClick()

        assertEquals(listOf(ImportStrategy.REPLACE_ALL), chosen)
    }

    private fun setContent(darkTheme: Boolean) = composeTestRule.setContent {
        PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
            LocalRestoreChoice(onChoose = { chosen += it }, onDismiss = {})
        }
    }
}
