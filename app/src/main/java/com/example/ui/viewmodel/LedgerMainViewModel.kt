package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.CloudAuthManager
import com.example.cloud.CloudAuthResult
import com.example.cloud.CloudSyncBus
import com.example.cloud.CloudSyncState
import com.example.cloud.CloudSyncStatus
import com.example.cloud.FirestoreSyncRepository
import com.example.data.AdminProfile
import com.example.data.AuditLog
import com.example.data.Borrower
import com.example.data.FundingSource
import com.example.data.Installment
import com.example.data.LedgerBackupCodec
import com.example.data.LedgerBackupSnapshot
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.data.RestoreSummary
import com.example.data.RoomLedgerRepository
import com.example.domain.BiMonthlyRule
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.RepaymentFrequency
import com.example.notifications.PaymentAlertItem
import com.example.notifications.PaymentAlertScheduler
import com.example.notifications.SmartAlertPreferences
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateRelease
import com.example.update.AppUpdateUiState
import com.example.update.InstallLaunchResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LedgerUiState<out T> {
    data object Loading : LedgerUiState<Nothing>
    data class Success<T>(val data: T) : LedgerUiState<T>
    data class Error(val message: String) : LedgerUiState<Nothing>
}

data class SourceBreakdownItem(
    val source: FundingSource,
    val label: String,
    val principalCents: Long,
    val nativeInterestCents: Long = 0L,
    val sourcePaybackCents: Long = principalCents + nativeInterestCents,
    val myInterestCents: Long = 0L,
    val totalPayableCents: Long,
    val remainingCents: Long,
    val loanCount: Int,
    val fraction: Float,
)

data class PortfolioSummary(
    val totalCollectibleCents: Long = 0L,
    val activePrincipalCents: Long = 0L,
    val activeSourcePaybackCents: Long = 0L,
    val activeMyIncomeCents: Long = 0L,
    val totalMyIncomeCents: Long = 0L,
    val totalCollectedCents: Long = 0L,
    val totalAllPrincipalCents: Long = 0L,
    val totalAllSourcePaybackCents: Long = 0L,
    val totalAllLoansCents: Long = 0L,
    val activeLoanCount: Int = 0,
    val pendingVerdictCount: Int = 0,
    val sealedLoanCount: Int = 0,
    val overdueLoanCount: Int = 0,
    val upcomingDueLoans: List<Loan> = emptyList(),
    val sourceBreakdown: List<SourceBreakdownItem> = emptyList(),
)

data class LedgerHomeData(
    val adminProfile: AdminProfile? = null,
    val loans: List<Loan> = emptyList(),
    val borrowers: List<Borrower> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val allScheduledAlerts: List<PaymentAlertItem> = emptyList(),
    val urgentSevenDayAlerts: List<PaymentAlertItem> = emptyList(),
    val summary: PortfolioSummary = PortfolioSummary(),
)

private data class RawLedgerSnapshot(
    val profile: AdminProfile?,
    val loans: List<Loan>,
    val borrowers: List<Borrower>,
    val logs: List<AuditLog>,
    val openInstallments: List<Installment>,
)

class LedgerMainViewModel(
    private val appContext: Context,
    private val repository: RoomLedgerRepository,
) : ViewModel() {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cloudSyncRepo = FirestoreSyncRepository(appContext)
    private var autoSyncJob: Job? = null
    private var suppressAutoSync = false

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _alertPreferences = MutableStateFlow(PaymentAlertScheduler.loadPreferences(appContext))
    val alertPreferences: StateFlow<SmartAlertPreferences> = _alertPreferences.asStateFlow()

    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _isVerifyingUnlock = MutableStateFlow(false)
    val isVerifyingUnlock: StateFlow<Boolean> = _isVerifyingUnlock.asStateFlow()

    private val _unlockError = MutableStateFlow<String?>(null)
    val unlockError: StateFlow<String?> = _unlockError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _cloudState = MutableStateFlow(buildInitialCloudState())
    val cloudState: StateFlow<CloudSyncState> = _cloudState.asStateFlow()

    private val _updateRepo = MutableStateFlow(AppUpdateManager.loadRepo(appContext))
    val updateRepo: StateFlow<String> = _updateRepo.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        val current = _cloudState.value
        if (user == null) {
            autoSyncJob?.cancel()
            _cloudState.value = current.copy(
                isSignedIn = false,
                userEmail = null,
                displayName = null,
                status = CloudSyncStatus.SIGNED_OUT,
                pendingRestoreMeta = null,
            )
        } else {
            _cloudState.value = current.copy(
                isSignedIn = true,
                userEmail = user.email,
                displayName = user.displayName,
                status = if (current.status == CloudSyncStatus.SIGNED_OUT) {
                    if (current.lastSyncedAtMillis != null) CloudSyncStatus.SYNCED else CloudSyncStatus.IDLE
                } else {
                    current.status
                },
                lastError = null,
            )
        }
    }

    init {
        if (!prefs.getBoolean(KEY_DARK_THEME, true)) {
            prefs.edit().putBoolean(KEY_DARK_THEME, true).apply()
        }
        runCatching { Firebase.auth.addAuthStateListener(authStateListener) }
        viewModelScope.launch(Dispatchers.Default) {
            repository.ensureDefaultOwnerPasscode()
        }
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateManager.cleanupStaleApks(appContext)
        }
        viewModelScope.launch {
            CloudSyncBus.mutations.collect {
                scheduleDebouncedAutoSync()
            }
        }
        if (_cloudState.value.isSignedIn) {
            refreshCloudBackupMetaSilently()
        }
    }

    override fun onCleared() {
        autoSyncJob?.cancel()
        runCatching { Firebase.auth.removeAuthStateListener(authStateListener) }
        super.onCleared()
    }

    private fun buildInitialCloudState(): CloudSyncState {
        val user = CloudAuthManager.currentUser()
        val autoSync = prefs.getBoolean(KEY_CLOUD_AUTO_SYNC, true)
        val lastSynced = prefs.getLong(KEY_CLOUD_LAST_SYNCED, 0L).takeIf { it > 0L }
        return CloudSyncState(
            isSignedIn = user != null,
            userEmail = user?.email,
            displayName = user?.displayName,
            autoSyncEnabled = autoSync,
            status = when {
                user == null -> CloudSyncStatus.SIGNED_OUT
                lastSynced != null -> CloudSyncStatus.SYNCED
                else -> CloudSyncStatus.IDLE
            },
            lastSyncedAtMillis = lastSynced,
        )
    }

    fun attemptSilentCloudSignIn(activityContext: Context) {
        if (_cloudState.value.isSignedIn) return
        viewModelScope.launch {
            val result = CloudAuthManager.attemptAutoSignIn(activityContext)
            if (result is CloudAuthResult.SignedIn) {
                refreshCloudBackupMetaSilently()
            }
        }
    }

    fun handleCloudSignInResult(result: CloudAuthResult) {
        when (result) {
            is CloudAuthResult.SignedIn -> {
                _cloudState.value = _cloudState.value.copy(
                    isSignedIn = true,
                    userEmail = result.user.email,
                    displayName = result.user.displayName,
                    status = CloudSyncStatus.IDLE,
                    lastError = null,
                )
                _bannerMessage.value = "Signed in as ${result.user.email ?: "Google user"}."
                refreshCloudBackupMetaSilently()
            }
            CloudAuthResult.Cancelled -> Unit
            is CloudAuthResult.Error -> {
                _cloudState.value = _cloudState.value.copy(lastError = result.message)
                _bannerMessage.value = result.message
            }
        }
    }

    fun signOutCloud(context: Context) {
        viewModelScope.launch {
            autoSyncJob?.cancel()
            CloudAuthManager.signOut(context)
            _cloudState.value = _cloudState.value.copy(
                isSignedIn = false,
                userEmail = null,
                displayName = null,
                status = CloudSyncStatus.SIGNED_OUT,
                lastError = null,
                pendingRestoreMeta = null,
            )
            _bannerMessage.value = "Signed out of cloud backup. Local ledger is intact."
        }
    }

    fun setCloudAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLOUD_AUTO_SYNC, enabled).apply()
        _cloudState.value = _cloudState.value.copy(autoSyncEnabled = enabled)
        if (enabled && _cloudState.value.isSignedIn) {
            scheduleDebouncedAutoSync()
        }
        _bannerMessage.value = if (enabled) "Auto-sync enabled." else "Auto-sync paused. Manual backup still works."
    }

    private fun refreshCloudBackupMetaSilently() {
        viewModelScope.launch {
            val result = cloudSyncRepo.fetchCloudMeta()
            result.onSuccess { meta ->
                if (meta != null) {
                    val savedMillis = meta.lastBackupAtMillis.takeIf { it > 0L }
                    if (savedMillis != null) {
                        prefs.edit().putLong(KEY_CLOUD_LAST_SYNCED, savedMillis).apply()
                    }
                    _cloudState.value = _cloudState.value.copy(
                        lastSyncedAtMillis = savedMillis ?: _cloudState.value.lastSyncedAtMillis,
                        status = if (_cloudState.value.status == CloudSyncStatus.SYNCING) {
                            CloudSyncStatus.SYNCING
                        } else {
                            CloudSyncStatus.SYNCED
                        },
                        lastError = null,
                    )
                }
            }
        }
    }

    private fun scheduleDebouncedAutoSync() {
        if (suppressAutoSync) return
        val state = _cloudState.value
        if (!state.isSignedIn || !state.autoSyncEnabled) return
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            delay(AUTO_SYNC_DEBOUNCE_MILLIS)
            performCloudBackup(userInitiated = false)
        }
    }

    fun backupToCloudNow() {
        autoSyncJob?.cancel()
        viewModelScope.launch {
            performCloudBackup(userInitiated = true)
        }
    }

    private suspend fun performCloudBackup(userInitiated: Boolean) {
        if (!_cloudState.value.isSignedIn) {
            if (userInitiated) _bannerMessage.value = "Sign in with Google to back up to the cloud."
            return
        }
        _cloudState.value = _cloudState.value.copy(
            status = CloudSyncStatus.SYNCING,
            lastError = null,
        )
        val snapshot = try {
            withContext(Dispatchers.IO) {
                repository.readCurrentSnapshot()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Could not read local ledger for cloud backup."
            _cloudState.value = _cloudState.value.copy(status = CloudSyncStatus.ERROR, lastError = msg)
            if (userInitiated) _bannerMessage.value = msg
            return
        }

        val result = cloudSyncRepo.uploadBackupSnapshot(snapshot)
        result.onSuccess { meta ->
            prefs.edit().putLong(KEY_CLOUD_LAST_SYNCED, meta.lastBackupAtMillis).apply()
            _cloudState.value = _cloudState.value.copy(
                status = CloudSyncStatus.SYNCED,
                lastSyncedAtMillis = meta.lastBackupAtMillis,
                lastError = null,
            )
            if (userInitiated) {
                _bannerMessage.value = "Backed up ${meta.loanCount} loans & ${meta.borrowerCount} borrowers to cloud."
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Cloud backup failed."
            _cloudState.value = _cloudState.value.copy(
                status = CloudSyncStatus.ERROR,
                lastError = msg,
            )
            if (userInitiated) _bannerMessage.value = msg
        }
    }

    fun prepareCloudRestore() {
        if (!_cloudState.value.isSignedIn) {
            _bannerMessage.value = "Sign in with Google to restore from cloud."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = cloudSyncRepo.fetchCloudMeta()
            _isBusy.value = false
            result.onSuccess { meta ->
                if (meta == null) {
                    _bannerMessage.value = "No cloud backup found for this account yet."
                } else {
                    _cloudState.value = _cloudState.value.copy(
                        pendingRestoreMeta = meta,
                        lastError = null,
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Could not check cloud backup."
                _cloudState.value = _cloudState.value.copy(lastError = msg)
                _bannerMessage.value = msg
            }
        }
    }

    fun dismissCloudRestore() {
        _cloudState.value = _cloudState.value.copy(pendingRestoreMeta = null)
    }

    fun confirmCloudRestore() {
        viewModelScope.launch {
            _isBusy.value = true
            _cloudState.value = _cloudState.value.copy(
                pendingRestoreMeta = null,
                status = CloudSyncStatus.SYNCING,
                lastError = null,
            )
            val download = cloudSyncRepo.downloadBackupSnapshot()
            download.onSuccess { (meta, snapshot) ->
                suppressAutoSync = true
                val restoreResult = try {
                    withContext(Dispatchers.IO) {
                        repository.restoreLedgerFromCloud(snapshot)
                    }
                } finally {
                    suppressAutoSync = false
                }
                _isBusy.value = false
                restoreResult.onSuccess { summary ->
                    prefs.edit().putLong(KEY_CLOUD_LAST_SYNCED, meta.lastBackupAtMillis).apply()
                    _cloudState.value = _cloudState.value.copy(
                        status = CloudSyncStatus.SYNCED,
                        lastSyncedAtMillis = meta.lastBackupAtMillis,
                        lastError = null,
                    )
                    _bannerMessage.value = "Restored ${summary.loanCount} loans & ${summary.borrowerCount} borrowers from cloud. Proof photos stay local."
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not apply cloud backup locally."
                    _cloudState.value = _cloudState.value.copy(status = CloudSyncStatus.ERROR, lastError = msg)
                    _bannerMessage.value = msg
                }
            }.onFailure { err ->
                _isBusy.value = false
                val msg = err.localizedMessage ?: "Cloud restore failed."
                _cloudState.value = _cloudState.value.copy(status = CloudSyncStatus.ERROR, lastError = msg)
                _bannerMessage.value = msg
            }
        }
    }

    private val rawLedgerFlow = combine(
        repository.observeAdminProfile(),
        repository.observeLoans(),
        repository.observeBorrowers(),
        repository.observeAuditLogs(),
        repository.observeAllOpenInstallments(),
    ) { profile, loans, borrowers, logs, openInstallments ->
        RawLedgerSnapshot(
            profile = profile,
            loans = loans,
            borrowers = borrowers,
            logs = logs,
            openInstallments = openInstallments,
        )
    }

    val homeState: StateFlow<LedgerUiState<LedgerHomeData>> = combine(
        rawLedgerFlow,
        _alertPreferences,
    ) { raw, alertPrefs ->
        val today = LedgerDate.today()
        val allAlerts = PaymentAlertScheduler.buildAlertItems(raw.loans, raw.openInstallments, today)
        val urgentSevenDay = allAlerts.filter { it.daysUntilDue <= 7L }

        // Keep Android OS multi-tier smart notifications synchronized with active schedules & user toggles
        runCatching {
            PaymentAlertScheduler.syncAlerts(appContext, raw.loans, raw.openInstallments, alertPrefs)
        }

        LedgerHomeData(
            adminProfile = raw.profile,
            loans = raw.loans,
            borrowers = raw.borrowers,
            auditLogs = raw.logs,
            allScheduledAlerts = allAlerts,
            urgentSevenDayAlerts = urgentSevenDay,
            summary = computeSummary(raw.loans, today),
        )
    }
        .map<LedgerHomeData, LedgerUiState<LedgerHomeData>> { LedgerUiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(LedgerUiState.Error(error.localizedMessage ?: "Failed to load local ledger."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LedgerUiState.Loading,
        )

    fun toggleDarkTheme(@Suppress("UNUSED_PARAMETER") dark: Boolean) {
        _isDarkTheme.value = true
        prefs.edit().putBoolean(KEY_DARK_THEME, true).apply()
    }

    fun updateAlertPreferences(updated: SmartAlertPreferences) {
        PaymentAlertScheduler.savePreferences(appContext, updated)
        _alertPreferences.value = updated
        _bannerMessage.value = "Smart alert preferences updated."
    }

    fun clearUnlockError() {
        _unlockError.value = null
    }

    fun verifyUnlockPasscode(candidate: String) {
        viewModelScope.launch {
            _isVerifyingUnlock.value = true
            _unlockError.value = null
            val result = withContext(Dispatchers.Default) {
                repository.verifyOwnerPasscode(candidate)
            }
            _isVerifyingUnlock.value = false
            result.onSuccess { matched ->
                if (matched) {
                    _isUnlocked.value = true
                } else {
                    _unlockError.value = "Incorrect passcode."
                }
            }.onFailure { err ->
                _unlockError.value = err.localizedMessage ?: "Verification failed."
            }
        }
    }

    fun lockLedger() {
        _unlockError.value = null
        _isUnlocked.value = false
    }

    fun clearBannerMessage() {
        _bannerMessage.value = null
    }

    fun sendTestPaymentAlert() {
        val currentAlerts = (homeState.value as? LedgerUiState.Success)?.data?.urgentSevenDayAlerts.orEmpty()
        val posted = PaymentAlertScheduler.sendTestAlert(appContext, currentAlerts, _alertPreferences.value)
        _bannerMessage.value = if (posted) {
            "Smart test alert sent."
        } else {
            "Enable notification permission to receive Android alerts."
        }
    }

    fun saveUpdateRepo(rawRepo: String): Result<String> {
        val result = AppUpdateManager.saveRepo(appContext, rawRepo)
        result.onSuccess { saved ->
            _updateRepo.value = saved
            _updateState.value = AppUpdateUiState.Idle
            _bannerMessage.value = "Update source set to $saved."
        }
        return result
    }

    fun checkForAppUpdates() {
        val current = _updateState.value
        if (current is AppUpdateUiState.Checking || current is AppUpdateUiState.Downloading) return
        viewModelScope.launch {
            _updateState.value = AppUpdateUiState.Checking
            val result = AppUpdateManager.checkLatestRelease(appContext, _updateRepo.value)
            result.onSuccess { release ->
                if (release == null) {
                    AppUpdateManager.cleanupStaleApks(appContext)
                    _updateState.value = AppUpdateUiState.UpToDate(com.example.BuildConfig.VERSION_NAME)
                    _bannerMessage.value = "Sledger is up to date (v${com.example.BuildConfig.VERSION_NAME})."
                } else {
                    _updateState.value = AppUpdateUiState.UpdateAvailable(release)
                    _bannerMessage.value = "Update v${release.versionName} is available."
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Could not check for updates."
                _updateState.value = AppUpdateUiState.Error(msg)
                _bannerMessage.value = msg
            }
        }
    }

    fun downloadAndInstallUpdate(release: AppUpdateRelease) {
        if (_updateState.value is AppUpdateUiState.Downloading) return
        viewModelScope.launch {
            _updateState.value = AppUpdateUiState.Downloading(release, 0f)
            val result = AppUpdateManager.downloadReleaseApk(appContext, release) { progress ->
                _updateState.value = AppUpdateUiState.Downloading(release, progress)
            }
            result.onSuccess { apkFile ->
                _updateState.value = AppUpdateUiState.ReadyToInstall(release, apkFile)
                installReadyApk(apkFile, release)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to download update APK."
                _updateState.value = AppUpdateUiState.Error(msg)
                _bannerMessage.value = msg
            }
        }
    }

    fun installReadyApk(apkFile: java.io.File, release: AppUpdateRelease) {
        when (AppUpdateManager.launchApkInstaller(appContext, apkFile)) {
            InstallLaunchResult.LAUNCHED_INSTALLER -> {
                _updateState.value = AppUpdateUiState.ReadyToInstall(release, apkFile)
                _bannerMessage.value = "Installer opened. The APK auto-deletes once the update finishes."
            }
            InstallLaunchResult.NEEDS_PERMISSION -> {
                _updateState.value = AppUpdateUiState.ReadyToInstall(release, apkFile)
                _bannerMessage.value = "Allow installs from Sledger, then tap Install Update again."
            }
            InstallLaunchResult.SIGNATURE_CONFLICT -> {
                val msg = "Signing key differs from the installed app. Back up your ledger (Cloud or JSON), uninstall Sledger once, install v${release.versionName} from GitHub Releases, then restore."
                _updateState.value = AppUpdateUiState.Error(msg)
                _bannerMessage.value = msg
            }
            InstallLaunchResult.FILE_MISSING -> {
                _updateState.value = AppUpdateUiState.UpdateAvailable(release)
                _bannerMessage.value = "Downloaded APK was cleared. Tap Download & Install again."
            }
            InstallLaunchResult.FAILED -> {
                _updateState.value = AppUpdateUiState.Error("Could not launch Android installer.")
                _bannerMessage.value = "Could not launch Android installer."
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.IO) {
                repository.exportLedgerJson().mapCatching { json ->
                    val out = appContext.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open selected destination.")
                    out.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                }
            }
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = "JSON backup exported successfully."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to export backup."
            }
        }
    }

    fun readAndValidateBackupUri(
        uri: Uri,
        onResult: (Result<Pair<String, LedgerBackupSnapshot>>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val input = appContext.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not read selected file.")
                    val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val snapshot = LedgerBackupCodec.decode(text).getOrThrow()
                    text to snapshot
                }
            }
            _isBusy.value = false
            result.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Invalid backup JSON file."
            }
            onResult(result)
        }
    }

    fun restoreBackupWithPasscode(
        candidatePasscode: String,
        jsonText: String,
        onResult: (Result<RestoreSummary>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                repository.restoreLedgerFromJson(candidatePasscode, jsonText)
            }
            _isBusy.value = false
            result.onSuccess { summary ->
                _bannerMessage.value = "Restored ${summary.loanCount} loans & ${summary.borrowerCount} borrowers."
                scheduleDebouncedAutoSync()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Backup restore failed."
            }
            onResult(result)
        }
    }

    fun initializeMasterPasscode(passcode: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                repository.createAdminProfile(passcode)
            }
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = "Master Passcode saved."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save Master Passcode."
            }
            onResult(result)
        }
    }

    fun rotateMasterPasscode(
        currentProfile: AdminProfile,
        currentPasscode: String,
        newPasscode: String,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                repository.rotateMasterPasscode(currentProfile, currentPasscode, newPasscode)
            }
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = "Master Passcode updated."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not update Master Passcode."
            }
            onResult(result)
        }
    }

    fun saveBorrower(
        existingBorrowerId: String?,
        fullName: String,
        phoneNumber: String,
        notes: String,
        archived: Boolean = false,
        onComplete: (Result<Unit>) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (existingBorrowerId.isNullOrBlank()) {
                repository.createBorrower(fullName, phoneNumber, notes).map { Unit }
            } else {
                repository.updateBorrower(existingBorrowerId, fullName, phoneNumber, notes, archived)
            }
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = if (existingBorrowerId.isNullOrBlank()) "Borrower added." else "Borrower updated."
                scheduleDebouncedAutoSync()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save borrower."
            }
            onComplete(result)
        }
    }

    fun deleteBorrower(
        borrowerId: String,
        onComplete: (Result<Unit>) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteBorrowerKeepingLoans(borrowerId)
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = "Borrower deleted. Existing loan history was kept."
                scheduleDebouncedAutoSync()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not delete borrower."
            }
            onComplete(result)
        }
    }

    fun showLoanDeletedBanner() {
        _bannerMessage.value = "Loan deleted."
    }

    fun createLoan(
        existingBorrower: Borrower?,
        newBorrowerName: String,
        newBorrowerPhone: String,
        newBorrowerNotes: String,
        principalCents: Long,
        interestType: InterestType,
        interestRateBps: Int,
        durationMonths: Int,
        frequency: RepaymentFrequency,
        biMonthlyRule: BiMonthlyRule,
        disbursementDate: LedgerDate,
        lateFeeType: LateFeeType,
        lateFeeValue: Long,
        fundingSource: FundingSource,
        fundingSourceCustom: String,
        nativeInterestType: InterestType = InterestType.ZERO_INTEREST,
        nativeInterestRateBps: Int = 0,
        customDueDate: LedgerDate? = null,
        topUpSource: FundingSource? = null,
        topUpSourceCustom: String = "",
        topUpPrincipalCents: Long = 0L,
        myInterestCentsOverride: Long? = null,
        onCreated: (Result<String>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createLoanWithSchedule(
                existingBorrower = existingBorrower,
                newBorrowerName = newBorrowerName,
                newBorrowerPhone = newBorrowerPhone,
                newBorrowerNotes = newBorrowerNotes,
                principalCents = principalCents,
                interestType = interestType,
                interestRateBps = interestRateBps,
                durationMonths = durationMonths,
                frequency = frequency,
                biMonthlyRule = biMonthlyRule,
                disbursementDate = disbursementDate,
                lateFeeType = lateFeeType,
                lateFeeValue = lateFeeValue,
                fundingSource = fundingSource,
                fundingSourceCustom = fundingSourceCustom,
                nativeInterestType = nativeInterestType,
                nativeInterestRateBps = nativeInterestRateBps,
                customDueDate = customDueDate,
                topUpSource = topUpSource,
                topUpSourceCustom = topUpSourceCustom,
                topUpPrincipalCents = topUpPrincipalCents,
                myInterestCentsOverride = myInterestCentsOverride,
            )
            _isBusy.value = false
            result.onSuccess {
                _bannerMessage.value = "Loan recorded & 7-day payment alerts scheduled."
                scheduleDebouncedAutoSync()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not issue loan."
            }
            onCreated(result)
        }
    }

    private fun computeSummary(loans: List<Loan>, today: LedgerDate): PortfolioSummary {
        var totalCollectible = 0L
        var activePrincipal = 0L
        var activeSourcePayback = 0L
        var activeMyIncome = 0L
        var totalCollected = 0L
        var activeCount = 0
        var pendingCount = 0
        var sealedCount = 0
        var overdueCount = 0
        val upcoming = mutableListOf<Loan>()

        for (loan in loans) {
            totalCollected += loan.totalPaidCents
            when (loan.parsedStatus) {
                LoanStatus.ACTIVE -> {
                    activeCount++
                    totalCollectible += loan.remainingBalanceCents
                    activePrincipal += loan.principalCents
                    activeSourcePayback += loan.sourcePaybackCents
                    activeMyIncome += loan.effectiveMyInterestCents
                    if (loan.isOverdueOn(today)) {
                        overdueCount++
                        upcoming.add(loan)
                    } else {
                        val due = LedgerDate.parseOrNull(loan.nextDueDateIso)
                        if (due != null && today.daysUntil(due) in 0L..7L) {
                            upcoming.add(loan)
                        }
                    }
                }
                LoanStatus.PENDING_VERIFICATION -> {
                    pendingCount++
                    totalCollectible += loan.remainingBalanceCents
                    activePrincipal += loan.principalCents
                    activeSourcePayback += loan.sourcePaybackCents
                    activeMyIncome += loan.effectiveMyInterestCents
                }
                LoanStatus.CLOSED_PAID,
                LoanStatus.CLOSED_EARLY_SETTLEMENT,
                LoanStatus.CLOSED_FORGIVEN -> {
                    sealedCount++
                }
            }
        }

        val totalAllPrincipal = loans.sumOf { it.principalCents }
        val totalAllSourcePayback = loans.sumOf { it.sourcePaybackCents }
        val totalMyIncome = loans.sumOf { it.effectiveMyInterestCents }
        val totalAllLoans = loans.sumOf { it.totalDueWithFeesCents }

        data class SourceAcc(
            var principalCents: Long = 0L,
            var nativeInterestCents: Long = 0L,
            var myInterestCents: Long = 0L,
            var totalPayableCents: Long = 0L,
            var remainingCents: Long = 0L,
            val loanIds: MutableSet<String> = mutableSetOf(),
        )

        val buckets = LinkedHashMap<Pair<FundingSource, String>, SourceAcc>()
        listOf(
            FundingSource.SHOPEE_SPAYLATER,
            FundingSource.BILLEASE,
            FundingSource.SHOPEE_SLOAN,
            FundingSource.MY_WALLET,
            FundingSource.MY_SAVINGS,
        ).forEach { src ->
            buckets[src to src.displayLabel] = SourceAcc()
        }

        loans.forEach { loan ->
            val primaryKey = loan.parsedFundingSource to loan.fundingSourceLabel
            val primaryAcc = buckets.getOrPut(primaryKey) { SourceAcc() }
            primaryAcc.principalCents += loan.primaryPrincipalCents
            primaryAcc.nativeInterestCents += loan.nativeInterestCents
            primaryAcc.myInterestCents += loan.effectiveMyInterestCents
            primaryAcc.totalPayableCents += loan.totalDueWithFeesCents
            if (!loan.locked) {
                primaryAcc.remainingCents += loan.remainingBalanceCents
            }
            primaryAcc.loanIds.add(loan.id)

            if (loan.isSplitFunded) {
                val topUpSrc = loan.parsedTopUpSource
                val topUpLbl = loan.topUpSourceLabel
                if (topUpSrc != null && topUpLbl != null) {
                    val topUpKey = topUpSrc to topUpLbl
                    val topUpAcc = buckets.getOrPut(topUpKey) { SourceAcc() }
                    topUpAcc.principalCents += loan.topUpPrincipalCents
                    topUpAcc.loanIds.add(loan.id)
                }
            }
        }

        val hasCustomOthers = buckets.keys.any { it.first == FundingSource.OTHERS }
        if (!hasCustomOthers) {
            buckets[FundingSource.OTHERS to FundingSource.OTHERS.displayLabel] = SourceAcc()
        }

        val totalPortfolioSourceOut = buckets.values.sumOf { it.principalCents + it.nativeInterestCents }
        val groupedBySource = buckets.entries
            .map { (key, acc) ->
                val groupSourcePayback = acc.principalCents + acc.nativeInterestCents
                val share = if (totalPortfolioSourceOut > 0L) {
                    (groupSourcePayback.toFloat() / totalPortfolioSourceOut.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                SourceBreakdownItem(
                    source = key.first,
                    label = key.second,
                    principalCents = acc.principalCents,
                    nativeInterestCents = acc.nativeInterestCents,
                    sourcePaybackCents = groupSourcePayback,
                    myInterestCents = acc.myInterestCents,
                    totalPayableCents = acc.totalPayableCents,
                    remainingCents = acc.remainingCents,
                    loanCount = acc.loanIds.size,
                    fraction = share,
                )
            }
            .sortedWith(
                compareByDescending<SourceBreakdownItem> { it.sourcePaybackCents > 0L }
                    .thenByDescending { it.sourcePaybackCents }
                    .thenBy { it.source.ordinal }
                    .thenBy { it.label }
            )

        return PortfolioSummary(
            totalCollectibleCents = totalCollectible,
            activePrincipalCents = activePrincipal,
            activeSourcePaybackCents = activeSourcePayback,
            activeMyIncomeCents = activeMyIncome,
            totalMyIncomeCents = totalMyIncome,
            totalCollectedCents = totalCollected,
            totalAllPrincipalCents = totalAllPrincipal,
            totalAllSourcePaybackCents = totalAllSourcePayback,
            totalAllLoansCents = totalAllLoans,
            activeLoanCount = activeCount,
            pendingVerdictCount = pendingCount,
            sealedLoanCount = sealedCount,
            overdueLoanCount = overdueCount,
            upcomingDueLoans = upcoming.sortedBy { it.nextDueDateIso ?: "9999-12-31" },
            sourceBreakdown = groupedBySource,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val AUTO_SYNC_DEBOUNCE_MILLIS = 2000L
        const val PREFS_NAME = "sledger_prefs"
        const val KEY_DARK_THEME = "dark_theme_enabled"
        const val KEY_CLOUD_AUTO_SYNC = "cloud_auto_sync_enabled"
        const val KEY_CLOUD_LAST_SYNCED = "cloud_last_synced_millis"
    }
}
