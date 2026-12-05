package com.pennywiseai.tracker.presentation.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The encrypted backup dialogs (stage 4a): new passphrase with a mismatch, and restore after a wrong one. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class EncryptedBackupDialogVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test fun newPassphrase_mismatch_light() = newPassphrase(dark = false)

    @Test @Config(qualifiers = "+night") fun newPassphrase_mismatch_dark() = newPassphrase(dark = true)

    @Test fun restore_wrongPassphrase_light() = shot(false) { Restore() }

    @Test @Config(qualifiers = "+night") fun restore_wrongPassphrase_dark() = shot(true) { Restore() }

    private fun newPassphrase(dark: Boolean) {
        setContent(dark) {
            NewPassphraseDialog(
                heading = stringResource(R.string.settings_backup_passphrase_export_title),
                body = stringResource(R.string.settings_backup_passphrase_export_body),
                action = stringResource(R.string.settings_backup_passphrase_export_action),
                onConfirm = {},
                onDismiss = {},
            )
        }
        // Two fields: the second differs, so the mismatch shows and Back up stays off.
        val fields = composeTestRule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("correct horse")
        fields[1].performTextInput("correct hors")
        capture()
    }

    @Composable
    private fun Restore() = BackupPassphraseDialog(wrongPassphrase = true, onRestore = {}, onDismiss = {})

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        setContent(dark, content)
        capture()
    }

    private fun setContent(dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }

    private fun capture() {
        composeTestRule.waitForIdle()
        composeTestRule.onNode(isDialog()).captureRoboImage()
    }
}
