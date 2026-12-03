package com.pennywiseai.tracker.presentation.home

import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's last row must scroll clear of the Sync + Add stack floating over the list. */
class HomeListBottomPaddingTest {

    // None (e.g. a hidden bar), gesture navigation, three-button navigation, and a large taskbar.
    private val systemBarInsets = listOf(0.dp, 24.dp, 48.dp, 60.dp)

    @Test
    fun `the stack height counts both buttons and the gap`() {
        assertTrue(HomeFabStackHeight >= Dimensions.Component.iconButton + Spacing.smd + Dimensions.Component.fab)
    }

    @Test
    fun `the last row ends a full gap above the Sync button`() {
        systemBarInsets.forEach { systemBar ->
            val syncTop = systemBar + Dimensions.Component.fabBottomInset + Dimensions.Component.fab +
                Spacing.smd + Dimensions.Component.iconButton
            val padding = homeListBottomPadding(systemBar)
            assertTrue(
                "system bar $systemBar: padding $padding must end ${Spacing.md} above $syncTop",
                padding >= syncTop + Spacing.md
            )
        }
    }

    @Test
    fun `the stack stands above the nav bar`() {
        systemBarInsets.forEach { systemBar ->
            val navBarTop = systemBar + Dimensions.Component.bottomBarHeight
            val stackBottom = homeFabStackBottomPadding(systemBar)
            assertTrue("system bar $systemBar: stack bottom $stackBottom must clear $navBarTop", stackBottom > navBarTop)
        }
    }
}
