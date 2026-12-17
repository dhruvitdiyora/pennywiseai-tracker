package com.pennywiseai.tracker.presentation.changehistory

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.data.sync.SyncApi
import com.pennywiseai.tracker.data.sync.UndoOutcome
import com.pennywiseai.tracker.data.sync.WebSyncStatus
import com.pennywiseai.tracker.presentation.settings.websync.WebSyncFormState
import com.pennywiseai.tracker.presentation.settings.websync.WebSyncScreenContent
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.utils.AmountPrivacy
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** The Change history page in each state, a transaction's History, and the Sync page's way in. Made-up entries. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ChangeHistoryScreenVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 15)

    private companion object {
        /** One of the website's own reasons (pennywise-web-app/src/server/sync/activity.ts, REASONS.onLoan). */
        const val ON_LOAN = "It is on a loan: remove it on your phone."
    }

    @After
    fun tearDown() {
        AmountPrivacy.hidden = false
    }

    private fun info(json: String) = SyncApi.json.parseToJsonElement(json) as JsonObject

    private val entries = listOf(
        ActivityEntry(
            id = 812, at = "2026-12-15T13:35:00Z", deviceId = "d1", deviceName = "Test phone", kind = "change", action = "changed",
            tbl = "transactions", label = "Example Cafe",
            info = info("""{"amount":"12.50","currency":"EUR","fields":{"category":["Food","Travel"]}}"""), undo = "available",
        ),
        ActivityEntry(
            id = 811, at = "2026-12-15T11:02:00Z", kind = "delete", action = "trashed", tbl = "transactions", label = "Example Books",
            info = info("""{"amount":"23.99","currency":"GBP","also":["balance"]}"""), undo = "undone", undone = true, undoneBy = 815,
        ),
        ActivityEntry(
            id = 810, at = "2026-12-15T09:40:00Z", deviceId = "d2", deviceName = "Other phone", kind = "add", action = "added",
            tbl = "transactions", label = "Example Grocer", fromSms = true,
            info = info("""{"amount":"640","currency":"INR","onLoan":true}"""), undo = "none", reason = ON_LOAN,
        ),
        ActivityEntry(
            id = 809, at = "2026-12-14T18:00:00Z", deviceId = "d2", deviceName = "Other phone", kind = "add", action = "added",
            tbl = "transactions", label = "Example Taxi", info = info("""{"amount":"300","currency":"INR","onLoan":true}"""), undo = "none",
            reason = ON_LOAN,
        ),
        ActivityEntry(
            id = 808, at = "2026-12-14T10:15:00Z", deviceId = "d1", deviceName = "Test phone", kind = "change", action = "changed",
            tbl = "loans", label = "Example Person",
            info = info("""{"currency":"INR","fields":{"status":["ACTIVE","SETTLED"],"remainingAmount":["250","0"]}}"""), undo = "available",
        ),
        ActivityEntry(
            id = 805, at = "2026-12-14T09:00:00Z", deviceId = "d1", deviceName = "Test phone", kind = "change", action = "changed",
            tbl = "categories", label = "Outings", info = info("""{"fields":{"name":["Fun","Outings"]}}"""), undo = "available",
        ),
        ActivityEntry(
            id = 807, at = "2026-12-10T08:00:00Z", deviceId = "d1", deviceName = "Test phone", kind = "bulk", action = "synced",
            tbl = "", info = info("""{"first":true,"rows":1250,"transactions":980}"""), undo = "none",
        ),
    )

    private val ready = ChangeHistoryUiState(
        gate = HistoryGate.READY,
        entries = entries,
        hasMore = true,
        devices = listOf(DeviceChip("d1", "Test phone"), DeviceChip("d2", "Other phone")),
        thisDeviceId = "d1",
    )

    @Test
    fun list_light() {
        setContent(darkTheme = false) { Screen(ready) }
        composeTestRule.onNodeWithText("Category: Food → Travel").assertIsDisplayed()
        // The site's reason shows once, not under every entry it applies to.
        assertEquals(1, composeTestRule.onAllNodesWithText(ON_LOAN).fetchSemanticsNodes().size)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun list_dark() {
        setContent(darkTheme = true) { Screen(ready.copy(pending = 2, filters = HistoryFilters(device = "d1", hideSms = true))) }
        composeTestRule.onNodeWithText("Test phone (this phone)").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun hiddenAmounts_light() {
        AmountPrivacy.hidden = true
        setContent(darkTheme = false) { Screen(ready) }
        composeTestRule.onAllNodesWithText(AmountPrivacy.MASK).onFirst().assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun undoAsksFirst_light() {
        var undone: Pair<Long, Boolean>? = null
        setContent(darkTheme = false) { Screen(ready, onUndo = { e, redo -> undone = e.id to redo }) }
        composeTestRule.onAllNodesWithText("Undo").onFirst().performClick()
        composeTestRule.onNodeWithText("Undo this change?").assertIsDisplayed()
        assertEquals(null, undone)
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
        composeTestRule.onAllNodesWithText("Undo").onLast().performClick()
        assertEquals(812L to false, undone)
    }

    @Test
    @Config(qualifiers = "+night")
    fun redoAsksFirst_dark() {
        setContent(darkTheme = true) { Screen(ready) }
        composeTestRule.onNodeWithText("Redo").performClick()
        composeTestRule.onNodeWithText("Redo this change?").assertIsDisplayed()
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun offlineKeepsThePage_dark() {
        setContent(darkTheme = true) { Screen(ready.copy(offline = true, loadedAt = today.atTime(14, 5).toInstant(ZoneOffset.UTC).toEpochMilli())) }
        composeTestRule.onAllNodesWithText("Undo").onFirst().assertIsNotEnabled()
        // The time the list loaded, not when the website stopped answering.
        composeTestRule.onNodeWithText("loaded at 2:05", substring = true).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun undoNoAnswer_light() {
        setContent(darkTheme = false) { Screen(ready, notice = UndoNotice(UndoOutcome.Unknown, redo = false)) }
        composeTestRule.onNodeWithText("The website didn't answer, so this may or may not be undone. Check the list.").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun notSignedIn_light() = gate(HistoryGate.NOT_PAIRED, dark = false, "Not signed in to the website")

    @Test
    @Config(qualifiers = "+night")
    fun neverSynced_dark() = gate(HistoryGate.NEVER_SYNCED, dark = true, "Sync this phone first")

    @Test
    fun signedOutByWebsite_light() = gate(HistoryGate.SIGNED_OUT, dark = false, "Signed out by the website")

    @Test
    @Config(qualifiers = "+night")
    fun offlineNothingLoaded_dark() = gate(HistoryGate.OFFLINE, dark = true, "Can't reach the website")

    @Test
    fun oldWebsite_light() = gate(HistoryGate.OLD_SITE, dark = false, "The website doesn't keep a change history yet")

    @Test
    @Config(qualifiers = "+night")
    fun error_dark() = gate(HistoryGate.ERROR, dark = true, "Couldn't load the change history")

    @Test
    fun empty_light() {
        setContent(darkTheme = false) { Screen(ChangeHistoryUiState(gate = HistoryGate.READY)) }
        composeTestRule.onNodeWithText("Nothing yet").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun emptyFiltered_dark() {
        var cleared = 0
        setContent(darkTheme = true) { Screen(ChangeHistoryUiState(gate = HistoryGate.READY, filters = HistoryFilters(kind = "delete")), onClear = { cleared++ }) }
        composeTestRule.onNodeWithText("Show everything").performClick()
        assertEquals(1, cleared)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun transactionHistory_light() {
        setContent(darkTheme = false) { Screen(ready.copy(forTransaction = true, entries = entries.take(2), hasMore = false)) }
        composeTestRule.onNodeWithText("History").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun transactionHistory_dark() {
        setContent(darkTheme = true) { Screen(ready.copy(forTransaction = true, entries = entries.take(2), hasMore = false)) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun transactionNotSynced_light() = gate(HistoryGate.TX_NOT_SYNCED, dark = false, "This transaction hasn't synced to the website yet, so it has no history there.", forTransaction = true)

    @Test
    fun syncPageOpensIt_light() {
        var opened = 0
        setContent(darkTheme = false) { SyncPage { opened++ } }
        composeTestRule.onNodeWithText("Change history").performClick()
        assertEquals(1, opened)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun syncPageOpensIt_dark() {
        setContent(darkTheme = true) { SyncPage {} }
        composeTestRule.onNodeWithText("Change history").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun moved(dark: Boolean) {
        setContent(darkTheme = dark) { Screen(ChangeHistoryUiState(gate = HistoryGate.SIGNED_OUT, replacedBy = "Example Phone 10")) }
        composeTestRule.onNodeWithText("Signed in on Example Phone 10 now").assertIsDisplayed()
        composeTestRule.onNodeWithText("This phone keeps its data and no longer syncs.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Use this phone instead").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun movedToAnotherPhone_light() = moved(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun movedToAnotherPhone_dark() = moved(dark = true)

    private fun gate(gate: HistoryGate, dark: Boolean, title: String, forTransaction: Boolean = false) {
        setContent(darkTheme = dark) { Screen(ChangeHistoryUiState(gate = gate, errorCode = "http_500", forTransaction = forTransaction)) }
        composeTestRule.onNodeWithText(title).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Composable
    private fun SyncPage(onOpen: () -> Unit) = WebSyncScreenContent(
        status = WebSyncStatus(
            paired = true,
            serverUrl = "https://pennywise.example.test",
            deviceName = "Test phone",
            lastSyncAt = today.atTime(14, 5).toInstant(ZoneOffset.UTC).toEpochMilli(),
            accountEmail = "owner@example.test",
            signInMethod = "google",
        ),
        running = false,
        form = WebSyncFormState(),
        site = null,
        googleAvailable = true,
        defaultDeviceName = "Test phone",
        onNavigateBack = {},
        onCheckSite = {},
        onChangeSite = {},
        onSignIn = { _, _, _ -> },
        onGoogle = {},
        onPair = { _, _, _ -> },
        onSyncNow = {},
        onUnpair = {},
        onOpenHistory = onOpen,
    )

    @Composable
    private fun Screen(
        state: ChangeHistoryUiState,
        onUndo: (ActivityEntry, Boolean) -> Unit = { _, _ -> },
        onClear: () -> Unit = {},
        notice: UndoNotice? = null,
    ) =
        ChangeHistoryContent(
            state = state,
            notice = notice,
            onNoticeShown = {},
            onNavigateBack = {},
            onOpenSync = {},
            onSyncNow = {},
            onRetry = {},
            onLoadMore = {},
            onDevice = {},
            onKind = {},
            onHideSms = {},
            onClearFilters = onClear,
            onUndo = onUndo,
            today = today,
            zone = ZoneOffset.UTC,
        )

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
