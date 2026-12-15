package com.pennywiseai.tracker.presentation.rules

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class RuleCategoryValueInputTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val categories = listOf(
        CategoryEntity(id = 1, name = "Food & Dining", color = "#4CAF50"),
        CategoryEntity(id = 2, name = "Transportation", color = "#2196F3")
    )

    @Test
    fun legacyValueIsShownButOnlyAPickChangesIt() {
        var value = "Legacy category"

        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = false,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = false,
            ) {
                RuleCategoryValueInput(
                    value = value,
                    categories = categories,
                    label = "Category Name",
                    placeholder = "e.g., Rent",
                    onValueChange = { value = it }
                )
            }
        }

        // A rule's category is picked from the real list, never typed (#1791).
        composeTestRule.onNodeWithText("Legacy category").assertTextContains("Legacy category")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))

        composeTestRule.onNodeWithText("Legacy category").performClick()
        composeTestRule.onNodeWithText("Transportation").performClick()
        composeTestRule.runOnIdle { assertEquals("Transportation", value) }
    }
}
