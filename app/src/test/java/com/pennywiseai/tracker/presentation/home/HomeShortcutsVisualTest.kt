package com.pennywiseai.tracker.presentation.home

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.HomeSectionLayout
import com.pennywiseai.tracker.data.preferences.HomeShortcut
import com.pennywiseai.tracker.data.preferences.HomeShortcut.BILLS
import com.pennywiseai.tracker.data.preferences.HomeShortcut.CALENDAR
import com.pennywiseai.tracker.data.preferences.HomeShortcut.GOALS
import com.pennywiseai.tracker.data.preferences.HomeShortcut.REVIEW
import com.pennywiseai.tracker.data.preferences.HomeShortcut.SEARCH
import com.pennywiseai.tracker.data.preferences.HomeShortcut.UNSORTED
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Home's shortcut row: adding, removing, dragging and swapping, all in place. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h420dp-440dpi")
class HomeShortcutsVisualTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var row by mutableStateOf(listOf(UNSORTED, SEARCH, REVIEW, CALENDAR))
    private val opened = mutableListOf<HomeShortcut>()

    @Test fun full_light() = shot(dark = false, unsorted = 7)
    @Test @Config(qualifiers = "+night") fun full_dark() = shot(dark = true, unsorted = 7)

    @Test fun freePlace_nothingToSort_light() { row = row.take(3); shot(dark = false, unsorted = 0) }
    @Test @Config(qualifiers = "+night") fun freePlace_nothingToSort_dark() { row = row.take(3); shot(dark = true, unsorted = 0) }

    @Test fun editing_light() = shot(dark = false, unsorted = 7, editing = true)
    @Test @Config(qualifiers = "+night") fun editing_dark() = shot(dark = true, unsorted = 7, editing = true)
    @Test @Config(fontScale = 2f) fun editing_largeFont() = shot(dark = false, unsorted = 7, editing = true)

    @Test @Config(qualifiers = "w393dp-h600dp-440dpi")
    fun picker_light() {
        row = row.take(3)
        show(dark = false)
        tap(R.string.home_shortcut_add_title)
        rule.onNode(isDialog()).captureRoboImage()
    }

    @Test @Config(qualifiers = "w393dp-h851dp-440dpi") fun editHome_light() = editHome(dark = false)
    @Test @Config(qualifiers = "w393dp-h851dp-night-440dpi") fun editHome_dark() = editHome(dark = true)

    @Test
    fun theFreePlaceAddsWithTwoTaps() {
        row = listOf(SEARCH)
        show(dark = false)
        tap(R.string.home_shortcut_add_title)
        tapTile(GOALS)
        assertEquals(listOf(SEARCH, GOALS), row)
    }

    @Test
    fun editingOpensNothing_removes_andDoneEndsIt() {
        show(dark = false)
        edit()
        tapTile(SEARCH)
        assertEquals(emptyList<HomeShortcut>(), opened)
        action(REVIEW, R.string.batch_edit_tags_remove)
        assertEquals(listOf(UNSORTED, SEARCH, CALENDAR), row)
        action(CALENDAR, R.string.home_shortcut_move_left)
        assertEquals(listOf(UNSORTED, CALENDAR, SEARCH), row)
        rule.onNodeWithText(context.getString(R.string.settings_action_done)).performClick()
        settle()
        tapTile(SEARCH)
        assertEquals(listOf(SEARCH), opened)
    }

    @Test
    fun theMinusBadgeRemoves() {
        show(dark = false)
        edit()
        rule.onNodeWithContentDescription(label(SEARCH)).performTouchInput {
            click(Offset(centerX + 32.dp.toPx(), 8.dp.toPx()))
        }
        settle()
        assertEquals(listOf(UNSORTED, REVIEW, CALENDAR), row)
    }

    @Test
    fun draggingReorders() {
        show(dark = false)
        edit()
        rule.onNodeWithContentDescription(label(UNSORTED)).performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(width * 2.1f / 20, 0f)) }
            up()
        }
        settle()
        assertEquals(listOf(SEARCH, REVIEW, UNSORTED, CALENDAR), row)
    }

    @Test
    fun aFullRowAsksWhichOneToReplace() {
        show(dark = false)
        edit()
        rule.onNodeWithText(context.getString(R.string.batch_edit_pick)).performClick()
        settle()
        tapTile(BILLS)
        rule.onNodeWithText(context.getString(R.string.home_shortcut_replace_title, label(BILLS))).assertIsDisplayed()
        // The sheet's tile, over the row's own.
        rule.onAllNodes(hasContentDescription(label(SEARCH)) and hasAnyAncestor(isDialog()))[0].performClick()
        settle()
        assertEquals(listOf(UNSORTED, BILLS, REVIEW, CALENDAR), row)
    }

    private fun editHome(dark: Boolean) {
        themed(dark) {
            EditHomeSectionsSheet(
                homeSectionLayout = HomeSectionLayout.decode(null),
                onDismiss = {},
                onMoveSection = { _, _ -> },
                onReorderSections = {},
                onSetSectionVisible = { _, _ -> },
                shortcuts = row,
                onEditShortcuts = { row = it(row) },
            )
        }
        settle()
        rule.onNode(isDialog()).captureRoboImage()
    }

    private fun label(shortcut: HomeShortcut) = context.getString(shortcut.labelRes())

    private fun tap(description: Int) {
        rule.onNodeWithContentDescription(context.getString(description)).performClick()
        settle()
    }

    private fun tapTile(shortcut: HomeShortcut) {
        rule.onNodeWithContentDescription(label(shortcut)).performTouchInput { click() }
        settle()
    }

    private fun edit() {
        rule.onNodeWithContentDescription(label(REVIEW)).performTouchInput { longClick() }
        settle()
    }

    private fun action(shortcut: HomeShortcut, name: Int) {
        val actions = rule.onNodeWithContentDescription(label(shortcut)).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        rule.runOnIdle { actions.first { it.label == context.getString(name) }.action() }
        settle()
    }

    private fun shot(dark: Boolean, unsorted: Int, editing: Boolean = false) {
        show(dark, unsorted)
        if (editing) edit()
        rule.onRoot().captureRoboImage()
    }

    private fun show(dark: Boolean, unsorted: Int = 0) {
        themed(dark) {
            HomeShortcuts(
                shortcuts = row,
                unsortedCount = unsorted,
                onOpen = { opened += it },
                onEdit = { row = it(row) },
                modifier = Modifier.padding(Dimensions.Padding.content),
            )
        }
        settle()
    }

    private fun themed(dark: Boolean, content: @Composable () -> Unit) {
        rule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
            }
        }
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }
}
