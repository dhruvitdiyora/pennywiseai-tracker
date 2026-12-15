package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The floating Add / Sync / Export stack: reachable at the top and on any scroll up. */
@RunWith(AndroidJUnit4::class)
class FabVisibilityTest {
    @get:Rule
    val rule = createComposeRule()

    private val list = LazyListState()
    private lateinit var visible: State<Boolean>

    private fun show(rows: Int) {
        rule.setContent {
            visible = rememberFabStackVisible(list)
            LazyColumn(Modifier.testTag("list").height(400.dp), state = list) {
                items(rows) { Box(Modifier.fillMaxWidth().height(60.dp)) }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `a long list at rest at the top shows the stack`() {
        show(rows = 100)
        assertTrue(list.canScrollForward)
        assertTrue(visible.value)
    }

    @Test
    fun `scrolling down hides it and scrolling up a little brings it back`() {
        show(rows = 100)
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertFalse(visible.value)

        rule.onNodeWithTag("list").performTouchInput { swipeDown(startY = centerY, endY = centerY + 80f) }
        rule.waitForIdle()
        assertTrue("still mid-list", list.canScrollBackward && list.canScrollForward)
        assertTrue(visible.value)
    }

    @Test
    fun `the end of the list shows it`() {
        show(rows = 100)
        rule.runOnIdle { runBlocking { list.scrollToItem(99) } }
        rule.waitForIdle()
        assertFalse(list.canScrollForward)
        assertTrue(visible.value)
    }

    @Test
    fun `a list that fits shows it`() {
        show(rows = 2)
        assertTrue(visible.value)
    }
}
