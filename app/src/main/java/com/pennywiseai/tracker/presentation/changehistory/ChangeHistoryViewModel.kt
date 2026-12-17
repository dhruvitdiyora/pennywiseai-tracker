package com.pennywiseai.tracker.presentation.changehistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.data.sync.ActivityEntry
import com.pennywiseai.tracker.data.sync.ActivityQuery
import com.pennywiseai.tracker.data.sync.ChangeHistoryRepository
import com.pennywiseai.tracker.data.sync.HistoryAccess
import com.pennywiseai.tracker.data.sync.HistoryLoad
import com.pennywiseai.tracker.data.sync.UndoOutcome
import com.pennywiseai.tracker.data.sync.WebSyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the page shows instead of (or above) the list. */
internal enum class HistoryGate {
    LOADING,
    NOT_PAIRED,
    NEVER_SYNCED,

    /** The website signed this phone out (a 401, or unpaired there). */
    SIGNED_OUT,

    /** Couldn't reach the website and nothing was loaded yet. */
    OFFLINE,

    /** The website is from before the change history. */
    OLD_SITE,
    ERROR,

    /** A transaction's History, but the transaction hasn't synced to the website yet. */
    TX_NOT_SYNCED,
    READY,
}

internal data class HistoryFilters(val device: String? = null, val kind: String? = null, val hideSms: Boolean = false) {
    val any: Boolean get() = device != null || kind != null || hideSms
}

/** A device to filter by: its id ([ActivityQuery.WEB] for the website) and the name it had. */
internal data class DeviceChip(val id: String, val name: String?)

internal data class ChangeHistoryUiState(
    val gate: HistoryGate = HistoryGate.LOADING,
    val errorCode: String? = null,
    val entries: List<ActivityEntry> = emptyList(),
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** When [entries] last loaded from the website. */
    val loadedAt: Long? = null,
    /** The website can't be reached, and [entries] are what loaded at [loadedAt]: Undo is off. */
    val offline: Boolean = false,
    /** Changes on this phone waiting to sync. */
    val pending: Int = 0,
    val filters: HistoryFilters = HistoryFilters(),
    /** Devices seen in what loaded (the site gives no list), newest first. */
    val devices: List<DeviceChip> = emptyList(),
    /** One transaction's History: no filters. */
    val forTransaction: Boolean = false,
    /** The entry an Undo or Redo is working on. */
    val busyId: Long? = null,
    val thisDeviceId: String? = null,
    /** Signed out because the account moved to this phone (its name; empty when the site didn't say). */
    val replacedBy: String? = null,
) {
    val canUndo: Boolean get() = gate == HistoryGate.READY && !offline && busyId == null
}

/** What an Undo or Redo came to, for the message under the list. */
internal data class UndoNotice(val outcome: UndoOutcome, val redo: Boolean)

@HiltViewModel
internal class ChangeHistoryViewModel(
    private val history: ChangeHistoryRepository,
    private val webSync: WebSyncRepository,
    private val clock: () -> Long,
) : ViewModel() {
    @Inject constructor(history: ChangeHistoryRepository, webSync: WebSyncRepository) :
        this(history, webSync, System::currentTimeMillis)

    private val _state = MutableStateFlow(ChangeHistoryUiState())
    val state: StateFlow<ChangeHistoryUiState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<UndoNotice?>(null)
    val notice: StateFlow<UndoNotice?> = _notice.asStateFlow()

    private var started = false
    private var transactionSyncId: String? = null
    private var nextBefore: Long? = null
    private var loadJob: Job? = null
    private val seenDevices = LinkedHashMap<String, String?>()

    /** Opens the whole history, or with [transactionId] one transaction's. Once per screen. */
    fun start(transactionId: Long?) {
        if (started) return
        started = true
        _state.update { it.copy(forTransaction = transactionId != null) }
        viewModelScope.launch {
            webSync.status.map { it.pending }.distinctUntilChanged().collect { n -> _state.update { it.copy(pending = n) } }
        }
        viewModelScope.launch {
            // A first sync finishing, or the website signing this phone out, changes what can show.
            webSync.status.map { Triple(it.lastSyncAt != null, it.revoked, it.replacedBy) }.distinctUntilChanged().collect { (synced, revoked, by) ->
                val gate = _state.value.gate
                if (revoked) {
                    _state.update { it.copy(gate = HistoryGate.SIGNED_OUT, entries = emptyList(), offline = false, replacedBy = by) }
                } else if (synced && gate == HistoryGate.NEVER_SYNCED) {
                    refresh()
                }
            }
        }
        viewModelScope.launch {
            if (transactionId != null) {
                transactionSyncId = history.transactionSyncId(transactionId)
                if (transactionSyncId == null && history.access() is HistoryAccess.Ready) {
                    _state.update { it.copy(gate = HistoryGate.TX_NOT_SYNCED) }
                    return@launch
                }
            }
            refresh()
        }
    }

    fun refresh() = load(more = false)

    fun loadMore() {
        val s = _state.value
        if (s.hasMore && !s.loadingMore && !s.offline) load(more = true)
    }

    fun setDevice(id: String?) = setFilters(_state.value.filters.copy(device = id))

    fun setKind(kind: String?) = setFilters(_state.value.filters.copy(kind = kind))

    fun setHideSms(hide: Boolean) = setFilters(_state.value.filters.copy(hideSms = hide))

    fun clearFilters() = setFilters(HistoryFilters())

    private fun setFilters(filters: HistoryFilters) {
        if (filters == _state.value.filters) return
        _state.update { it.copy(filters = filters) }
        refresh()
    }

    fun syncNow() = webSync.syncNow()

    fun undo(entry: ActivityEntry, redo: Boolean) {
        if (!_state.value.canUndo) return
        _state.update { it.copy(busyId = entry.id) }
        viewModelScope.launch {
            val outcome = try {
                history.undo(entry.id, redo)
            } finally {
                _state.update { it.copy(busyId = null) }
            }
            _notice.value = UndoNotice(outcome, redo)
            when (outcome) {
                is UndoOutcome.Unavailable -> applyAccess(outcome.access)
                UndoOutcome.Offline -> Unit
                else -> refresh()
            }
        }
    }

    fun noticeShown() {
        _notice.value = null
    }

    private fun load(more: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val s = _state.value
            if (more) _state.update { it.copy(loadingMore = true) } else if (s.entries.isEmpty()) _state.update { it.copy(gate = HistoryGate.LOADING) }
            val query = ActivityQuery(
                before = if (more) nextBefore else null,
                device = s.filters.device.takeUnless { s.forTransaction },
                kind = s.filters.kind.takeUnless { s.forTransaction },
                hideSms = s.filters.hideSms && !s.forTransaction,
                tbl = transactionSyncId?.let { "transactions" },
                syncId = transactionSyncId,
            )
            when (val r = history.load(query)) {
                is HistoryLoad.Loaded -> {
                    nextBefore = r.page.nextBefore
                    for (e in r.page.entries) {
                        val id = e.deviceId ?: continue
                        if (id !in seenDevices || seenDevices[id] == null) seenDevices[id] = e.deviceName
                    }
                    val thisDevice = (history.access() as? HistoryAccess.Ready)?.deviceId
                    _state.update {
                        it.copy(
                            gate = HistoryGate.READY,
                            errorCode = null,
                            entries = if (more) (it.entries + r.page.entries).distinctBy { e -> e.id } else r.page.entries,
                            hasMore = r.page.hasMore && r.page.nextBefore != null,
                            loadingMore = false,
                            loadedAt = clock(),
                            offline = false,
                            devices = seenDevices.map { (id, name) -> DeviceChip(id, name) },
                            thisDeviceId = thisDevice,
                        )
                    }
                }
                HistoryLoad.Offline -> _state.update {
                    // The last page loaded stays, with when it loaded; Undo is off until the site answers.
                    if (it.entries.isNotEmpty() && it.gate == HistoryGate.READY) {
                        it.copy(offline = true, loadingMore = false)
                    } else {
                        it.copy(gate = HistoryGate.OFFLINE, loadingMore = false)
                    }
                }
                HistoryLoad.OldSite -> _state.update { it.copy(gate = HistoryGate.OLD_SITE, entries = emptyList(), loadingMore = false) }
                is HistoryLoad.Failed -> _state.update { it.copy(gate = HistoryGate.ERROR, errorCode = r.code, entries = emptyList(), loadingMore = false) }
                is HistoryLoad.Unavailable -> applyAccess(r.access)
            }
        }
    }

    private fun applyAccess(access: HistoryAccess) {
        val gate = when (access) {
            HistoryAccess.NotPaired -> HistoryGate.NOT_PAIRED
            HistoryAccess.NeverSynced -> HistoryGate.NEVER_SYNCED
            HistoryAccess.SignedOut -> HistoryGate.SIGNED_OUT
            is HistoryAccess.Ready -> return
        }
        _state.update { it.copy(gate = gate, entries = emptyList(), offline = false, loadingMore = false) }
    }
}
