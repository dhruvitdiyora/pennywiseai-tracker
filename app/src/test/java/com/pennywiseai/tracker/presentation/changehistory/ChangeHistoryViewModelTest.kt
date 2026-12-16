package com.pennywiseai.tracker.presentation.changehistory

import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.data.sync.ActivityPage
import com.pennywiseai.tracker.data.sync.ActivityQuery
import com.pennywiseai.tracker.data.sync.ChangeHistoryRepository
import com.pennywiseai.tracker.data.sync.HistoryAccess
import com.pennywiseai.tracker.data.sync.HistoryLoad
import com.pennywiseai.tracker.data.sync.UndoOutcome
import com.pennywiseai.tracker.data.sync.WebSyncRepository
import com.pennywiseai.tracker.data.sync.WebSyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Each state the Change history page shows, and what it keeps while the website can't be reached. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangeHistoryViewModelTest {
    private val history = mockk<ChangeHistoryRepository>()
    private val status = MutableStateFlow(WebSyncStatus(paired = true, lastSyncAt = 1L))
    private val webSync = mockk<WebSyncRepository>(relaxed = true) { every { status } returns this@ChangeHistoryViewModelTest.status }
    private val ready = HistoryAccess.Ready("https://pennywise.example.test", "d1")

    private fun e(id: Long, deviceId: String? = "d1", name: String? = "Test phone", undo: String = "available") =
        ActivityEntry(id = id, at = "2026-12-15T08:35:00.000Z", deviceId = deviceId, deviceName = name, kind = "change", action = "changed", tbl = "transactions", undo = undo)

    private fun page(vararg ids: Long, more: Boolean = false) =
        HistoryLoad.Loaded(ActivityPage(ids.map { e(it, deviceId = if (it % 2 == 0L) "d2" else "d1", name = if (it % 2 == 0L) "Other phone" else "Test phone") }, ids.lastOrNull(), more))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { history.access() } returns ready
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private var now = 1_000L

    private fun vm() = ChangeHistoryViewModel(history, webSync) { now }

    @Test
    fun `each gate the site or the sign-in gives`() = runTest {
        val cases = mapOf(
            HistoryLoad.Unavailable(HistoryAccess.NotPaired) to HistoryGate.NOT_PAIRED,
            HistoryLoad.Unavailable(HistoryAccess.NeverSynced) to HistoryGate.NEVER_SYNCED,
            HistoryLoad.Unavailable(HistoryAccess.SignedOut) to HistoryGate.SIGNED_OUT,
            HistoryLoad.Offline to HistoryGate.OFFLINE,
            HistoryLoad.OldSite to HistoryGate.OLD_SITE,
            HistoryLoad.Failed("http_500") to HistoryGate.ERROR,
            HistoryLoad.Loaded(ActivityPage()) to HistoryGate.READY,
        )
        for ((load, gate) in cases) {
            coEvery { history.load(any()) } returns load
            val vm = vm()
            vm.start(null)
            assertEquals(load.toString(), gate, vm.state.value.gate)
        }
    }

    @Test
    fun `offline after a page, the page stays with the time it loaded, and Undo is off`() = runTest {
        coEvery { history.load(any()) } returns page(3, 2, 1)
        val vm = vm()
        vm.start(null)
        assertTrue(vm.state.value.canUndo)

        // The site stops answering later: the time shown is still when the list loaded.
        now = 9_000L
        coEvery { history.load(any()) } returns HistoryLoad.Offline
        vm.refresh()

        val s = vm.state.value
        assertEquals(HistoryGate.READY, s.gate)
        assertEquals(listOf(3L, 2L, 1L), s.entries.map { it.id })
        assertTrue(s.offline)
        assertEquals(1_000L, s.loadedAt)
        assertFalse(s.canUndo)
        vm.undo(s.entries[0], redo = false)
        coVerify(exactly = 0) { history.undo(any(), any()) }
    }

    @Test
    fun `load more adds the next page, and devices come from what loaded`() = runTest {
        coEvery { history.load(match { it.before == null }) } returns page(5, 4, more = true)
        coEvery { history.load(match { it.before == 4L }) } returns page(3)
        val vm = vm()
        vm.start(null)
        vm.loadMore()

        val s = vm.state.value
        assertEquals(listOf(5L, 4L, 3L), s.entries.map { it.id })
        assertFalse(s.hasMore)
        assertEquals(listOf("d1", "d2"), s.devices.map { it.id })
        assertEquals("d1", s.thisDeviceId)
    }

    @Test
    fun `filters go to the site and clear in one tap`() = runTest {
        val asked = mutableListOf<ActivityQuery>()
        coEvery { history.load(capture(asked)) } returns HistoryLoad.Loaded(ActivityPage())
        val vm = vm()
        vm.start(null)
        vm.setDevice(ActivityQuery.WEB)
        vm.setKind("delete")
        vm.setHideSms(true)
        assertEquals(ActivityQuery(device = ActivityQuery.WEB, kind = "delete", hideSms = true), asked.last())
        assertTrue(vm.state.value.filters.any)
        vm.clearFilters()
        assertEquals(ActivityQuery(), asked.last())
    }

    @Test
    fun `one transaction's History asks only for that row, without filters`() = runTest {
        coEvery { history.transactionSyncId(7) } returns "s7"
        val asked = mutableListOf<ActivityQuery>()
        coEvery { history.load(capture(asked)) } returns HistoryLoad.Loaded(ActivityPage())
        val vm = vm()
        vm.start(7)
        assertEquals(ActivityQuery(tbl = "transactions", syncId = "s7"), asked.single())
        assertTrue(vm.state.value.forTransaction)
    }

    @Test
    fun `a transaction that hasn't synced says so`() = runTest {
        coEvery { history.transactionSyncId(7) } returns null
        val vm = vm()
        vm.start(7)
        assertEquals(HistoryGate.TX_NOT_SYNCED, vm.state.value.gate)
        coVerify(exactly = 0) { history.load(any()) }
    }

    @Test
    fun `undo reports what happened and reloads, a refusal keeps the site's words`() = runTest {
        coEvery { history.load(any()) } returns page(1)
        coEvery { history.undo(1, false) } returns UndoOutcome.Refused("The category was changed again since: it is “Travel” now. Undo that change first, or change it by hand.")
        val vm = vm()
        vm.start(null)
        vm.undo(vm.state.value.entries[0], redo = false)

        assertEquals(UndoNotice(UndoOutcome.Refused("The category was changed again since: it is “Travel” now. Undo that change first, or change it by hand."), redo = false), vm.notice.value)
        assertNull(vm.state.value.busyId)
        coVerify(exactly = 2) { history.load(any()) }
        vm.noticeShown()
        assertNull(vm.notice.value)
    }

    @Test
    fun `an undo with no answer says it isn't known, and reloads the list`() = runTest {
        coEvery { history.load(any()) } returns page(1)
        coEvery { history.undo(1, false) } returns UndoOutcome.Unknown
        val vm = vm()
        vm.start(null)
        vm.undo(vm.state.value.entries[0], redo = false)

        assertEquals(UndoNotice(UndoOutcome.Unknown, redo = false), vm.notice.value)
        coVerify(exactly = 2) { history.load(any()) }
        assertTrue(vm.state.value.canUndo)
    }

    @Test
    fun `signed out by the website while open`() = runTest {
        coEvery { history.load(any()) } returns page(1)
        val vm = vm()
        vm.start(null)
        status.value = status.value.copy(paired = false, revoked = true)
        assertEquals(HistoryGate.SIGNED_OUT, vm.state.value.gate)
        assertTrue(vm.state.value.entries.isEmpty())
    }

    @Test
    fun `changes waiting to sync show, and a first sync finishing loads the list`() = runTest {
        status.value = WebSyncStatus(paired = true, lastSyncAt = null, pending = 4)
        coEvery { history.load(any()) } returns HistoryLoad.Unavailable(HistoryAccess.NeverSynced)
        val vm = vm()
        vm.start(null)
        assertEquals(HistoryGate.NEVER_SYNCED, vm.state.value.gate)
        assertEquals(4, vm.state.value.pending)

        coEvery { history.load(any()) } returns page(1)
        status.value = WebSyncStatus(paired = true, lastSyncAt = 5L, pending = 0)
        assertEquals(HistoryGate.READY, vm.state.value.gate)
        assertEquals(0, vm.state.value.pending)
    }
}
