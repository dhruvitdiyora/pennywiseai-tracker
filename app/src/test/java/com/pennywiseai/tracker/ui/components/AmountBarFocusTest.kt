package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The amount bar's check leaves the amount field without another field taking focus.
 * Before Android 9 the check parks focus on the host's content (clearing it there hands
 * focus to the first field, and the keyboard comes back); the test takes that path on
 * this runtime too.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AmountBarFocusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var amount by mutableStateOf("")

    @Composable
    private fun Form(parksFocus: Boolean) {
        CompositionLocalProvider(LocalAmountBarParksFocus provides parksFocus) {
            AmountBarDialogHost {
                Column {
                    BasicTextField(rememberTextFieldState("Rent"), Modifier.testTag("name"))
                    val entry = rememberAmountEntry(amount, { amount = it }, "INR")
                    BasicTextField(
                        state = entry.state,
                        modifier = Modifier.testTag("amount").then(entry.modifier),
                        inputTransformation = entry.inputTransformation
                    )
                }
            }
        }
    }

    private fun typeSumAndCheck(parksFocus: Boolean) {
        composeTestRule.setContent { Form(parksFocus) }
        composeTestRule.onNodeWithTag("amount").performClick()
        composeTestRule.onNodeWithTag("amount").assertIsFocused()
        composeTestRule.onNodeWithTag("amount").performTextInput("100+25")
        composeTestRule.onNodeWithContentDescription("Done").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `on old Android the check parks focus, no field takes it`() {
        typeSumAndCheck(parksFocus = true)
        composeTestRule.onNodeWithTag("amount").assertIsNotFocused()
        composeTestRule.onNodeWithTag("name").assertIsNotFocused()
        assertEquals("125", amount)
    }

    // Robolectric's window isn't in touch mode, where Android 9+ refocuses the first view on a
    // clear as old Android always does; so this only checks the unchanged path still leaves.
    @Test
    fun `on Android 9 and later the check still clears focus from the amount`() {
        typeSumAndCheck(parksFocus = false)
        composeTestRule.onNodeWithTag("amount").assertIsNotFocused()
        assertEquals("125", amount)
    }
}
