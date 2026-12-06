package com.pennywiseai.tracker.presentation.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.model.rule.ActionType
import com.pennywiseai.tracker.domain.model.rule.ConditionOperator
import com.pennywiseai.tracker.domain.model.rule.LogicalOperator
import com.pennywiseai.tracker.domain.model.rule.RuleAction
import com.pennywiseai.tracker.domain.model.rule.RuleCondition
import com.pennywiseai.tracker.domain.model.rule.TransactionField
import com.pennywiseai.tracker.domain.model.rule.TransactionRule
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rules list rows with their WHEN / THEN clauses (upstream #1504): an active rule's
 * THEN takes the accent, an off rule stays neutral, and an amount reads in the main
 * currency (#421).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h700dp-440dpi")
class RuleRowVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun whenThenRows_light() = render(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun whenThenRows_dark() = render(dark = true)

    private fun render(dark: Boolean) {
        val rules = listOf(
            TransactionRule(
                id = "1",
                name = "Ride apps",
                conditions = listOf(
                    RuleCondition(TransactionField.MERCHANT, ConditionOperator.CONTAINS, "Uber"),
                    RuleCondition(TransactionField.MERCHANT, ConditionOperator.CONTAINS, "Ola", LogicalOperator.OR),
                ),
                actions = listOf(
                    RuleAction(TransactionField.CATEGORY, ActionType.SET, "Transportation"),
                    RuleAction(TransactionField.TAGS, ActionType.ADD_TAG, "commute"),
                ),
            ),
            TransactionRule(
                id = "2",
                name = "Small payments",
                description = "Snacks and tea",
                conditions = listOf(RuleCondition(TransactionField.AMOUNT, ConditionOperator.LESS_THAN, "200")),
                actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.SET, "Food & Dining")),
                isActive = false,
            ),
        )
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        rules.forEachIndexed { index, rule ->
                            RuleRow(
                                rule = rule,
                                baseCurrency = "INR",
                                position = ListItemPosition.from(index, rules.size),
                                onToggle = {},
                                onEdit = {},
                                onDuplicate = {},
                                onDelete = {},
                                onApplyToPast = {},
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ride apps").assertExists()
        composeTestRule.onRoot().captureRoboImage()
    }
}
