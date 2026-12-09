package com.pennywiseai.tracker.presentation.settings.websync

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.sync.WebSyncStatus
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class WebSyncScreenVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val paired = WebSyncStatus(
        paired = true,
        serverUrl = "https://pennywise.example.test",
        deviceName = "Test phone",
        lastSyncAt = 1_796_831_100_000,
        pending = 3,
        lastError = "network",
    )

    @Test
    fun notPaired_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus()) }
        composeTestRule.onNodeWithText("Pair this phone").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun notPaired_dark() {
        setContent(darkTheme = true) { Screen(WebSyncStatus()) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun paired_light() {
        setContent(darkTheme = false) { Screen(paired) }
        composeTestRule.onNodeWithText("https://pennywise.example.test").assertIsDisplayed()
        composeTestRule.onNodeWithText("No connection to the website. It will try again.").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun paired_dark() {
        setContent(darkTheme = true) { Screen(paired, running = true) }
        composeTestRule.onNodeWithText("Syncing…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sync now").assertIsNotEnabled()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun revoked_light() {
        setContent(darkTheme = false) {
            Screen(WebSyncStatus(revoked = true, serverUrl = "https://pennywise.example.test", deviceName = "Test phone"))
        }
        composeTestRule.onNodeWithText("Pair again").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun pairSendsWhatWasTyped() {
        var paired: Triple<String, String, String>? = null
        setContent(darkTheme = false) {
            Screen(WebSyncStatus(), onPair = { u, c, n -> paired = Triple(u, c, n) })
        }
        composeTestRule.onNodeWithText("Website address").performTextReplacement("https://pennywise.example.test")
        composeTestRule.onNodeWithText("Pairing code").performTextReplacement("k7qm-4xrt")
        composeTestRule.onNodeWithText("Pair").performClick()
        assertEquals(Triple("https://pennywise.example.test", "k7qm-4xrt", "Test phone"), paired)
    }

    @Test
    fun unpairAsksFirst() {
        var unpaired = 0
        setContent(darkTheme = false) { Screen(paired, onUnpair = { unpaired++ }) }
        composeTestRule.onNodeWithText("Unpair").performClick()
        composeTestRule.onNodeWithText("Unpair this phone?").assertIsDisplayed()
        assertEquals(0, unpaired)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Composable
    private fun Screen(
        status: WebSyncStatus,
        running: Boolean = false,
        onPair: (String, String, String) -> Unit = { _, _, _ -> },
        onUnpair: () -> Unit = {},
    ) = WebSyncScreenContent(
        status = status,
        running = running,
        form = WebSyncFormState(),
        defaultDeviceName = "Test phone",
        onNavigateBack = {},
        onPair = onPair,
        onSyncNow = {},
        onUnpair = onUnpair,
    )

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
