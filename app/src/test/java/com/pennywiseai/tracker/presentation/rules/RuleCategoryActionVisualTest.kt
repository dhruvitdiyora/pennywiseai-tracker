package com.pennywiseai.tracker.presentation.rules

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.model.rule.ActionType
import com.pennywiseai.tracker.domain.model.rule.RuleAction
import com.pennywiseai.tracker.domain.model.rule.TransactionField
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A rule's "set category" action is picked from the real categories, never typed (#1791). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class RuleCategoryActionVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val categories = listOf(
        CategoryEntity(id = 1, name = "Food & Dining", color = "#4CAF50"),
        CategoryEntity(id = 2, name = "Transportation", color = "#2196F3"),
    )

    @Test
    fun picked_category_light() {
        setContent(darkTheme = false, start = RuleAction(TransactionField.CATEGORY, ActionType.SET, "Food & Dining"))

        composeTestRule.onNodeWithText("Category name").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun picked_category_dark() {
        setContent(darkTheme = true, start = RuleAction(TransactionField.CATEGORY, ActionType.SET, "Food & Dining"))

        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun a_tap_opens_the_picker_and_a_pick_sets_the_value() {
        var latest: RuleAction? = null
        setContent(darkTheme = false, start = RuleAction(TransactionField.CATEGORY, ActionType.SET, ""), onChange = { latest = it })

        composeTestRule.onNodeWithText("Category name").performClick()
        composeTestRule.onNodeWithText("Select category").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transportation").performClick()

        assertEquals("Transportation", latest?.value)
    }

    @Test
    fun clear_has_no_category_to_pick() {
        setContent(darkTheme = false, start = RuleAction(TransactionField.CATEGORY, ActionType.CLEAR, ""))

        composeTestRule.onNodeWithText("Category name").assertDoesNotExist()
    }

    private fun setContent(darkTheme: Boolean, start: RuleAction, onChange: (RuleAction) -> Unit = {}) {
        composeTestRule.setContent {
            var action by remember { mutableStateOf(start) }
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
                    Box(modifier = Modifier.padding(Dimensions.Padding.content)) {
                        ActionEditor(
                            action = action,
                            categories = categories,
                            onActionChange = {
                                action = it
                                onChange(it)
                            },
                        )
                    }
                }
            }
        }
    }
}
