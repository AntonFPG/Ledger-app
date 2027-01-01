package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.domain.BiMonthlyRule
import com.example.domain.CurrencyFormatter
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.PasscodeCryptoEngine
import com.example.domain.PaymentAllocator
import com.example.domain.RepaymentFrequency
import com.example.domain.ScheduleGenerator
import com.example.domain.SmartPaymentMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID

data class SmartPaymentResult(
    val appliedAmountCents: Long,
    val enteredPendingVerification: Boolean,
    val totalPaidAfterCents: Long,
    val feedbackSummary: String,
    val receipt: PaymentReceipt,
)

data class InstallmentPaymentResult(
    val enteredPendingVerification: Boolean,
    val totalPaidAfterCents: Long,
    val receipt: PaymentReceipt,
)

class RoomLedgerRepository(
    private val database: InkLedgerDatabase,
) {
    private val dao: LedgerDao = database.ledgerDao()

    constructor(context: Context) : this(InkLedgerDatabase.getInstance(context.applicationContext))

    fun observeAdminProfile(): Flow<AdminProfile?> = dao.observeAdminProfile()

    fun observeBorrowers(): Flow<List<Borrower>> = dao.observeBorrowers()

    fun observeLoans(): Flow<List<Loan>> = dao.observeLoans()

    fun observeLoan(loanId: String): Flow<Loan?> = dao.observeLoan(loanId)

    fun observeInstallments(loanId: String): Flow<List<Installment>> = dao.observeInstallments(loanId)

    fun observeAllOpenInstallments(): Flow<List<Installment>> = dao.observeAllOpenInstallments()

    fun observeAuditLogs(): Flow<List<AuditLog>> = dao.observeAuditLogs()

    fun observeReceiptsForLoan(loanId: String): Flow<List<PaymentReceipt>> = dao.observeReceiptsForLoan(loanId)

    suspend fun ensureDefaultOwnerPasscode(): Result<AdminProfile> = runSafe {
        initPasscodeMutex.withLock {
            val existing = dao.getAdminProfile()
            if (existing != null) return@withLock existing
            val now = System.currentTimeMillis()
            val hashed = PasscodeCryptoEngine.createPasscodeHash(DEFAULT_OWNER_PASSCODE)
            val created = AdminProfile(
                id = "admin_profile",
                displayName = "Owner",
                currencyCode = "PHP",
                passcodeHash = hashed.hashBase64,
                passcodeSalt = hashed.saltBase64,
                kdfIterations = hashed.iterations,
                passcodeUpdatedAtMillis = now,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            dao.upsertAdminProfile(created)
            created
        }
    }

    suspend fun verifyOwnerPasscode(candidatePasscode: String): Result<Boolean> = runSafe {
        val profile = ensureDefaultOwnerPasscode().getOrThrow()
        PasscodeCryptoEngine.verifyPasscode(
            candidatePasscode = candidatePasscode,
            storedHashBase64 = profile.passcodeHash,
            storedSaltBase64 = profile.passcodeSalt,
            iterations = profile.kdfIterations,
        )
    }

    suspend fun createAdminProfile(passcode: String): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        val hashed = PasscodeCryptoEngine.createPasscodeHash(passcode)
        database.withTransaction {
            dao.upsertAdminProfile(
                AdminProfile(
                    id = "admin_profile",
                    displayName = "Owner",
                    currencyCode = "PHP",
                    passcodeHash = hashed.hashBase64,
                    passcodeSalt = hashed.saltBase64,
                    kdfIterations = hashed.iterations,
                    passcodeUpdatedAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            )
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    actionType = AuditActionType.PASSCODE_UPDATED.name,
                    amountCents = 0L,
                    summary = "Master Passcode initialized (PBKDF2-HMAC-SHA256).",
                    createdAtMillis = now,
                )
            )
        }
    }

    suspend fun rotateMasterPasscode(
        currentProfile: AdminProfile,
        currentPasscode: String,
        newPasscode: String,
    ): Result<Unit> = runSafe {
        val verified = PasscodeCryptoEngine.verifyPasscode(
            candidatePasscode = currentPasscode,
            storedHashBase64 = currentProfile.passcodeHash,
            storedSaltBase64 = currentProfile.passcodeSalt,
            iterations = currentProfile.kdfIterations,
        )
        require(verified) { "Current Master Passcode is incorrect." }
        val now = System.currentTimeMillis()
        val hashed = PasscodeCryptoEngine.createPasscodeHash(newPasscode)
        database.withTransaction {
            dao.upsertAdminProfile(
                currentProfile.copy(
                    passcodeHash = hashed.hashBase64,
                    passcodeSalt = hashed.saltBase64,
                    kdfIterations = hashed.iterations,
                    passcodeUpdatedAtMillis = now,
                    updatedAtMillis = now,
                )
            )
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    actionType = AuditActionType.PASSCODE_UPDATED.name,
                    amountCents = 0L,
                    summary = "Master Passcode rotated with fresh cryptographic salt.",
                    createdAtMillis = now,
                )
            )
        }
    }

    suspend fun createBorrower(
        fullName: String,
        phoneNumber: String,
        notes: String,
    ): Result<String> = runSafe {
        val cleanName = fullName.trim().take(120)
        require(cleanName.isNotEmpty()) { "Borrower name is required." }
        val now = System.currentTimeMillis()
        val id = newId("brw")
        dao.insertBorrower(
            Borrower(
                id = id,
                fullName = cleanName,
                phoneNumber = phoneNumber.trim().take(40),
                notes = notes.trim().take(500),
                archived = false,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
        id
    }

    suspend fun updateBorrower(
        borrowerId: String,
        fullName: String,
        phoneNumber: String,
        notes: String,
        archived: Boolean,
    ): Result<Unit> = runSafe {
        val existing = dao.getBorrowerById(borrowerId)
            ?: throw IllegalStateException("Borrower not found.")
        val cleanName = fullName.trim().take(120)
        require(cleanName.isNotEmpty()) { "Borrower name is required." }
        dao.updateBorrower(
            existing.copy(
                fullName = cleanName,
                phoneNumber = phoneNumber.trim().take(40),
                notes = notes.trim().take(500),
                archived = archived,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteBorrowerKeepingLoans(borrowerId: String): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existing = dao.getBorrowerById(borrowerId)
                ?: throw IllegalStateException("Borrower not found.")
            dao.deleteBorrowerById(borrowerId)
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = null,
                    borrowerName = existing.fullName,
                    actionType = AuditActionType.BORROWER_DELETED.name,
                    amountCents = 0L,
                    summary = "Deleted borrower ${existing.fullName} from directory (loan history preserved).",
                    createdAtMillis = now,
                )
            )
        }
    }

    suspend fun deleteLoan(loanId: String): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        var proofPathsToDelete: List<String> = emptyList()
        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            proofPathsToDelete = dao.getReceiptsForLoan(loanId).map { it.proofImagePath }
            dao.deleteReceiptsForLoan(loanId)
            dao.deleteInstallmentsForLoan(loanId)
            dao.deleteLoanById(loanId)
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = null,
                    borrowerName = loan.borrowerName,
                    actionType = AuditActionType.LOAN_DELETED.name,
                    amountCents = -loan.principalCents,
                    summary = "Deleted loan for ${loan.borrowerName} (${CurrencyFormatter.formatPhp(loan.principalCents)} via ${loan.fundingSourceLabel}).",
                    createdAtMillis = now,
                )
            )
        }
        proofPathsToDelete.forEach { ProofImageStorage.deleteProofFile(it) }
    }

    suspend fun createLoanWithSchedule(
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
        fundingSource: FundingSource = FundingSource.MY_WALLET,
        fundingSourceCustom: String = "",
        nativeInterestType: InterestType = InterestType.ZERO_INTEREST,
        nativeInterestRateBps: Int = 0,
        customDueDate: LedgerDate? = null,
        topUpSource: FundingSource? = null,
        topUpSourceCustom: String = "",
        topUpPrincipalCents: Long = 0L,
        myInterestCentsOverride: Long? = null,
    ): Result<String> = runSafe {
        require(principalCents > 0L) { "Principal amount must be greater than ₱0.00." }
        val isSplit = topUpPrincipalCents > 0L
        if (isSplit) {
            require(topUpSource != null) { "Please select a top-up funding source." }
            require(topUpPrincipalCents < principalCents) {
                "Top-up amount must be less than total principal."
            }
        }
        val cleanTopUpCustom = if (isSplit && topUpSource == FundingSource.OTHERS) {
            topUpSourceCustom.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)
        } else {
            ""
        }
        if (isSplit && topUpSource == FundingSource.OTHERS) {
            require(cleanTopUpCustom.isNotEmpty()) {
                "Please specify the top-up funding source (max 20 characters)."
            }
        }
        val effectiveTopUpLabel = if (isSplit && topUpSource != null) {
            if (topUpSource == FundingSource.OTHERS) cleanTopUpCustom else topUpSource.displayLabel
        } else {
            null
        }
        val isShortTerm = durationMonths == 0 || frequency == RepaymentFrequency.ONE_TIME
        val effectiveDurationMonths = if (isShortTerm) 0 else durationMonths
        val effectiveFrequency = if (isShortTerm) RepaymentFrequency.ONE_TIME else frequency
        if (isShortTerm) {
            val dueDate = requireNotNull(customDueDate) { "Please pick a due date for loans under 1 month." }
            val termDays = disbursementDate.daysUntil(dueDate)
            require(termDays in ScheduleGenerator.MIN_SHORT_TERM_DAYS..ScheduleGenerator.MAX_SHORT_TERM_DAYS) {
                "Custom date range must be between 1 and 30 days."
            }
        } else {
            require(effectiveDurationMonths in 1..6) { "Duration must be between 1 and 6 months." }
        }
        require(interestRateBps in 0..100_000) { "Interest rate out of range." }
        require(nativeInterestRateBps in 0..100_000) { "Native interest rate out of range." }
        require(lateFeeValue in 0L..100_000_000L) { "Late fee value out of range." }
        val cleanCustomSource = if (fundingSource == FundingSource.OTHERS) {
            fundingSourceCustom.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)
        } else {
            ""
        }
        if (fundingSource == FundingSource.OTHERS) {
            require(cleanCustomSource.isNotEmpty()) { "Please specify the funding source (max 20 characters)." }
        }
        val effectiveSourceLabel = if (fundingSource == FundingSource.OTHERS) {
            cleanCustomSource
        } else {
            fundingSource.displayLabel
        }

        val effectiveBiRule = if (effectiveFrequency == RepaymentFrequency.BI_MONTHLY) {
            if (biMonthlyRule == BiMonthlyRule.NONE) BiMonthlyRule.FIXED_15_END else biMonthlyRule
        } else {
            BiMonthlyRule.NONE
        }

        val schedule = ScheduleGenerator.generate(
            principalCents = principalCents,
            interestType = interestType,
            interestRateBps = interestRateBps,
            durationMonths = effectiveDurationMonths,
            frequency = effectiveFrequency,
            biMonthlyRule = effectiveBiRule,
            disbursementDate = disbursementDate,
            nativeInterestType = nativeInterestType,
            nativeInterestRateBps = nativeInterestRateBps,
            customDueDate = if (isShortTerm) customDueDate else null,
            topUpPrincipalCents = if (isSplit) topUpPrincipalCents else 0L,
            myInterestCentsOverride = myInterestCentsOverride,
        )

        val now = System.currentTimeMillis()
        val loanId = newId("loan")

        database.withTransaction {
            val borrowerId: String
            val borrowerName: String

            if (existingBorrower != null && existingBorrower.id.isNotBlank()) {
                borrowerId = existingBorrower.id
                borrowerName = existingBorrower.fullName.trim().take(120)
            } else {
                val cleanName = newBorrowerName.trim().take(120)
                require(cleanName.isNotEmpty()) { "Please select or enter a borrower name." }
                borrowerId = newId("brw")
                borrowerName = cleanName
                dao.insertBorrower(
                    Borrower(
                        id = borrowerId,
                        fullName = cleanName,
                        phoneNumber = newBorrowerPhone.trim().take(40),
                        notes = newBorrowerNotes.trim().take(500),
                        archived = false,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    )
                )
            }

            val firstInst = schedule.installments.first()
            dao.insertLoan(
                Loan(
                    id = loanId,
                    borrowerId = borrowerId,
                    borrowerName = borrowerName,
                    principalCents = principalCents,
                    interestType = interestType.name,
                    interestRateBps = interestRateBps,
                    durationMonths = effectiveDurationMonths,
                    frequency = effectiveFrequency.name,
                    biMonthlyRule = effectiveBiRule.name,
                    disbursementDateIso = disbursementDate.toIsoString(),
                    lateFeeType = lateFeeType.name,
                    lateFeeValue = lateFeeValue,
                    totalInterestCents = schedule.totalInterestCents,
                    totalPayableCents = schedule.totalPayableCents,
                    totalLateFeesCents = 0L,
                    totalPaidCents = 0L,
                    remainingBalanceCents = schedule.totalPayableCents,
                    installmentCount = schedule.installmentCount,
                    paidInstallmentCount = 0,
                    nextDueDateIso = firstInst.dueDate.toIsoString(),
                    nextDueAmountCents = firstInst.expectedAmountCents,
                    status = LoanStatus.ACTIVE.name,
                    locked = false,
                    fundingSource = fundingSource.name,
                    fundingSourceCustom = cleanCustomSource.ifEmpty { null },
                    nativeInterestType = nativeInterestType.name,
                    nativeInterestRateBps = if (nativeInterestType == InterestType.ZERO_INTEREST) 0 else nativeInterestRateBps,
                    nativeInterestCents = schedule.nativeInterestCents,
                    myInterestCents = schedule.myInterestCents,
                    topUpSource = if (isSplit) topUpSource?.name else null,
                    topUpSourceCustom = if (isSplit) cleanTopUpCustom.ifEmpty { null } else null,
                    topUpPrincipalCents = if (isSplit) topUpPrincipalCents else 0L,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            )

            val instEntities = schedule.installments.map { draft ->
                Installment(
                    id = "${loanId}_${String.format(Locale.US, "%02d", draft.sequenceNumber)}",
                    loanId = loanId,
                    sequenceNumber = draft.sequenceNumber,
                    dueDateIso = draft.dueDate.toIsoString(),
                    expectedAmountCents = draft.expectedAmountCents,
                    lateFeeCents = 0L,
                    paidAmountCents = 0L,
                    status = InstallmentStatus.PENDING.name,
                    locked = false,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            }
            dao.insertInstallments(instEntities)

            val termSummary = if (isShortTerm && customDueDate != null) {
                val days = disbursementDate.daysUntil(customDueDate)
                "${disbursementDate.toShortDisplayString()}–${customDueDate.toShortDisplayString()} · ${days}d, 1 payment"
            } else {
                val freqLabel = if (effectiveFrequency == RepaymentFrequency.MONTHLY) "monthly" else "bi-monthly"
                "${effectiveDurationMonths}m $freqLabel, ${schedule.installmentCount} installments"
            }
            val splitSuffix = if (isSplit && effectiveTopUpLabel != null) {
                " · Split ${CurrencyFormatter.formatPhp(schedule.primaryPrincipalCents)} $effectiveSourceLabel + ${CurrencyFormatter.formatPhp(topUpPrincipalCents)} $effectiveTopUpLabel recoup" +
                    " · Due primary ${CurrencyFormatter.formatPhp(schedule.sourcePaybackCents)}, My income ${CurrencyFormatter.formatPhp(schedule.myInterestCents)}"
            } else if (schedule.nativeInterestCents > 0L) {
                " · Source payback ${CurrencyFormatter.formatPhp(schedule.sourcePaybackCents)}, My income ${CurrencyFormatter.formatPhp(schedule.myInterestCents)}"
            } else {
                ""
            }
            val auditSourceLabel = if (isSplit && effectiveTopUpLabel != null) {
                "$effectiveSourceLabel + $effectiveTopUpLabel"
            } else {
                effectiveSourceLabel
            }
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loanId,
                    borrowerName = borrowerName,
                    actionType = AuditActionType.LOAN_CREATED.name,
                    amountCents = schedule.totalPayableCents,
                    summary = "Issued ${CurrencyFormatter.formatPhp(principalCents)} to $borrowerName via $auditSourceLabel ($termSummary$splitSuffix).",
                    createdAtMillis = now,
                )
            )
        }
        loanId
    }

    suspend fun recordInstallmentPayment(
        loanId: String,
        targetInstallmentId: String,
        paymentDeltaCents: Long,
        paymentNote: String,
        proofImagePath: String,
    ): Result<InstallmentPaymentResult> = runSafe {
        require(paymentDeltaCents > 0L) { "Payment amount must be greater than ₱0.00." }
        require(proofImagePath.isNotBlank()) { "Proof of payment image is required." }
        val now = System.currentTimeMillis()
        lateinit var paymentResult: InstallmentPaymentResult

        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            require(!loan.locked) { "Sealed loans are read-only and cannot be modified." }

            val installments = dao.getInstallmentsForLoan(loanId)
            val target = installments.firstOrNull { it.id == targetInstallmentId }
                ?: throw IllegalStateException("Installment not found.")
            require(!target.locked) { "Installment is locked." }
            require(paymentDeltaCents <= target.remainingCents) {
                "Payment exceeds remaining installment due (${CurrencyFormatter.formatPhp(target.remainingCents)})."
            }

            val newPaid = target.paidAmountCents + paymentDeltaCents
            val newInstStatus = if (newPaid >= target.totalDueCents) {
                InstallmentStatus.PAID
            } else {
                InstallmentStatus.PARTIAL
            }
            val cleanNote = paymentNote.trim().take(240)

            val updatedTarget = target.copy(
                paidAmountCents = newPaid,
                status = newInstStatus.name,
                paidAtMillis = now,
                lastPaymentNote = cleanNote.ifEmpty { target.lastPaymentNote },
                updatedAtMillis = now,
            )
            dao.updateInstallment(updatedTarget)

            val updatedAll = installments.map { if (it.id == target.id) updatedTarget else it }
            val totalPaid = updatedAll.sumOf { it.paidAmountCents }
            val totalLateFees = updatedAll.sumOf { it.lateFeeCents }
            val remaining = (loan.totalPayableCents + totalLateFees - totalPaid).coerceAtLeast(0L)
            val paidCount = updatedAll.count { it.parsedStatus.isCleared }
            val nextOpen = updatedAll.sortedBy { it.sequenceNumber }.firstOrNull { !it.parsedStatus.isCleared }

            val enteredPending = remaining == 0L
            val nextStatus = if (enteredPending) LoanStatus.PENDING_VERIFICATION else LoanStatus.ACTIVE

            dao.updateLoan(
                loan.copy(
                    totalLateFeesCents = totalLateFees,
                    totalPaidCents = totalPaid,
                    remainingBalanceCents = remaining,
                    paidInstallmentCount = paidCount,
                    nextDueDateIso = nextOpen?.dueDateIso,
                    nextDueAmountCents = nextOpen?.remainingCents ?: 0L,
                    status = nextStatus.name,
                    verdictType = if (enteredPending) VerdictType.FULLY_PAID.name else loan.verdictType,
                    finalSettlementCents = if (enteredPending) totalPaid else loan.finalSettlementCents,
                    updatedAtMillis = now,
                )
            )

            val borrowerPhone = dao.getBorrowerById(loan.borrowerId)?.phoneNumber.orEmpty()
            val receiptId = newId("rcpt")
            val modeLabel = if (enteredPending) {
                "FULL PAYOFF"
            } else if (newInstStatus == InstallmentStatus.PAID) {
                "INSTALLMENT #${target.sequenceNumber.toString().padStart(2, '0')} PAID"
            } else {
                "PARTIAL PAYMENT"
            }
            val coveredSummary = "#${target.sequenceNumber.toString().padStart(2, '0')} (${CurrencyFormatter.formatPhp(paymentDeltaCents)} · ${newInstStatus.displayLabel})"
            val receipt = PaymentReceipt(
                id = receiptId,
                receiptNumber = PaymentReceipt.generateReceiptNumber(LedgerDate.today(), receiptId.removePrefix("rcpt_")),
                loanId = loan.id,
                borrowerName = loan.borrowerName,
                borrowerPhone = borrowerPhone,
                fundingSource = loan.fundingSource,
                fundingSourceLabel = loan.fundingSourceLabel,
                paymentMode = modeLabel,
                amountPaidCents = paymentDeltaCents,
                remainingBalanceAfterCents = remaining,
                totalDueWithFeesCents = loan.totalPayableCents + totalLateFees,
                totalPaidAfterCents = totalPaid,
                principalCents = loan.principalCents,
                sourcePaybackCents = loan.sourcePaybackCents,
                myInterestCents = loan.effectiveMyInterestCents,
                lateFeeSnapshotCents = totalLateFees,
                coveredInstallmentsSummary = coveredSummary,
                paidInstallmentsAfter = paidCount,
                totalInstallments = loan.installmentCount,
                note = cleanNote,
                proofImagePath = proofImagePath,
                createdAtMillis = now,
            )
            dao.insertReceipt(receipt)

            val noteSuffix = if (cleanNote.isNotEmpty()) " ($cleanNote)" else ""
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loan.id,
                    borrowerName = loan.borrowerName,
                    installmentSequence = target.sequenceNumber,
                    actionType = if (newInstStatus == InstallmentStatus.PAID) {
                        AuditActionType.PAYMENT_FULL.name
                    } else {
                        AuditActionType.PAYMENT_PARTIAL.name
                    },
                    amountCents = paymentDeltaCents,
                    summary = "Receipt ${receipt.receiptNumber} · Installment #${target.sequenceNumber}: ${CurrencyFormatter.formatPhp(paymentDeltaCents)} (${newInstStatus.displayLabel})$noteSuffix.",
                    createdAtMillis = now,
                )
            )

            if (enteredPending) {
                dao.insertAuditLog(
                    AuditLog(
                        id = newId("log"),
                        loanId = loan.id,
                        borrowerName = loan.borrowerName,
                        actionType = AuditActionType.PENDING_VERDICT_ENTERED.name,
                        amountCents = totalPaid,
                        summary = "All installments cleared for ${loan.borrowerName}. Awaiting Master Passcode verdict.",
                        createdAtMillis = now + 1,
                    )
                )
            }

            paymentResult = InstallmentPaymentResult(
                enteredPendingVerification = enteredPending,
                totalPaidAfterCents = totalPaid,
                receipt = receipt,
            )
        }
        paymentResult
    }

    suspend fun recordSmartPayment(
        loanId: String,
        amountCents: Long,
        mode: SmartPaymentMode,
        paymentNote: String,
        proofImagePath: String,
    ): Result<SmartPaymentResult> = runSafe {
        require(amountCents > 0L) { "Payment amount must be greater than ₱0.00." }
        require(proofImagePath.isNotBlank()) { "Proof of payment image is required." }
        val now = System.currentTimeMillis()
        lateinit var paymentResult: SmartPaymentResult

        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            require(!loan.locked) { "Sealed loans are read-only and cannot be modified." }

            val installments = dao.getInstallmentsForLoan(loanId).sortedBy { it.sequenceNumber }
            val fullPayoffCents = PaymentAllocator.computeFullPayoffCents(loan, installments)
            require(fullPayoffCents > 0L) { "All installments are already cleared." }
            require(amountCents <= fullPayoffCents) {
                "Amount exceeds remaining loan balance (${CurrencyFormatter.formatPhp(fullPayoffCents)})."
            }
            if (mode == SmartPaymentMode.FULL_LOAN) {
                require(amountCents == fullPayoffCents) {
                    "Pay Full Loan requires the exact full remaining balance (${CurrencyFormatter.formatPhp(fullPayoffCents)})."
                }
            }

            val preview = PaymentAllocator.allocateWaterfall(loan, installments, amountCents)
            require(preview.allocations.isNotEmpty()) { "No open installments available to allocate." }

            val cleanNote = paymentNote.trim().take(240)
            val sliceById = preview.allocations.associateBy { it.installment.id }

            val updatedInstallments = installments.map { inst ->
                val slice = sliceById[inst.id]
                if (slice == null) {
                    inst
                } else {
                    inst.copy(
                        paidAmountCents = slice.resultingPaidCents,
                        status = slice.resultingStatus.name,
                        paidAtMillis = now,
                        lastPaymentNote = cleanNote.ifEmpty { inst.lastPaymentNote },
                        updatedAtMillis = now,
                    )
                }
            }
            dao.updateInstallments(updatedInstallments.filter { it.id in sliceById })

            val totalPaid = updatedInstallments.sumOf { it.paidAmountCents }
            val totalLateFees = updatedInstallments.sumOf { it.lateFeeCents }
            val remaining = (loan.totalPayableCents + totalLateFees - totalPaid).coerceAtLeast(0L)
            val paidCount = updatedInstallments.count { it.parsedStatus.isCleared }
            val nextOpen = updatedInstallments.firstOrNull { !it.parsedStatus.isCleared }

            val enteredPending = remaining == 0L
            val nextStatus = if (enteredPending) LoanStatus.PENDING_VERIFICATION else LoanStatus.ACTIVE

            dao.updateLoan(
                loan.copy(
                    totalLateFeesCents = totalLateFees,
                    totalPaidCents = totalPaid,
                    remainingBalanceCents = remaining,
                    paidInstallmentCount = paidCount,
                    nextDueDateIso = nextOpen?.dueDateIso,
                    nextDueAmountCents = nextOpen?.remainingCents ?: 0L,
                    status = nextStatus.name,
                    verdictType = if (enteredPending) VerdictType.FULLY_PAID.name else loan.verdictType,
                    finalSettlementCents = if (enteredPending) totalPaid else loan.finalSettlementCents,
                    updatedAtMillis = now,
                )
            )

            val borrowerPhone = dao.getBorrowerById(loan.borrowerId)?.phoneNumber.orEmpty()
            val receiptId = newId("rcpt")
            val modeLabel = when {
                enteredPending || mode == SmartPaymentMode.FULL_LOAN -> "FULL PAYOFF"
                mode == SmartPaymentMode.MONTH_FULL -> "MONTH FULL"
                else -> "CUSTOM PAYMENT"
            }
            val coveredSummary = preview.allocations.joinToString(", ") { slice ->
                val seq = "#${slice.installment.sequenceNumber.toString().padStart(2, '0')}"
                val statusTag = if (slice.resultingStatus.isCleared) "Paid" else "Partial"
                "$seq (${CurrencyFormatter.formatPhp(slice.appliedCents)} · $statusTag)"
            }
            val receipt = PaymentReceipt(
                id = receiptId,
                receiptNumber = PaymentReceipt.generateReceiptNumber(LedgerDate.today(), receiptId.removePrefix("rcpt_")),
                loanId = loan.id,
                borrowerName = loan.borrowerName,
                borrowerPhone = borrowerPhone,
                fundingSource = loan.fundingSource,
                fundingSourceLabel = loan.fundingSourceLabel,
                paymentMode = modeLabel,
                amountPaidCents = amountCents,
                remainingBalanceAfterCents = remaining,
                totalDueWithFeesCents = loan.totalPayableCents + totalLateFees,
                totalPaidAfterCents = totalPaid,
                principalCents = loan.principalCents,
                sourcePaybackCents = loan.sourcePaybackCents,
                myInterestCents = loan.effectiveMyInterestCents,
                lateFeeSnapshotCents = totalLateFees,
                coveredInstallmentsSummary = coveredSummary,
                paidInstallmentsAfter = paidCount,
                totalInstallments = loan.installmentCount,
                note = cleanNote,
                proofImagePath = proofImagePath,
                createdAtMillis = now,
            )
            dao.insertReceipt(receipt)

            val feedback = PaymentAllocator.formatAllocationFeedback(preview, mode)
            val noteSuffix = if (cleanNote.isNotEmpty()) " ($cleanNote)" else ""
            val actionType = if (preview.clearedSequences.isNotEmpty()) {
                AuditActionType.PAYMENT_FULL.name
            } else {
                AuditActionType.PAYMENT_PARTIAL.name
            }

            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loan.id,
                    borrowerName = loan.borrowerName,
                    installmentSequence = preview.allocations.first().installment.sequenceNumber,
                    actionType = actionType,
                    amountCents = amountCents,
                    summary = "Receipt ${receipt.receiptNumber} · $feedback$noteSuffix.",
                    createdAtMillis = now,
                )
            )

            if (enteredPending) {
                dao.insertAuditLog(
                    AuditLog(
                        id = newId("log"),
                        loanId = loan.id,
                        borrowerName = loan.borrowerName,
                        actionType = AuditActionType.PENDING_VERDICT_ENTERED.name,
                        amountCents = totalPaid,
                        summary = "Full loan balance paid for ${loan.borrowerName}. Awaiting Seal PIN verification.",
                        createdAtMillis = now + 1,
                    )
                )
            }

            paymentResult = SmartPaymentResult(
                appliedAmountCents = amountCents,
                enteredPendingVerification = enteredPending,
                totalPaidAfterCents = totalPaid,
                feedbackSummary = feedback,
                receipt = receipt,
            )
        }
        paymentResult
    }

    suspend fun updateInstallmentLateFee(
        loanId: String,
        targetInstallmentId: String,
        newLateFeeCents: Long,
        reason: String,
    ): Result<Unit> = runSafe {
        require(newLateFeeCents >= 0L) { "Late fee cannot be negative." }
        val now = System.currentTimeMillis()

        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            require(!loan.locked) { "Sealed loans cannot be modified." }
            val installments = dao.getInstallmentsForLoan(loanId)
            val target = installments.firstOrNull { it.id == targetInstallmentId }
                ?: throw IllegalStateException("Installment not found.")
            require(!target.locked) { "Installment is locked." }

            val feeDelta = newLateFeeCents - target.lateFeeCents
            val newTotalDue = target.expectedAmountCents + newLateFeeCents
            val newStatus = when {
                target.paidAmountCents >= newTotalDue -> InstallmentStatus.PAID
                target.paidAmountCents > 0L -> InstallmentStatus.PARTIAL
                else -> InstallmentStatus.PENDING
            }
            val updatedTarget = target.copy(
                lateFeeCents = newLateFeeCents,
                status = newStatus.name,
                lastPaymentNote = reason.trim().take(200).ifEmpty { target.lastPaymentNote },
                updatedAtMillis = now,
            )
            dao.updateInstallment(updatedTarget)

            val updatedAll = installments.map { if (it.id == target.id) updatedTarget else it }
            val totalPaid = updatedAll.sumOf { it.paidAmountCents }
            val totalLateFees = updatedAll.sumOf { it.lateFeeCents }
            val remaining = (loan.totalPayableCents + totalLateFees - totalPaid).coerceAtLeast(0L)
            val paidCount = updatedAll.count { it.parsedStatus.isCleared }
            val nextOpen = updatedAll.sortedBy { it.sequenceNumber }.firstOrNull { !it.parsedStatus.isCleared }

            dao.updateLoan(
                loan.copy(
                    totalLateFeesCents = totalLateFees,
                    remainingBalanceCents = remaining,
                    paidInstallmentCount = paidCount,
                    nextDueDateIso = nextOpen?.dueDateIso,
                    nextDueAmountCents = nextOpen?.remainingCents ?: 0L,
                    status = if (remaining == 0L) LoanStatus.PENDING_VERIFICATION.name else LoanStatus.ACTIVE.name,
                    updatedAtMillis = now,
                )
            )

            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loan.id,
                    borrowerName = loan.borrowerName,
                    installmentSequence = target.sequenceNumber,
                    actionType = AuditActionType.LATE_FEE_APPLIED.name,
                    amountCents = feeDelta,
                    summary = if (newLateFeeCents == 0L) {
                        "Installment #${target.sequenceNumber}: late fee waived."
                    } else {
                        "Installment #${target.sequenceNumber}: late fee set to ${CurrencyFormatter.formatPhp(newLateFeeCents)}."
                    },
                    createdAtMillis = now,
                )
            )
        }
    }

    suspend fun enterPendingVerification(
        loanId: String,
        verdictType: VerdictType,
        proposedSettlementCents: Long,
        note: String,
    ): Result<Unit> = runSafe {
        require(proposedSettlementCents >= 0L) { "Settlement amount cannot be negative." }
        val now = System.currentTimeMillis()
        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            require(!loan.locked) { "Loan is already sealed." }
            val cleanNote = note.trim().take(300).ifEmpty { null }
            dao.updateLoan(
                loan.copy(
                    status = LoanStatus.PENDING_VERIFICATION.name,
                    verdictType = verdictType.name,
                    finalSettlementCents = proposedSettlementCents,
                    verdictNote = cleanNote,
                    updatedAtMillis = now,
                )
            )
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loan.id,
                    borrowerName = loan.borrowerName,
                    actionType = AuditActionType.PENDING_VERDICT_ENTERED.name,
                    amountCents = proposedSettlementCents,
                    summary = "Entered Pending Verdict (${verdictType.displayLabel}, proposed ${CurrencyFormatter.formatPhp(proposedSettlementCents)}).",
                    createdAtMillis = now,
                )
            )
        }
    }

    suspend fun sealLoanWithMasterPasscode(
        adminProfile: AdminProfile,
        candidatePasscode: String,
        loanId: String,
        verdictType: VerdictType,
        finalSettlementCents: Long,
        verdictNote: String,
    ): Result<String> = runSafe {
        require(finalSettlementCents >= 0L) { "Final settlement amount cannot be negative." }
        val isMatch = PasscodeCryptoEngine.verifyPasscode(
            candidatePasscode = candidatePasscode,
            storedHashBase64 = adminProfile.passcodeHash,
            storedSaltBase64 = adminProfile.passcodeSalt,
            iterations = adminProfile.kdfIterations,
        )
        require(isMatch) { "Incorrect Master Passcode." }

        val now = System.currentTimeMillis()
        val signatureHash = PasscodeCryptoEngine.computeVerdictSignatureHash(
            loanId = loanId,
            userId = "local_owner",
            verdictType = verdictType.name,
            finalSettlementCents = finalSettlementCents,
            timestampMillis = now,
            saltBase64 = adminProfile.passcodeSalt,
        )

        database.withTransaction {
            val loan = dao.getLoanById(loanId) ?: throw IllegalStateException("Loan not found.")
            require(!loan.locked) { "Loan is already verified and sealed." }
            val installments = dao.getInstallmentsForLoan(loanId)

            val openClosingStatus = when (verdictType) {
                VerdictType.FULLY_PAID -> InstallmentStatus.PAID
                VerdictType.EARLY_SETTLEMENT -> InstallmentStatus.SETTLED_EARLY
                VerdictType.FORGIVEN -> InstallmentStatus.WAIVED
            }

            val lockedInstallments = installments.map { inst ->
                if (inst.parsedStatus.isCleared) {
                    inst.copy(locked = true, updatedAtMillis = now)
                } else {
                    inst.copy(
                        status = openClosingStatus.name,
                        paidAmountCents = if (verdictType == VerdictType.FULLY_PAID) inst.totalDueCents else inst.paidAmountCents,
                        paidAtMillis = inst.paidAtMillis ?: now,
                        locked = true,
                        updatedAtMillis = now,
                    )
                }
            }
            dao.updateInstallments(lockedInstallments)

            val cleanNote = verdictNote.trim().take(300).ifEmpty { loan.verdictNote }
            val newTotalPaid = when (verdictType) {
                VerdictType.FULLY_PAID, VerdictType.EARLY_SETTLEMENT -> maxOf(loan.totalPaidCents, finalSettlementCents)
                VerdictType.FORGIVEN -> loan.totalPaidCents
            }

            dao.updateLoan(
                loan.copy(
                    totalPaidCents = newTotalPaid,
                    remainingBalanceCents = 0L,
                    paidInstallmentCount = loan.installmentCount,
                    nextDueDateIso = null,
                    nextDueAmountCents = 0L,
                    status = verdictType.targetLoanStatus.name,
                    locked = true,
                    verdictType = verdictType.name,
                    finalSettlementCents = finalSettlementCents,
                    signatureHash = signatureHash,
                    verifiedAtMillis = now,
                    verdictNote = cleanNote,
                    updatedAtMillis = now,
                )
            )

            val noteSuffix = if (!cleanNote.isNullOrBlank()) " — $cleanNote" else ""
            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    loanId = loan.id,
                    borrowerName = loan.borrowerName,
                    actionType = AuditActionType.VERDICT_SEALED.name,
                    amountCents = finalSettlementCents,
                    summary = "VERIFIED & SEALED (${verdictType.displayLabel}): ${loan.borrowerName} for ${CurrencyFormatter.formatPhp(finalSettlementCents)}$noteSuffix.",
                    signatureHash = signatureHash,
                    createdAtMillis = now,
                )
            )
        }
        signatureHash
    }

    suspend fun appendPostCloseAdjustment(
        loan: Loan,
        adjustmentDeltaCents: Long,
        reason: String,
    ): Result<Unit> = runSafe {
        val cleanReason = reason.trim().take(340)
        require(cleanReason.isNotEmpty()) { "Adjustment reason is required." }
        dao.insertAuditLog(
            AuditLog(
                id = newId("log"),
                loanId = loan.id,
                borrowerName = loan.borrowerName,
                actionType = AuditActionType.POST_CLOSE_ADJUSTMENT.name,
                amountCents = adjustmentDeltaCents,
                summary = "Post-close adjustment (${CurrencyFormatter.formatSignedPhp(adjustmentDeltaCents)}): $cleanReason",
                createdAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun exportLedgerJson(): Result<String> = runSafe {
        val borrowers = dao.getAllBorrowers()
        val loans = dao.getAllLoans()
        val installments = dao.getAllInstallments()
        val auditLogs = dao.getAllAuditLogs()
        val receipts = dao.getAllReceipts()
        LedgerBackupCodec.encode(
            borrowers = borrowers,
            loans = loans,
            installments = installments,
            auditLogs = auditLogs,
            receipts = receipts,
        )
    }

    suspend fun restoreLedgerFromJson(
        candidatePasscode: String,
        jsonText: String,
    ): Result<RestoreSummary> = runSafe {
        val verified = verifyOwnerPasscode(candidatePasscode).getOrThrow()
        require(verified) { "Incorrect Master Passcode." }

        val snapshot = LedgerBackupCodec.decode(jsonText).getOrThrow()
        val now = System.currentTimeMillis()

        database.withTransaction {
            dao.clearReceiptsForRestore()
            dao.clearInstallmentsForRestore()
            dao.clearLoansForRestore()
            dao.clearBorrowersForRestore()
            dao.clearAuditLogsForRestore()

            if (snapshot.borrowers.isNotEmpty()) dao.insertBorrowers(snapshot.borrowers)
            if (snapshot.loans.isNotEmpty()) dao.insertLoans(snapshot.loans)
            if (snapshot.installments.isNotEmpty()) dao.insertInstallmentsForRestore(snapshot.installments)
            if (snapshot.auditLogs.isNotEmpty()) dao.insertAuditLogsForRestore(snapshot.auditLogs)
            if (snapshot.receipts.isNotEmpty()) dao.insertReceiptsForRestore(snapshot.receipts)

            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    actionType = AuditActionType.BACKUP_RESTORED.name,
                    amountCents = 0L,
                    summary = "Restored JSON backup (${snapshot.loans.size} loans, ${snapshot.borrowers.size} borrowers, ${snapshot.installments.size} installments, ${snapshot.receipts.size} receipts).",
                    createdAtMillis = now,
                )
            )
        }

        RestoreSummary(
            borrowerCount = snapshot.borrowers.size,
            loanCount = snapshot.loans.size,
            installmentCount = snapshot.installments.size,
            auditLogCount = snapshot.auditLogs.size,
            receiptCount = snapshot.receipts.size,
        )
    }

    suspend fun readCurrentSnapshot(): LedgerBackupSnapshot = LedgerBackupSnapshot(
        schemaVersion = LedgerBackupCodec.SCHEMA_VERSION,
        exportedAtMillis = System.currentTimeMillis(),
        borrowers = dao.getAllBorrowers(),
        loans = dao.getAllLoans(),
        installments = dao.getAllInstallments(),
        auditLogs = dao.getAllAuditLogs(),
        receipts = dao.getAllReceipts(),
    )

    suspend fun restoreLedgerFromCloud(snapshot: LedgerBackupSnapshot): Result<RestoreSummary> = runSafe {
        val now = System.currentTimeMillis()
        database.withTransaction {
            dao.clearReceiptsForRestore()
            dao.clearInstallmentsForRestore()
            dao.clearLoansForRestore()
            dao.clearBorrowersForRestore()
            dao.clearAuditLogsForRestore()

            if (snapshot.borrowers.isNotEmpty()) dao.insertBorrowers(snapshot.borrowers)
            if (snapshot.loans.isNotEmpty()) dao.insertLoans(snapshot.loans)
            if (snapshot.installments.isNotEmpty()) dao.insertInstallmentsForRestore(snapshot.installments)
            if (snapshot.auditLogs.isNotEmpty()) dao.insertAuditLogsForRestore(snapshot.auditLogs)
            if (snapshot.receipts.isNotEmpty()) dao.insertReceiptsForRestore(snapshot.receipts)

            dao.insertAuditLog(
                AuditLog(
                    id = newId("log"),
                    actionType = AuditActionType.BACKUP_RESTORED.name,
                    amountCents = 0L,
                    summary = "Restored Firebase cloud backup (${snapshot.loans.size} loans, ${snapshot.borrowers.size} borrowers, ${snapshot.installments.size} installments, ${snapshot.receipts.size} receipts).",
                    createdAtMillis = now,
                )
            )
        }
        RestoreSummary(
            borrowerCount = snapshot.borrowers.size,
            loanCount = snapshot.loans.size,
            installmentCount = snapshot.installments.size,
            auditLogCount = snapshot.auditLogs.size,
            receiptCount = snapshot.receipts.size,
        )
    }

    private inline fun <T> runSafe(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    companion object {
        const val DEFAULT_OWNER_PASSCODE = "080121"
        private val initPasscodeMutex = Mutex()
    }
}
