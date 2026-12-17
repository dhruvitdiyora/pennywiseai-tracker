package com.pennywiseai.tracker.presentation.settings.websync

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.sync.PhoneDataKind
import com.pennywiseai.tracker.data.sync.SyncEngine
import com.pennywiseai.tracker.data.sync.TakeoverInfo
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

    private val site = WebSyncSite(url = "https://pennywise.example.test", password = true, googleClientId = "test-web-client.apps.example.test")
    private val signedIn = paired.copy(accountEmail = "owner@example.test", signInMethod = "google", lastError = null, pending = 0)

    @Test
    fun notPaired_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus()) }
        composeTestRule.onNodeWithText("Your website").assertIsDisplayed()
        composeTestRule.onNodeWithText("Use a pairing code instead").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun notPaired_dark() {
        setContent(darkTheme = true) { Screen(WebSyncStatus()) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun signIn_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus(), site = site) }
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Email").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun signIn_dark() {
        setContent(darkTheme = true) { Screen(WebSyncStatus(), site = site) }
        composeTestRule.onRoot().captureRoboImage()
    }

    /** F-Droid: no Google code in the app, so email and password (or a code) only. */
    @Test
    fun signIn_noGoogleInBuild_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus(), site = site, googleAvailable = false) }
        composeTestRule.onNodeWithText("Sign in with Google").assertDoesNotExist()
        composeTestRule.onNodeWithText("Google sign-in isn't in this version of the app. Use your email and password, or a pairing code.").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun signInSendsWhatWasTyped() {
        var sent: Triple<String, String, String>? = null
        var google: String? = null
        setContent(darkTheme = false) {
            Screen(WebSyncStatus(), site = site, onSignIn = { e, p, n -> sent = Triple(e, p, n) }, onGoogle = { google = it })
        }
        composeTestRule.onNodeWithText("Email").performTextReplacement("owner@example.test")
        composeTestRule.onNodeWithText("Password").performTextReplacement("test-password-123")
        composeTestRule.onNode(hasText("Sign in") and hasClickAction()).performClick()
        assertEquals(Triple("owner@example.test", "test-password-123", "Test phone"), sent)
        composeTestRule.onNodeWithText("Sign in with Google").performClick()
        assertEquals("Test phone", google)
    }

    @Test
    fun aWrongPasswordKeepsTheEmailAndClearsOnlyThePassword() {
        var form by mutableStateOf(WebSyncFormState())
        setContent(darkTheme = false) { Screen(WebSyncStatus(), form = form, site = site.copy(googleClientId = null)) }
        composeTestRule.onNodeWithText("Email").performTextReplacement("owner@example.test")
        composeTestRule.onNodeWithText("This phone's name").performTextReplacement("My phone")
        repeat(2) {
            composeTestRule.onNodeWithText("Password").performTextReplacement("wrong-password")
            form = WebSyncFormState(busy = true)
            composeTestRule.waitForIdle()
            form = WebSyncFormState(message = R.string.web_sync_error_wrong_password, messageIsError = true)
            composeTestRule.onNodeWithText("That email and password don't match an account on this website.").assertIsDisplayed()
            composeTestRule.onNodeWithText("Email").assertTextContains("owner@example.test")
            composeTestRule.onNodeWithText("This phone's name").assertTextContains("My phone")
            composeTestRule.onNode(hasText("Sign in") and hasClickAction()).assertIsNotEnabled()
        }
        // Only a wrong password clears it: no connection keeps both.
        composeTestRule.onNodeWithText("Password").performTextReplacement("test-password-123")
        form = WebSyncFormState(message = R.string.web_sync_error_try_later, messageIsError = true)
        composeTestRule.onNode(hasText("Sign in") and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun changeBringsTheAddressBackToEdit() {
        var shown by mutableStateOf<WebSyncSite?>(site)
        var checked: String? = null
        setContent(darkTheme = false) { Screen(WebSyncStatus(), site = shown, onCheckSite = { checked = it }, onChangeSite = { shown = null }) }
        composeTestRule.onNodeWithText("Change").performClick()
        composeTestRule.onNodeWithText("Website address").assertTextContains("https://pennywise.example.test")
        composeTestRule.onNodeWithText("Continue").performClick()
        assertEquals("https://pennywise.example.test", checked)
    }

    @Test
    fun continueChecksTheSite() {
        var checked: String? = null
        setContent(darkTheme = false) { Screen(WebSyncStatus(), onCheckSite = { checked = it }) }
        composeTestRule.onNodeWithText("Website address").performTextReplacement("https://pennywise.example.test")
        composeTestRule.onNodeWithText("Continue").performClick()
        assertEquals("https://pennywise.example.test", checked)
    }

    @Test
    fun signedIn_light() {
        setContent(darkTheme = false) { Screen(signedIn) }
        composeTestRule.onNodeWithText("Signed in").assertIsDisplayed()
        composeTestRule.onNodeWithText("owner@example.test").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign out").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun signedIn_dark() {
        setContent(darkTheme = true) { Screen(signedIn) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun codeOnlySite_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus(), site = WebSyncSite("https://pennywise.example.test", password = false, codeOnly = true)) }
        composeTestRule.onNodeWithText("Pairing code").assertIsDisplayed()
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
        composeTestRule.onNodeWithText("Use a pairing code instead").performClick()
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

    @Test
    @Config(qualifiers = "+night")
    fun signOutAsksFirst_dark() {
        var signedOut = 0
        setContent(darkTheme = true) { Screen(signedIn, onUnpair = { signedOut++ }) }
        composeTestRule.onNodeWithText("Sign out").performClick()
        assertEquals(0, signedOut)
        // The dialog is the last window opened.
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
    }

    // ── one phone per account ──

    private val otherPhone = TakeoverInfo(
        otherPhone = "Example Phone 9",
        otherLastSyncedAt = 1_796_831_100_000,
        accountTransactions = 1240,
    )
    private val withOwnData = otherPhone.copy(phoneTransactions = 85, replacesPhoneData = true)

    private fun sheet(info: TakeoverInfo, darkTheme: Boolean, busy: Boolean = false) {
        setContent(darkTheme) { Screen(WebSyncStatus(), site = site, takeover = info, form = WebSyncFormState(busy = busy)) }
        composeTestRule.onNodeWithText("Move the account to this phone?").assertIsDisplayed()
        // The sheet is the last window opened.
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
    }

    @Test
    fun takeoverSheet_noData_light() = sheet(otherPhone, darkTheme = false)

    @Test
    @Config(qualifiers = "+night")
    fun takeoverSheet_noData_dark() = sheet(otherPhone, darkTheme = true)

    @Test
    fun takeoverSheet_withData_light() = sheet(withOwnData, darkTheme = false)

    @Test
    @Config(qualifiers = "+night")
    fun takeoverSheet_withData_dark() = sheet(withOwnData, darkTheme = true)

    @Test
    fun takeoverSheet_savingBackup_light() = sheet(withOwnData, darkTheme = false, busy = true)

    /** No transactions, but things of its own: the sheet says what they are. */
    private val withOtherData = otherPhone.copy(
        phoneOther = setOf(PhoneDataKind.ACCOUNTS, PhoneDataKind.LOANS, PhoneDataKind.TRASH),
        replacesPhoneData = true,
    )

    @Test
    fun takeoverSheet_otherData_light() {
        sheet(withOtherData, darkTheme = false)
        composeTestRule.onNodeWithText("accounts, loans, transactions in the trash", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("1,240 transactions", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+night")
    fun takeoverSheet_otherData_dark() = sheet(withOtherData, darkTheme = true)

    /** No other phone named: the first phone of an account imported from another phone's backup. */
    private val foreignImport = withOwnData.copy(otherPhone = null, otherLastSyncedAt = null, foreignImport = true)

    @Test
    fun takeoverSheet_foreignImport_light() {
        sheet(foreignImport, darkTheme = false)
        composeTestRule.onNodeWithText("isn't this phone's", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+night")
    fun takeoverSheet_foreignImport_dark() = sheet(foreignImport, darkTheme = true)

    @Test
    fun takeoverSheet_noPhoneSignedIn_light() {
        sheet(withOwnData.copy(otherPhone = null, otherLastSyncedAt = null), darkTheme = false)
        composeTestRule.onNodeWithText("No phone is signed in", substring = true).assertIsDisplayed()
    }

    @Test
    fun takeoverSheetContinueAndCancel() {
        var continued = 0
        var cancelled = 0
        setContent(darkTheme = false) {
            Screen(WebSyncStatus(), site = site, takeover = withOwnData, onConfirmTakeover = { continued++ }, onCancelTakeover = { cancelled++ })
        }
        composeTestRule.onNodeWithText("Example Phone 9", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
        composeTestRule.onNodeWithText("Continue").performClick()
        assertEquals(1, continued)
    }

    private val replacing = signedIn.copy(replacing = true, replaceProgress = 500, firstSyncPending = true)

    @Test
    fun replacing_light() {
        setContent(darkTheme = false) { Screen(replacing, running = true) }
        composeTestRule.onNodeWithText("500 rows downloaded").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun replacing_dark() {
        setContent(darkTheme = true) { Screen(replacing, running = true) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun replacingWaiting_light() {
        setContent(darkTheme = false) { Screen(replacing.copy(lastError = "network")) }
        composeTestRule.onNodeWithText("Waiting for the website. It carries on by itself.").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun replacingWaiting_dark() {
        setContent(darkTheme = true) { Screen(replacing.copy(lastError = "network")) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun replacingWaitingNotFirstSync() {
        setContent(darkTheme = false) { Screen(replacing.copy(lastError = "network")) }
        composeTestRule.onNodeWithText("The first sync sends everything once", substring = true).assertDoesNotExist()
    }

    @Test
    fun replacingBackupFailed_light() {
        setContent(darkTheme = false) { Screen(replacing.copy(lastError = SyncEngine.BACKUP_FAILED)) }
        composeTestRule.onNodeWithText("a new backup couldn't be saved", substring = true).assertIsDisplayed() // once
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun replacingBackupFailed_dark() {
        setContent(darkTheme = true) { Screen(replacing.copy(lastError = SyncEngine.BACKUP_FAILED)) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun replacingNeedsUpdate_light() {
        setContent(darkTheme = false) { Screen(replacing.copy(lastError = SyncEngine.NEEDS_UPDATE)) }
        composeTestRule.onNodeWithText("Update the app", substring = true).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun replacingNeedsUpdate_dark() {
        setContent(darkTheme = true) { Screen(replacing.copy(lastError = SyncEngine.NEEDS_UPDATE)) }
        composeTestRule.onRoot().captureRoboImage()
    }

    private val replaced = signedIn.copy(
        replaceDone = true,
        backupLocation = "Download/Kharcha Paani/Kharcha_Paani_Backup_2026-12-17_101500_8241937465.pennywisebackup",
        replaceSkipped = 3,
    )

    @Test
    fun replaced_light() {
        var dismissed = 0
        setContent(darkTheme = false) { Screen(replaced, onDismissReplaceNote = { dismissed++ }) }
        composeTestRule.onNodeWithText("This phone now has the account's data").assertIsDisplayed()
        composeTestRule.onNodeWithText("no password and holds the text of your bank SMS", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("3 items couldn't be brought here. They are still on the website.", substring = true).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
        composeTestRule.onNodeWithContentDescription("Close this note").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    @Config(qualifiers = "+night")
    fun replaced_dark() {
        setContent(darkTheme = true) { Screen(replaced) }
        composeTestRule.onRoot().captureRoboImage()
    }

    private val backupFailed = WebSyncFormState(message = R.string.web_sync_error_backup_failed, messageIsError = true)

    @Test
    fun backupFailed_light() {
        setContent(darkTheme = false) { Screen(WebSyncStatus(), site = site, form = backupFailed) }
        composeTestRule.onNodeWithText("Couldn't save a backup", substring = true).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun backupFailed_dark() {
        setContent(darkTheme = true) { Screen(WebSyncStatus(), site = site, form = backupFailed) }
        composeTestRule.onRoot().captureRoboImage()
    }

    private val moved = WebSyncStatus(revoked = true, serverUrl = "https://pennywise.example.test", deviceName = "Example Phone 9", replacedBy = "Example Phone 10")

    @Test
    fun movedToAnotherPhone_light() {
        var used: String? = null
        setContent(darkTheme = false) { Screen(moved, onUseThisPhone = { used = it }) }
        composeTestRule.onNodeWithText("Signed in on Example Phone 10 now").assertIsDisplayed()
        composeTestRule.onNodeWithText("This phone keeps its data and no longer syncs.").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
        composeTestRule.onNodeWithText("Use this phone instead").performClick()
        assertEquals("https://pennywise.example.test", used)
    }

    @Test
    @Config(qualifiers = "+night")
    fun movedToAnotherPhone_dark() {
        setContent(darkTheme = true) { Screen(moved) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Composable
    private fun Screen(
        status: WebSyncStatus,
        running: Boolean = false,
        form: WebSyncFormState = WebSyncFormState(),
        site: WebSyncSite? = null,
        googleAvailable: Boolean = true,
        onCheckSite: (String) -> Unit = {},
        onChangeSite: () -> Unit = {},
        onSignIn: (String, String, String) -> Unit = { _, _, _ -> },
        onGoogle: (String) -> Unit = {},
        onPair: (String, String, String) -> Unit = { _, _, _ -> },
        onUnpair: () -> Unit = {},
        takeover: TakeoverInfo? = null,
        onConfirmTakeover: () -> Unit = {},
        onCancelTakeover: () -> Unit = {},
        onUseThisPhone: (String) -> Unit = {},
        onDismissReplaceNote: () -> Unit = {},
    ) = WebSyncScreenContent(
        status = status,
        running = running,
        form = form,
        site = site,
        googleAvailable = googleAvailable,
        defaultDeviceName = "Test phone",
        onNavigateBack = {},
        onCheckSite = onCheckSite,
        onChangeSite = onChangeSite,
        onSignIn = onSignIn,
        onGoogle = onGoogle,
        onPair = onPair,
        onSyncNow = {},
        onUnpair = onUnpair,
        takeover = takeover,
        onConfirmTakeover = onConfirmTakeover,
        onCancelTakeover = onCancelTakeover,
        onUseThisPhone = onUseThisPhone,
        onDismissReplaceNote = onDismissReplaceNote,
    )

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
