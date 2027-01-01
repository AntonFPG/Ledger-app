package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

    init {
        if (!prefs.getBoolean(KEY_DARK_THEME, true)) {
            prefs.edit().putBoolean(KEY_DARK_THEME, true).apply()
        }
        viewModelScope.launch(Dispatchers.Default) {
            repository.ensureDefaultOwnerPasscode()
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
        const val PREFS_NAME = "sledger_prefs"
        const val KEY_DARK_THEME = "dark_theme_enabled"
    }
}
