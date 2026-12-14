package com.pennywiseai.tracker.presentation.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.backup.BackupImporter
import com.pennywiseai.tracker.data.backup.ImportResult
import com.pennywiseai.tracker.data.backup.ImportStrategy
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.preferences.OnboardingProgress
import com.pennywiseai.tracker.data.preferences.UserPreferences
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.presentation.settings.BackupPassphrasePrompt
import com.pennywiseai.tracker.ui.UiText
import com.pennywiseai.tracker.ui.components.AvatarHelper
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.CurrencyUtils
import com.pennywiseai.tracker.worker.OptimizedSmsReaderWorker
import com.pennywiseai.tracker.worker.SmsScanManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale
import javax.inject.Inject

/**
 * The currency of the first [countries] entry (ISO 3166 region, best guess first) that
 * resolves to a [supported] currency, else the app-wide default base currency.
 */
internal fun detectCurrency(countries: List<String?>, supported: Collection<String>): String =
    countries.firstNotNullOfOrNull { country ->
        // Blank/unknown regions throw; regions without a currency (e.g. AQ) return null.
        runCatching { Currency.getInstance(Locale("", country.orEmpty().uppercase()))?.currencyCode }
            .getOrNull()?.takeIf { it in supported }
    } ?: UserPreferences().baseCurrency

enum class OnBoardingStep {
    WELCOME,
    PROFILE,
    PERMISSIONS,
    BACKGROUND_ACCESS,
    SMS_SCAN,
    ACCOUNT_SETUP
}

data class OnBoardingUiState(
    val currentStep: OnBoardingStep = OnBoardingStep.WELCOME,
    val userName: String = "",
    val selectedAvatarIndex: Int = 0,
    val profileImageUri: Uri? = null,
    val selectedBackgroundColor: Int = 0,
    val selectedCurrency: String = "INR",
    /** True once the user changes the pre-selected currency; a guess left as is stays overridable. */
    val currencyPicked: Boolean = false,
    val smsPermissionGranted: Boolean = false,
    val smsPermissionSkipped: Boolean = false,
    val isScanning: Boolean = false,
    val scanTotal: Int = 0,
    val scanProcessed: Int = 0,
    val scanParsed: Int = 0,
    val scanSaved: Int = 0,
    val scanTimeElapsed: Long = 0L,
    val scanEstimatedRemaining: Long = 0L,
    val scanCompleted: Boolean = false,
    val accounts: List<AccountBalanceEntity> = emptyList(),
    val selectedAccountKey: String? = null,
    val isCompleting: Boolean = false,
    val isRestoring: Boolean = false,
    /** An encrypted backup waiting for its passphrase. */
    val restorePrompt: BackupPassphrasePrompt? = null,
    val restoreError: UiText? = null
) {
    /** Back (the on-screen arrow and system Back) returns a step; on the first step it leaves the app. */
    val canGoBack: Boolean get() = currentStep != OnBoardingStep.WELCOME && !isScanning && !isRestoring
}

@HiltViewModel
class OnBoardingViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val smsScanManager: SmsScanManager,
    private val accountBalanceRepository: AccountBalanceRepository,
    private val transactionRepository: TransactionRepository,
    private val backupImporter: BackupImporter,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    val currencies = CurrencyUtils.sortCurrencies(CurrencyUtils.getAllSupportedCurrencies())

    private val _uiState = MutableStateFlow(OnBoardingUiState(selectedCurrency = detectCurrency()))
    val uiState: StateFlow<OnBoardingUiState> = _uiState.asStateFlow()

    // Above init: resuming onboarding reads it.
    val backgroundColors = listOf(
        0xFFDC8A78.toInt(), // Rosewater
        0xFFDD7878.toInt(), // Flamingo
        0xFFEA76CB.toInt(), // Pink
        0xFF8839EF.toInt(), // Mauve
        0xFFD20F39.toInt(), // Red
        0xFFFE640B.toInt(), // Peach
        0xFFDF8E1D.toInt(), // Yellow
        0xFF40A02B.toInt(), // Green
        0xFF179299.toInt(), // Teal
        0xFF04A5E5.toInt(), // Sky
        0xFF209FB5.toInt(), // Sapphire
        0xFF1E66F5.toInt(), // Blue
        0xFF7287FD.toInt(), // Lavender
        0xFF6C6F85.toInt(), // Subtext0
        0xFF8C8FA1.toInt(), // Overlay1
        0xFFACB0BE.toInt()  // Overlay2
    )

    init {
        resumeOnboarding()
    }

    /**
     * A kill mid-onboarding (e.g. Back during the scan) reopens at the step it was on with the
     * name kept. The scan is a WorkManager job, so from the scan step on we re-attach to it.
     */
    private fun resumeOnboarding() {
        viewModelScope.launch {
            val progress = userPreferencesRepository.getOnboardingProgress() ?: return@launch
            val smsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
            val step = resumeStep(progress.step, smsGranted)
            _uiState.update { it.restoredFrom(progress, step, smsGranted, backgroundColors) }
            if (step >= OnBoardingStep.SMS_SCAN) {
                observeScanProgress()
                if (smsGranted) {
                    // A scan killed with the app is rescheduled: it is still running, not done.
                    val pending = WorkManager.getInstance(context)
                        .getWorkInfosForUniqueWorkFlow(OptimizedSmsReaderWorker.WORK_NAME)
                        .first().any { !it.state.isFinished }
                    // A pending job is shown as scanning by the observer (ENQUEUED below), so
                    // this snapshot never writes over a state the observer already finished.
                    if (!pending) applyStoredTransactions()
                }
                loadAccounts()
            }
        }
    }

    /** Persists the step and name; the name is only written on step changes, not per keystroke. */
    private fun saveProgress() {
        val state = _uiState.value
        viewModelScope.launch {
            userPreferencesRepository.saveOnboardingProgress(state.toProgress(backgroundColors))
        }
    }

    /** What is already stored counts as found, even when this run's scan added nothing new. */
    private suspend fun applyStoredTransactions() {
        val stored = transactionRepository.observeActiveTransactionCount().first()
        _uiState.update { it.withStoredTransactions(stored) }
    }

    val avatarDrawables = AvatarHelper.avatarDrawables

    fun updateUserName(name: String) {
        _uiState.update { it.copy(userName = name) }
    }

    fun selectAvatar(index: Int) {
        _uiState.update { it.copy(selectedAvatarIndex = index, profileImageUri = null) }
    }

    fun selectProfileImage(uri: Uri) {
        viewModelScope.launch {
            val savedUri = saveImageToInternalStorage(uri)
            _uiState.update { it.copy(profileImageUri = savedUri ?: uri, selectedAvatarIndex = -1) }
        }
    }

    private suspend fun saveImageToInternalStorage(sourceUri: Uri): Uri? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(sourceUri) ?: return@withContext null
            val file = File(context.filesDir, "profile_image.jpg")
            file.outputStream().use { output -> inputStream.use { input -> input.copyTo(output) } }
            file.toUri()
        } catch (_: Exception) {
            null
        }
    }

    fun selectBackgroundColor(colorIndex: Int) {
        _uiState.update { it.copy(selectedBackgroundColor = colorIndex) }
    }

    fun selectCurrency(currency: String) {
        _uiState.update { it.copy(selectedCurrency = currency, currencyPicked = true) }
    }

    /** Pre-selects the SIM country's currency, then the network country's, then the device locale's. */
    private fun detectCurrency(): String {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return detectCurrency(
            countries = listOf(telephony?.simCountryIso, telephony?.networkCountryIso, Locale.getDefault().country),
            supported = currencies
        )
    }

    /**
     * Restores a backup before any scan, then goes on to the SMS step with the backup's profile
     * filled in; a later scan starts where the backup's last one ended. Nothing here is the
     * user's own yet, so rows an earlier scan stored are replaced, never merged with.
     */
    fun restoreBackup(uri: Uri, passphrase: CharArray? = null) {
        if (_uiState.value.isRestoring) {
            passphrase?.fill('\u0000')
            return
        }
        _uiState.update { it.copy(isRestoring = true, restorePrompt = null, restoreError = null) }
        val job = viewModelScope.launch {
            try {
                smsScanManager.stopScan()
                when (val result = backupImporter.importBackup(uri, ImportStrategy.REPLACE_ALL, passphrase)) {
                    ImportResult.PassphraseRequired, ImportResult.WrongPassphrase -> _uiState.update {
                        it.copy(
                            restorePrompt = BackupPassphrasePrompt(
                                uri,
                                wrongPassphrase = result == ImportResult.WrongPassphrase,
                                attempt = ++restoreAttempt,
                                strategy = ImportStrategy.REPLACE_ALL
                            )
                        )
                    }
                    is ImportResult.Error -> _uiState.update {
                        it.copy(
                            restoreError = result.userMessageRes?.let { id -> UiText.Res(id) }
                                ?: UiText.Res(R.string.settings_import_failed, listOf(result.message))
                        )
                    }
                    is ImportResult.Success -> onRestored()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(restoreError = UiText.Res(R.string.settings_import_error, listOf("${e.message}"))) }
            }
        }
        // On completion, not in a finally: a job cancelled before it starts never runs its body.
        job.invokeOnCompletion {
            passphrase?.fill('\u0000')
            _uiState.update { it.copy(isRestoring = false) }
        }
    }

    private var restoreAttempt = 0

    fun cancelRestorePrompt() {
        _uiState.update { it.copy(restorePrompt = null) }
    }

    private suspend fun onRestored() {
        val restored = userPreferencesRepository.userPreferences.first()
        // The restored switches only saved; schedule what they turn on.
        com.pennywiseai.tracker.worker.DailySummaryWorker.sync(context, userPreferencesRepository.dailySummaryEnabled.first())
        com.pennywiseai.tracker.worker.WeeklySummaryWorker.sync(context, userPreferencesRepository.weeklySummaryEnabled.first())
        _uiState.update { it.withRestoredProfile(restored, backgroundColors) }
        loadAccounts()
        // A backup without a name still needs one.
        navigateToStep(if (_uiState.value.userName.isBlank()) OnBoardingStep.PROFILE else OnBoardingStep.PERMISSIONS)
    }

    fun onSmsPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                smsPermissionGranted = granted,
                smsPermissionSkipped = !granted
            )
        }
        // Granted from the dialog or app settings: move on rather than wait for Continue.
        if (granted && _uiState.value.currentStep == OnBoardingStep.PERMISSIONS) goToNextStep()
    }

    fun skipSmsPermission() {
        _uiState.update { it.copy(smsPermissionSkipped = true) }
    }

    fun navigateToStep(step: OnBoardingStep) {
        _uiState.update { it.copy(currentStep = step) }
        saveProgress()
    }

    fun goToNextStep() {
        val currentStep = _uiState.value.currentStep
        val nextStep = when (currentStep) {
            OnBoardingStep.WELCOME -> OnBoardingStep.PROFILE
            OnBoardingStep.PROFILE -> OnBoardingStep.PERMISSIONS
            OnBoardingStep.PERMISSIONS -> {
                if (_uiState.value.smsPermissionGranted) {
                    OnBoardingStep.BACKGROUND_ACCESS
                } else {
                    // Skip the SMS-only steps if permissions not granted
                    OnBoardingStep.ACCOUNT_SETUP
                }
            }
            OnBoardingStep.BACKGROUND_ACCESS -> OnBoardingStep.SMS_SCAN
            OnBoardingStep.SMS_SCAN -> OnBoardingStep.ACCOUNT_SETUP
            OnBoardingStep.ACCOUNT_SETUP -> OnBoardingStep.ACCOUNT_SETUP // Already last
        }
        _uiState.update { it.copy(currentStep = nextStep) }
        saveProgress()
    }

    fun goToPreviousStep() {
        val currentStep = _uiState.value.currentStep
        val previousStep = when (currentStep) {
            OnBoardingStep.WELCOME -> OnBoardingStep.WELCOME
            OnBoardingStep.PROFILE -> OnBoardingStep.WELCOME
            OnBoardingStep.PERMISSIONS -> OnBoardingStep.PROFILE
            OnBoardingStep.BACKGROUND_ACCESS -> OnBoardingStep.PERMISSIONS
            OnBoardingStep.SMS_SCAN -> OnBoardingStep.BACKGROUND_ACCESS
            OnBoardingStep.ACCOUNT_SETUP -> {
                if (_uiState.value.smsPermissionGranted) {
                    OnBoardingStep.SMS_SCAN
                } else {
                    OnBoardingStep.PERMISSIONS
                }
            }
        }
        _uiState.update { it.copy(currentStep = previousStep) }
        saveProgress()
    }

    fun startSmsScan() {
        smsScanManager.startSmsLoggingScan()
        _uiState.update { it.copy(isScanning = true, scanCompleted = false) }
        observeScanProgress()
    }

    private fun observeScanProgress() {
        val workManager = WorkManager.getInstance(context)
        viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkLiveData(OptimizedSmsReaderWorker.WORK_NAME)
                .asFlow()
                .collect { workInfos ->
                    val workInfo = workInfos.firstOrNull() ?: return@collect

                    val progress = workInfo.progress
                    val total = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_TOTAL, 0)
                    val processed = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_PROCESSED, 0)
                    val parsed = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_PARSED, 0)
                    val saved = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_SAVED, 0)
                    val elapsed = progress.getLong(OptimizedSmsReaderWorker.PROGRESS_TIME_ELAPSED, 0L)
                    val remaining = progress.getLong(OptimizedSmsReaderWorker.PROGRESS_ESTIMATED_TIME_REMAINING, 0L)

                    when (workInfo.state) {
                        WorkInfo.State.RUNNING -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = true,
                                    scanTotal = total,
                                    scanProcessed = processed,
                                    scanParsed = parsed,
                                    scanSaved = saved,
                                    scanTimeElapsed = elapsed,
                                    scanEstimatedRemaining = remaining
                                )
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            // `progress` is already empty once the work has
                            // finished, so fall back to the last counts seen
                            // while it ran — never to zero.
                            _uiState.update { it.completedWith(workInfo.outputData) }
                            applyStoredTransactions()
                            loadAccounts()
                        }
                        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                            _uiState.update {
                                it.copy(isScanning = false, scanCompleted = true)
                            }
                            applyStoredTransactions()
                            loadAccounts()
                        }
                        else -> {
                            // ENQUEUED, BLOCKED: queued (or rescheduled after a kill) counts as running.
                            _uiState.update { it.copy(isScanning = true, scanCompleted = false) }
                        }
                    }
                }
        }
    }

    fun loadAccounts() {
        viewModelScope.launch {
            val accounts = accountBalanceRepository.getAllLatestBalances().first()
                .filter { !it.isLiability && it.balance != BigDecimal.ZERO }
            _uiState.update { state ->
                state.copy(
                    accounts = accounts,
                    selectedAccountKey = if (accounts.size == 1) {
                        "${accounts[0].bankName}_${accounts[0].accountLast4}"
                    } else {
                        state.selectedAccountKey
                    }
                )
            }
        }
    }

    fun selectAccount(accountKey: String) {
        _uiState.update { it.copy(selectedAccountKey = accountKey) }
    }

    fun completeOnboarding(onComplete: () -> Unit) {
        _uiState.update { it.copy(isCompleting = true) }
        viewModelScope.launch {
            val state = _uiState.value
            userPreferencesRepository.updateUserName(state.userName.trim())
            if (state.profileImageUri != null) {
                userPreferencesRepository.updateProfileImageUri(state.profileImageUri.toString())
            } else if (state.selectedAvatarIndex in avatarDrawables.indices) {
                userPreferencesRepository.updateProfileImageUri("avatar://${state.selectedAvatarIndex}")
            }
            if (state.selectedBackgroundColor >= 0 && state.selectedBackgroundColor < backgroundColors.size) {
                userPreferencesRepository.updateProfileBackgroundColor(backgroundColors[state.selectedBackgroundColor])
            }
            if (state.selectedAccountKey != null) {
                userPreferencesRepository.updateMainAccountKey(state.selectedAccountKey)
            }
            if (state.currencyPicked) {
                // An explicit pick: the main account doesn't override it.
                userPreferencesRepository.updateBaseCurrency(state.selectedCurrency)
            } else {
                // The pre-selection is a SIM/locale guess; the main account's currency is
                // real data. SMS-tracked accounts fall back to the bank parser's currency
                // (their stored value may be the INR default even for a non-INR bank).
                val mainAccount = state.accounts.firstOrNull {
                    "${it.bankName}_${it.accountLast4}" == state.selectedAccountKey
                }
                val currency = mainAccount?.let {
                    CurrencyFormatter.resolveAccountCurrency(
                        sourceType = it.sourceType,
                        storedCurrency = it.currency,
                        bankName = it.bankName
                    )
                } ?: state.selectedCurrency
                // Won't override a currency the user explicitly picked in Settings.
                userPreferencesRepository.applyMainAccountCurrency(currency)
            }
            // A widget added before onboarding finished holds the ₹ default.
            com.pennywiseai.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
            // Onboarding already scanned: Home's "tap here to scan" hint would teach a step done.
            if (state.scanCompleted) userPreferencesRepository.markScanTutorialShown()
            userPreferencesRepository.updateHasCompletedOnboarding(true, freshInstall = true)
            _uiState.update { it.copy(isCompleting = false) }
            onComplete()
        }
    }
}

/**
 * The state once the scan has finished. Reads the worker's output, falling back
 * to the last counts seen while it ran — `progress` is already empty by then, so
 * falling back to 0 would report "No transactions found" after a full import.
 */
internal fun OnBoardingUiState.completedWith(out: Data): OnBoardingUiState = copy(
    isScanning = false,
    scanCompleted = true,
    scanTotal = out.getInt(OptimizedSmsReaderWorker.PROGRESS_TOTAL, scanTotal),
    scanProcessed = out.getInt(OptimizedSmsReaderWorker.PROGRESS_PROCESSED, scanProcessed),
    scanParsed = out.getInt(OptimizedSmsReaderWorker.PROGRESS_PARSED, scanParsed),
    scanSaved = out.getInt(OptimizedSmsReaderWorker.PROGRESS_SAVED, scanSaved)
)

/** The backup's profile, currency and main account, so finishing setup writes them back unchanged. */
internal fun OnBoardingUiState.withRestoredProfile(
    restored: UserPreferences,
    backgroundColors: List<Int>
): OnBoardingUiState {
    val avatar = restored.profileImageUri?.removePrefix("avatar://")?.toIntOrNull()
    return copy(
        userName = restored.userName.takeIf { it != UserPreferences().userName }.orEmpty().ifEmpty { userName },
        selectedAvatarIndex = avatar ?: selectedAvatarIndex,
        profileImageUri = if (avatar != null) null else profileImageUri,
        selectedBackgroundColor = backgroundColors.indexOf(restored.profileBackgroundColor).takeIf { it >= 0 }
            ?: selectedBackgroundColor,
        selectedCurrency = restored.baseCurrency,
        currencyPicked = true,
        selectedAccountKey = restored.mainAccountKey ?: selectedAccountKey
    )
}

/**
 * The step to reopen at for a saved step name. Steps from the background-access step on
 * need the SMS permission; without it the user is sent back to ask for it again.
 */
internal fun resumeStep(saved: String, smsGranted: Boolean): OnBoardingStep {
    val step = OnBoardingStep.entries.firstOrNull { it.name == saved } ?: return OnBoardingStep.WELCOME
    val needsSms = step == OnBoardingStep.BACKGROUND_ACCESS || step == OnBoardingStep.SMS_SCAN
    return if (needsSms && !smsGranted) OnBoardingStep.PERMISSIONS else step
}

/**
 * What a finished scan shows: the transactions stored, when that is more than this run
 * inserted (a resumed or repeated scan only counts its own inserts, and one that added
 * nothing new is not "No transactions found"). Left alone while a scan is running.
 */
internal fun OnBoardingUiState.withStoredTransactions(stored: Int): OnBoardingUiState =
    if (isScanning || stored <= scanSaved) {
        this
    } else {
        copy(
            scanCompleted = true,
            scanSaved = stored,
            scanTotal = maxOf(scanTotal, stored)
        )
    }

/** The choices to keep across a kill, in the forms onboarding finally writes them. */
internal fun OnBoardingUiState.toProgress(backgroundColors: List<Int>) = OnboardingProgress(
    step = currentStep.name,
    name = userName.trim(),
    profileImageUri = profileImageUri?.toString() ?: "avatar://$selectedAvatarIndex".takeIf { selectedAvatarIndex >= 0 },
    backgroundColor = backgroundColors.getOrNull(selectedBackgroundColor),
    pickedCurrency = selectedCurrency.takeIf { currencyPicked }
)

/**
 * This state with [progress] put back: step, name, avatar or photo, background colour and an
 * explicitly picked currency (so Finish saves it, not the default). Typing before the restore
 * lands wins over the stored name; an unpicked currency stays the fresh guess.
 */
internal fun OnBoardingUiState.restoredFrom(
    progress: OnboardingProgress,
    step: OnBoardingStep,
    smsGranted: Boolean,
    backgroundColors: List<Int>
): OnBoardingUiState {
    val avatar = progress.profileImageUri?.takeIf { it.startsWith("avatar://") }
        ?.removePrefix("avatar://")?.toIntOrNull()
    return copy(
        currentStep = step,
        userName = userName.ifEmpty { progress.name },
        smsPermissionGranted = smsGranted,
        selectedAvatarIndex = when {
            avatar != null -> avatar
            progress.profileImageUri != null -> -1
            else -> selectedAvatarIndex
        },
        profileImageUri = if (avatar == null) progress.profileImageUri?.toUri() else null,
        selectedBackgroundColor = backgroundColors.indexOf(progress.backgroundColor).takeIf { it >= 0 }
            ?: selectedBackgroundColor,
        // A currency picked before the restore landed wins, like a name typed before it.
        selectedCurrency = if (currencyPicked) selectedCurrency else progress.pickedCurrency ?: selectedCurrency,
        currencyPicked = progress.pickedCurrency != null || currencyPicked
    )
}
