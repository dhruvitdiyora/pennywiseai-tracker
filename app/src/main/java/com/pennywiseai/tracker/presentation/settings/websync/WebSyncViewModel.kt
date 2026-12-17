package com.pennywiseai.tracker.presentation.settings.websync

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.sync.PairResult
import com.pennywiseai.tracker.data.sync.SiteCheck
import com.pennywiseai.tracker.data.sync.TakeoverInfo
import com.pennywiseai.tracker.data.sync.WebSyncRepository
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

/** The sign-in form's progress and its last answer. */
data class WebSyncFormState(
    val busy: Boolean = false,
    @StringRes val message: Int? = null,
    val messageIsError: Boolean = false,
)

/**
 * The website the person typed, and how it lets this phone in. [googleClientId] is the site's
 * public web client id when it has Google sign-in on; [codeOnly] is a site from before
 * sign-in on the phone.
 */
data class WebSyncSite(
    val url: String,
    val password: Boolean = true,
    val googleClientId: String? = null,
    val codeOnly: Boolean = false,
)

@HiltViewModel
class WebSyncViewModel @Inject constructor(
    private val repository: WebSyncRepository,
) : ViewModel() {
    val status: StateFlow<WebSyncStatus> =
        repository.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WebSyncStatus())

    val running: StateFlow<Boolean> =
        repository.running().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _form = MutableStateFlow(WebSyncFormState())
    val form: StateFlow<WebSyncFormState> = _form.asStateFlow()

    private val _site = MutableStateFlow<WebSyncSite?>(null)
    val site: StateFlow<WebSyncSite?> = _site.asStateFlow()

    /** The takeover sheet: which phone is signed in, and what happens to this phone's data. */
    private val _takeover = MutableStateFlow<TakeoverInfo?>(null)
    val takeover: StateFlow<TakeoverInfo?> = _takeover.asStateFlow()

    /** False on the F-Droid build: no Google code in it. */
    val googleAvailable: Boolean get() = repository.googleSignInAvailable

    /** What the name field starts with: the phone's model, e.g. "Pixel 8". */
    val defaultDeviceName: String = Build.MODEL.orEmpty().trim().ifEmpty { "Phone" }

    /** Reads what the website offers (its `/api/sync/config`), then shows the matching sign-in. */
    fun checkSite(url: String) = work {
        when (val r = repository.checkSite(url)) {
            is SiteCheck.Ready -> {
                _site.value = WebSyncSite(r.url, password = r.password, googleClientId = r.googleClientId)
                WebSyncFormState()
            }
            is SiteCheck.CodeOnly -> {
                _site.value = WebSyncSite(r.url, password = false, codeOnly = true)
                WebSyncFormState()
            }
            SiteCheck.BadUrl -> error(R.string.web_sync_error_url)
            SiteCheck.Unreachable -> error(R.string.web_sync_error_try_later)
        }
    }

    fun changeSite() {
        _site.value = null
        _form.value = WebSyncFormState()
    }

    fun signIn(email: String, password: String, deviceName: String) {
        val site = _site.value ?: return
        work { answer(repository.signIn(site.url, email, password, deviceName), signedIn = true) }
    }

    /** [activityContext]: the screen's Activity, over which Android shows Google's account sheet. */
    fun signInWithGoogle(activityContext: Context, deviceName: String) {
        val site = _site.value ?: return
        val clientId = site.googleClientId ?: return
        work { answer(repository.signInWithGoogle(activityContext, site.url, clientId, deviceName), signedIn = true) }
    }

    fun pair(url: String, code: String, deviceName: String) = work { answer(repository.pair(url, code, deviceName)) }

    /** Continue on the sheet: a backup first when this phone's data is replaced, then the sign-in that takes over. */
    fun confirmTakeover() = work {
        val result = repository.confirmTakeover()
        _takeover.value = null // the sheet stays up, busy, until the answer is in
        answer(result, signedIn = true)
    }

    /** Cancel on the sheet: nothing changes anywhere. */
    fun cancelTakeover() {
        if (_form.value.busy) return
        repository.cancelTakeover()
        _takeover.value = null
    }

    /** "Use this phone instead" on a phone another one signed out: the same sign-in, on the same website. */
    fun useThisPhone(url: String) = checkSite(url)

    fun dismissReplaceNote() {
        viewModelScope.launch { repository.dismissReplaceNote() }
    }

    fun syncNow() = repository.syncNow()

    fun unpair() = work {
        repository.unpair()
        _site.value = null
        WebSyncFormState()
    }

    fun clearMessage() = _form.update { it.copy(message = null) }

    private fun work(block: suspend () -> WebSyncFormState) {
        if (_form.value.busy) return
        _form.value = WebSyncFormState(busy = true)
        viewModelScope.launch { _form.value = block() }
    }

    private fun answer(result: PairResult, signedIn: Boolean = false): WebSyncFormState = when (result) {
        PairResult.Paired -> WebSyncFormState(message = if (signedIn) R.string.web_sync_signed_in_message else R.string.web_sync_paired_message)
        is PairResult.Confirm -> {
            _takeover.value = result.info
            WebSyncFormState()
        }
        PairResult.BackupFailed -> error(R.string.web_sync_error_backup_failed)
        PairResult.BadUrl -> error(R.string.web_sync_error_url)
        PairResult.BadCode -> error(R.string.web_sync_error_code)
        PairResult.CodeRefused -> error(R.string.web_sync_error_code_refused)
        PairResult.TooManyPhones -> error(R.string.web_sync_error_too_many)
        PairResult.TryLater -> error(R.string.web_sync_error_try_later)
        PairResult.Failed -> error(R.string.web_sync_error_failed)
        PairResult.WrongPassword -> error(R.string.web_sync_error_wrong_password)
        PairResult.BadEmail -> error(R.string.web_sync_error_email)
        PairResult.RateLimited -> error(R.string.web_sync_error_rate_limited)
        PairResult.NeedsInvite -> error(R.string.web_sync_error_needs_invite)
        PairResult.GoogleRefused -> error(R.string.web_sync_error_google_refused)
        PairResult.GoogleCancelled -> WebSyncFormState()
        PairResult.NoGoogleAccount -> error(R.string.web_sync_error_no_google_account)
        PairResult.GoogleNotConfigured -> error(R.string.web_sync_error_google_not_configured)
    }

    private fun error(@StringRes message: Int) = WebSyncFormState(message = message, messageIsError = true)
}
