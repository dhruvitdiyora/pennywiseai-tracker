package com.pennywiseai.tracker.presentation.trash

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.domain.usecase.RestoreTransactionUseCase
import com.pennywiseai.tracker.domain.usecase.TrashRefusal
import com.pennywiseai.tracker.domain.usecase.TrashRestoreResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the Trash shows: the deleted rows that match the search, and the ones picked. */
data class TrashUiState(
    val loading: Boolean = true,
    val rows: List<TransactionEntity> = emptyList(),
    /** Rows in the Trash before the search. */
    val total: Int = 0,
    val query: String = "",
    val selected: Set<Long> = emptySet(),
    val busy: Boolean = false,
) {
    val selecting: Boolean get() = selected.isNotEmpty()
}

/** The word after a restore: how many came back, how many stayed and why (the first reason). */
data class TrashNotice(val restored: Int, val kept: Int, val reason: TrashRefusal?, val failed: Boolean = false) {
    companion object {
        fun of(result: TrashRestoreResult) = TrashNotice(
            restored = result.restored.size,
            kept = result.refused.size,
            reason = result.refused.values.firstOrNull(),
        )
    }
}

@HiltViewModel
class TrashViewModel @Inject constructor(
    transactions: TransactionRepository,
    private val restoreTransaction: RestoreTransactionUseCase,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow(emptySet<Long>())
    private val busy = MutableStateFlow(false)

    private val _notice = MutableStateFlow<TrashNotice?>(null)
    val notice: StateFlow<TrashNotice?> = _notice.asStateFlow()

    val state: StateFlow<TrashUiState> = combine(transactions.observeTrash(), query, selected, busy) { all, q, picked, working ->
        val ids = all.mapTo(HashSet()) { it.id }
        TrashUiState(
            loading = false,
            rows = all.filter { matches(it, q) },
            total = all.size,
            query = q,
            // A row restored elsewhere (a sync) drops out of the selection.
            selected = picked.filterTo(LinkedHashSet()) { it in ids },
            busy = working,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    fun search(text: String) {
        query.value = text
    }

    fun toggle(id: Long) {
        selected.value = if (id in selected.value) selected.value - id else selected.value + id
    }

    fun selectAll() {
        selected.value = state.value.rows.mapTo(LinkedHashSet()) { it.id }
    }

    fun clearSelection() {
        selected.value = emptySet()
    }

    fun restore(ids: Collection<Long>) {
        if (ids.isEmpty() || busy.value) return
        viewModelScope.launch {
            busy.value = true
            _notice.value = try {
                TrashNotice.of(restoreTransaction.fromTrash(ids.toList()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TrashNotice(restored = 0, kept = ids.size, reason = null, failed = true)
            }
            selected.value = selected.value - ids.toSet()
            busy.value = false
            com.pennywiseai.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
        }
    }

    fun noticeShown() {
        _notice.value = null
    }

    internal companion object {
        /** The search: merchant, category, note or amount, any case. */
        fun matches(row: TransactionEntity, query: String): Boolean {
            val q = query.trim()
            if (q.isEmpty()) return true
            return row.merchantName.contains(q, ignoreCase = true) ||
                row.category.contains(q, ignoreCase = true) ||
                row.description?.contains(q, ignoreCase = true) == true ||
                row.amount.toPlainString().contains(q)
        }
    }
}
