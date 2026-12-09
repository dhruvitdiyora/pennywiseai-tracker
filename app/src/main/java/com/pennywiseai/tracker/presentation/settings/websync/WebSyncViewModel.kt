package com.pennywiseai.tracker.presentation.settings.websync

import android.os.Build
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.sync.PairResult
import com.pennywiseai.tracker.data.sync.WebSyncRepository
import com.pennywiseai.tracker.data.sync.WebSyncScheduler
import com.pennywiseai.tracker.data.sync.WebSyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The pairing form's progress and its last answer. */
data class WebSyncFormState(
    val busy: Boolean = false,
    @StringRes val message: Int? = null,
    val messageIsError: Boolean = false,
)

@HiltViewModel
class WebSyncViewModel @Inject constructor(
    private val repository: WebSyncRepository,
    scheduler: WebSyncScheduler,
) : ViewModel() {
    val status: StateFlow<WebSyncStatus> =
        repository.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WebSyncStatus())

    val running: StateFlow<Boolean> =
        scheduler.running().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _form = MutableStateFlow(WebSyncFormState())
    val form: StateFlow<WebSyncFormState> = _form.asStateFlow()

    /** What the name field starts with: the phone's model, e.g. "Pixel 8". */
    val defaultDeviceName: String = Build.MODEL.orEmpty().trim().ifEmpty { "Phone" }

    fun pair(url: String, code: String, deviceName: String) {
        if (_form.value.busy) return
        _form.value = WebSyncFormState(busy = true)
        viewModelScope.launch {
            val result = repository.pair(url, code, deviceName)
            _form.value = when (result) {
                PairResult.Paired -> WebSyncFormState(message = R.string.web_sync_paired_message)
                PairResult.BadUrl -> error(R.string.web_sync_error_url)
                PairResult.BadCode -> error(R.string.web_sync_error_code)
                PairResult.CodeRefused -> error(R.string.web_sync_error_code_refused)
                PairResult.TooManyPhones -> error(R.string.web_sync_error_too_many)
                PairResult.TryLater -> error(R.string.web_sync_error_try_later)
                PairResult.Failed -> error(R.string.web_sync_error_failed)
            }
        }
    }

    fun syncNow() = repository.syncNow()

    fun unpair() {
        if (_form.value.busy) return
        _form.value = WebSyncFormState(busy = true)
        viewModelScope.launch {
            repository.unpair()
            _form.value = WebSyncFormState()
        }
    }

    fun clearMessage() = _form.update { it.copy(message = null) }

    private fun error(@StringRes message: Int) = WebSyncFormState(message = message, messageIsError = true)
}
