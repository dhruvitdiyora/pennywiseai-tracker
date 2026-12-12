package com.pennywiseai.tracker.presentation.add

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Add screens' big amount: a lettered symbol keeps a space from the figure ("JD 10"), a
 * sign doesn't ("₹10"), and the gap is only drawn, so typing and the stored amount never see it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AddAmountHeroTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var amount by mutableStateOf("10")

    private fun show(currency: String, darkTheme: Boolean = false) = composeTestRule.setContent {
        PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                AddAmountHero(
                    entry = rememberAmountEntry(amount, { amount = it }, currency),
                    currency = currency,
                    onCurrencyChange = {},
                    onOpenCalculator = {},
                )
            }
        }
    }

    private fun shown() = composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun letteredSymbolIsSpaced_light() {
        show("JOD")
        assertEquals("JD 10", shown())
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun `AED too, and a sign is not`() {
        show("AED")
        assertEquals("AED 10", shown())
    }

    @Test
    fun `rupees keep no space`() {
        show("INR")
        assertEquals("₹10", shown())
    }

    @Test
    fun `an empty amount reads JD 0`() {
        amount = ""
        show("JOD")
        assertEquals("JD 0", shown())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `typing at the end and at the start edits only the figure`() {
        show("JOD")
        val field = composeTestRule.onNode(hasSetTextAction())
        field.performTextInputSelection(TextRange(2))
        field.performTextInput("5")
        composeTestRule.waitForIdle()
        assertEquals("105", amount)
        assertEquals("JD 105", shown())
        field.performTextInputSelection(TextRange(0))
        field.performTextInput("2")
        composeTestRule.waitForIdle()
        assertEquals("2105", amount)
        assertEquals("JD 2105", shown())
    }

    @Test
    fun `the calculator's answer lands in the field`() {
        show("JOD")
        amount = "15.5"
        composeTestRule.waitForIdle()
        assertEquals("JD 15.5", shown())
    }
}
