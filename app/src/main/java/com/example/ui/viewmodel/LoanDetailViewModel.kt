package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.CloudSyncBus
import com.example.data.AdminProfile
import com.example.data.AuditLog
import com.example.data.Installment
import com.example.data.InstallmentPaymentResult
import com.example.data.Loan
import com.example.data.PaymentReceipt
import com.example.data.ProofImageStorage
import com.example.data.ReceiptExportEngine
import com.example.data.RoomLedgerRepository
import com.example.data.SmartPaymentResult
import com.example.data.VerdictType
import com.example.domain.SmartPaymentMode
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

data class CelebrationTrigger(
    val id: Long = System.nanoTime(),
    val isFullLoanComplete: Boolean = false,
)

data class LoanDetailData(
    val adminProfile: AdminProfile?,
    val loan: Loan?,
    val installments: List<Installment>,
    val loanAuditLogs: List<AuditLog>,
    val receipts: List<PaymentReceipt> = emptyList(),
)

class LoanDetailViewModel(
    private val appContext: Context,
    private val repository: RoomLedgerRepository,
    private val loanId: String,
) : ViewModel() {

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _celebrationEvent = MutableStateFlow<CelebrationTrigger?>(null)
    val celebrationEvent: StateFlow<CelebrationTrigger?> = _celebrationEvent.asStateFlow()

    val detailState: StateFlow<LedgerUiState<LoanDetailData>> = combine(
        repository.observeAdminProfile(),
        repository.observeLoan(loanId),
        repository.observeInstallments(loanId),
        repository.observeAuditLogs(),
        repository.observeReceiptsForLoan(loanId),
    ) { profile, loan, installments, logs, receipts ->
        LoanDetailData(
            adminProfile = profile,
            loan = loan,
            installments = installments,
            loanAuditLogs = logs.filter { it.loanId == loanId },
            receipts = receipts,
        )
    }
        .map<LoanDetailData, LedgerUiState<LoanDetailData>> { LedgerUiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(LedgerUiState.Error(error.localizedMessage ?: "Failed to load loan."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LedgerUiState.Loading,
        )

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearCelebration() {
        _celebrationEvent.value = null
    }

    fun initializeMasterPasscode(passcode: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = withContext(Dispatchers.Default) {
                repository.createAdminProfile(passcode)
            }
            _isMutating.value = false
            result.onSuccess {
                _feedbackMessage.value = "Master Passcode created. You may now sign the verdict."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to create Master Passcode."
            }
            onResult(result)
        }
    }

    fun recordSmartPayment(
        amountCents: Long,
        mode: SmartPaymentMode,
        note: String,
        proofUri: Uri,
        onResult: (Result<SmartPaymentResult>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val savedProof = withContext(Dispatchers.IO) {
                ProofImageStorage.saveProofFromUri(appContext, proofUri)
            }
            if (savedProof.isFailure) {
                _isMutating.value = false
                val err = savedProof.exceptionOrNull() ?: IllegalStateException("Could not save proof image.")
                _feedbackMessage.value = err.localizedMessage ?: "Could not save proof image."
                onResult(Result.failure(err))
                return@launch
            }
            val savedPath = savedProof.getOrThrow()
            val result = repository.recordSmartPayment(
                loanId = loanId,
                amountCents = amountCents,
                mode = mode,
                paymentNote = note,
                proofImagePath = savedPath,
            )
            _isMutating.value = false
            result.onSuccess { paymentResult ->
                withContext(Dispatchers.IO) { ProofImageStorage.deleteStagedFileIfNeeded(proofUri) }
                _feedbackMessage.value = paymentResult.feedbackSummary
                _celebrationEvent.value = CelebrationTrigger(
                    isFullLoanComplete = paymentResult.enteredPendingVerification,
                )
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                withContext(Dispatchers.IO) { ProofImageStorage.deleteProofFile(savedPath) }
                _feedbackMessage.value = err.localizedMessage ?: "Payment failed."
            }
            onResult(result)
        }
    }

    fun recordPayment(
        targetInstallment: Installment,
        paymentDeltaCents: Long,
        note: String,
        proofUri: Uri,
        onResult: (Result<InstallmentPaymentResult>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val savedProof = withContext(Dispatchers.IO) {
                ProofImageStorage.saveProofFromUri(appContext, proofUri)
            }
            if (savedProof.isFailure) {
                _isMutating.value = false
                val err = savedProof.exceptionOrNull() ?: IllegalStateException("Could not save proof image.")
                _feedbackMessage.value = err.localizedMessage ?: "Could not save proof image."
                onResult(Result.failure(err))
                return@launch
            }
            val savedPath = savedProof.getOrThrow()
            val result = repository.recordInstallmentPayment(
                loanId = loanId,
                targetInstallmentId = targetInstallment.id,
                paymentDeltaCents = paymentDeltaCents,
                paymentNote = note,
                proofImagePath = savedPath,
            )
            _isMutating.value = false
            result.onSuccess { payResult ->
                withContext(Dispatchers.IO) { ProofImageStorage.deleteStagedFileIfNeeded(proofUri) }
                _feedbackMessage.value = if (payResult.enteredPendingVerification) {
                    "All installments cleared — enter Seal PIN to lock loan."
                } else {
                    "Payment logged on #${targetInstallment.sequenceNumber} · Receipt ${payResult.receipt.receiptNumber}."
                }
                _celebrationEvent.value = CelebrationTrigger(isFullLoanComplete = payResult.enteredPendingVerification)
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                withContext(Dispatchers.IO) { ProofImageStorage.deleteProofFile(savedPath) }
                _feedbackMessage.value = err.localizedMessage ?: "Payment failed."
            }
            onResult(result)
        }
    }

    fun downloadReceiptPng(
        receipt: PaymentReceipt,
        onResult: (Result<String>) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = withContext(Dispatchers.IO) {
                ReceiptExportEngine.downloadReceiptPng(appContext, receipt)
            }
            _isMutating.value = false
            result.onSuccess { msg ->
                _feedbackMessage.value = msg
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save receipt image."
            }
            onResult(result)
        }
    }

    fun prepareShareReceiptImage(
        receipt: PaymentReceipt,
        onReady: (Result<Uri>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = withContext(Dispatchers.IO) {
                ReceiptExportEngine.createShareableReceiptPngUri(appContext, receipt)
            }
            _isMutating.value = false
            result.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not prepare receipt PNG."
            }
            onReady(result)
        }
    }

    fun updateLateFee(
        targetInstallment: Installment,
        newLateFeeCents: Long,
        reason: String,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateInstallmentLateFee(
                loanId = loanId,
                targetInstallmentId = targetInstallment.id,
                newLateFeeCents = newLateFeeCents,
                reason = reason,
            )
            _isMutating.value = false
            result.onSuccess {
                _feedbackMessage.value = if (newLateFeeCents == 0L) "Late fee waived." else "Late fee applied."
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Late fee update failed."
            }
            onResult(result)
        }
    }

    fun initiatePendingVerdict(
        verdictType: VerdictType,
        proposedSettlementCents: Long,
        note: String,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.enterPendingVerification(
                loanId = loanId,
                verdictType = verdictType,
                proposedSettlementCents = proposedSettlementCents,
                note = note,
            )
            _isMutating.value = false
            result.onSuccess {
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not initiate verdict."
            }
            onResult(result)
        }
    }

    fun sealWithMasterPasscode(
        adminProfile: AdminProfile,
        candidatePasscode: String,
        verdictType: VerdictType,
        finalSettlementCents: Long,
        verdictNote: String,
        onResult: (Result<String>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = withContext(Dispatchers.Default) {
                repository.sealLoanWithMasterPasscode(
                    adminProfile = adminProfile,
                    candidatePasscode = candidatePasscode,
                    loanId = loanId,
                    verdictType = verdictType,
                    finalSettlementCents = finalSettlementCents,
                    verdictNote = verdictNote,
                )
            }
            _isMutating.value = false
            result.onSuccess {
                _feedbackMessage.value = "Loan verified and permanently sealed."
                _celebrationEvent.value = CelebrationTrigger(isFullLoanComplete = true)
                CloudSyncBus.notifyLocalMutation()
            }
            onResult(result)
        }
    }

    fun appendPostCloseAdjustment(
        loan: Loan,
        adjustmentDeltaCents: Long,
        reason: String,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.appendPostCloseAdjustment(
                loan = loan,
                adjustmentDeltaCents = adjustmentDeltaCents,
                reason = reason,
            )
            _isMutating.value = false
            result.onSuccess {
                _feedbackMessage.value = "Adjustment appended to audit log."
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Adjustment failed."
            }
            onResult(result)
        }
    }

    fun deleteLoan(onDeleted: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteLoan(loanId)
            _isMutating.value = false
            result.onSuccess {
                CloudSyncBus.notifyLocalMutation()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete loan."
            }
            onDeleted(result)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
