package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.BiMonthlyRule
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.RepaymentFrequency

enum class LoanStatus(val displayLabel: String) {
    ACTIVE("Active"),
    PENDING_VERIFICATION("Pending Verdict"),
    CLOSED_PAID("Sealed · Paid"),
    CLOSED_EARLY_SETTLEMENT("Sealed · Early"),
    CLOSED_FORGIVEN("Sealed · Forgiven");

    val isClosed: Boolean
        get() = this == CLOSED_PAID || this == CLOSED_EARLY_SETTLEMENT || this == CLOSED_FORGIVEN

    companion object {
        fun fromRaw(raw: String?): LoanStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class InstallmentStatus(val displayLabel: String) {
    PENDING("Pending"),
    PARTIAL("Partial"),
    PAID("Paid"),
    SETTLED_EARLY("Settled Early"),
    WAIVED("Waived");

    val isCleared: Boolean
        get() = this == PAID || this == SETTLED_EARLY || this == WAIVED

    companion object {
        fun fromRaw(raw: String?): InstallmentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class VerdictType(val displayLabel: String, val targetLoanStatus: LoanStatus) {
    FULLY_PAID("Fully Paid", LoanStatus.CLOSED_PAID),
    EARLY_SETTLEMENT("Early Settlement", LoanStatus.CLOSED_EARLY_SETTLEMENT),
    FORGIVEN("Forgiven", LoanStatus.CLOSED_FORGIVEN);

    companion object {
        fun fromRaw(raw: String?): VerdictType =
            entries.firstOrNull { it.name == raw } ?: FULLY_PAID
    }
}

enum class AuditActionType(val displayLabel: String) {
    LOAN_CREATED("Loan Issued"),
    PAYMENT_FULL("Full Payment"),
    PAYMENT_PARTIAL("Partial Payment"),
    LATE_FEE_APPLIED("Late Fee Updated"),
    PENDING_VERDICT_ENTERED("Pending Verdict"),
    VERDICT_SEALED("Verdict Sealed"),
    POST_CLOSE_ADJUSTMENT("Adjustment"),
    PASSCODE_UPDATED("Passcode Updated"),
    BACKUP_RESTORED("Backup Restored"),
    LOAN_DELETED("Loan Deleted"),
    BORROWER_DELETED("Borrower Deleted");

    companion object {
        fun fromRaw(raw: String?): AuditActionType =
            entries.firstOrNull { it.name == raw } ?: LOAN_CREATED
    }
}

enum class FundingSource(val displayLabel: String, val shortLabel: String) {
    SHOPEE_SPAYLATER("Shopee SPayLater", "SPayLater"),
    BILLEASE("BillEase", "BillEase"),
    SHOPEE_SLOAN("Shopee SLoan", "SLoan"),
    MY_WALLET("My Wallet", "Wallet"),
    MY_SAVINGS("My Savings", "Savings"),
    OTHERS("Others", "Others");

    companion object {
        const val MAX_CUSTOM_LABEL_LENGTH = 20

        fun fromRaw(raw: String?): FundingSource =
            entries.firstOrNull { it.name == raw } ?: MY_WALLET
    }
}

@Entity(tableName = "admin_profile")
data class AdminProfile(
    @PrimaryKey val id: String = "admin_profile",
    val displayName: String = "Ledger Owner",
    val currencyCode: String = "PHP",
    val passcodeHash: String = "",
    val passcodeSalt: String = "",
    val kdfIterations: Int = 210_000,
    val passcodeUpdatedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "borrowers")
data class Borrower(
    @PrimaryKey val id: String,
    val fullName: String,
    val phoneNumber: String = "",
    val notes: String = "",
    val archived: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "loans",
    indices = [Index(value = ["borrowerId"]), Index(value = ["status"])],
)
data class Loan(
    @PrimaryKey val id: String,
    val borrowerId: String,
    val borrowerName: String,
    val principalCents: Long,
    val interestType: String = InterestType.FLAT_MONTHLY.name,
    val interestRateBps: Int = 0,
    val durationMonths: Int = 1,
    val frequency: String = RepaymentFrequency.MONTHLY.name,
    val biMonthlyRule: String = BiMonthlyRule.NONE.name,
    val disbursementDateIso: String,
    val lateFeeType: String = LateFeeType.NONE.name,
    val lateFeeValue: Long = 0L,
    val totalInterestCents: Long = 0L,
    val totalPayableCents: Long = 0L,
    val totalLateFeesCents: Long = 0L,
    val totalPaidCents: Long = 0L,
    val remainingBalanceCents: Long = 0L,
    val installmentCount: Int = 1,
    val paidInstallmentCount: Int = 0,
    val nextDueDateIso: String? = null,
    val nextDueAmountCents: Long? = null,
    val status: String = LoanStatus.ACTIVE.name,
    val locked: Boolean = false,
    val verdictType: String? = null,
    val finalSettlementCents: Long? = null,
    val signatureHash: String? = null,
    val verifiedAtMillis: Long? = null,
    val verdictNote: String? = null,
    val fundingSource: String = FundingSource.MY_WALLET.name,
    val fundingSourceCustom: String? = null,
    val nativeInterestType: String = InterestType.ZERO_INTEREST.name,
    val nativeInterestRateBps: Int = 0,
    val nativeInterestCents: Long = 0L,
    val myInterestCents: Long = 0L,
    val topUpSource: String? = null,
    val topUpSourceCustom: String? = null,
    val topUpPrincipalCents: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val parsedFundingSource: FundingSource
        get() = FundingSource.fromRaw(fundingSource)

    val fundingSourceLabel: String
        get() = if (parsedFundingSource == FundingSource.OTHERS) {
            fundingSourceCustom?.trim()?.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)?.ifBlank { null }
                ?: FundingSource.OTHERS.displayLabel
        } else {
            parsedFundingSource.displayLabel
        }

    val isSplitFunded: Boolean
        get() = topUpPrincipalCents > 0L && !topUpSource.isNullOrBlank()

    val parsedTopUpSource: FundingSource?
        get() = topUpSource?.takeIf { it.isNotBlank() }?.let { FundingSource.fromRaw(it) }

    val topUpSourceLabel: String?
        get() {
            val source = parsedTopUpSource ?: return null
            if (!isSplitFunded) return null
            return if (source == FundingSource.OTHERS) {
                topUpSourceCustom?.trim()?.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)?.ifBlank { null }
                    ?: FundingSource.OTHERS.displayLabel
            } else {
                source.displayLabel
            }
        }

    val topUpSourceShortLabel: String?
        get() {
            val source = parsedTopUpSource ?: return null
            if (!isSplitFunded) return null
            return if (source == FundingSource.OTHERS) {
                topUpSourceCustom?.trim()?.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)?.ifBlank { null }
                    ?: FundingSource.OTHERS.shortLabel
            } else {
                source.shortLabel
            }
        }

    val primaryPrincipalCents: Long
        get() = (principalCents - topUpPrincipalCents.coerceAtLeast(0L)).coerceAtLeast(0L)

    val parsedStatus: LoanStatus
        get() = LoanStatus.fromRaw(status)

    val parsedInterestType: InterestType
        get() = InterestType.fromRaw(interestType)

    val parsedNativeInterestType: InterestType
        get() = InterestType.fromRaw(nativeInterestType)

    val parsedFrequency: RepaymentFrequency
        get() = RepaymentFrequency.fromRaw(frequency)

    val isShortTerm: Boolean
        get() = durationMonths == 0 || parsedFrequency == RepaymentFrequency.ONE_TIME

    val parsedBiMonthlyRule: BiMonthlyRule
        get() = BiMonthlyRule.fromRaw(biMonthlyRule)

    val parsedLateFeeType: LateFeeType
        get() = LateFeeType.fromRaw(lateFeeType)

    val parsedVerdictType: VerdictType?
        get() = verdictType?.let { VerdictType.fromRaw(it) }

    /** Personal interest income earned by the lender (backward-compatible for legacy loans). */
    val effectiveMyInterestCents: Long
        get() = if (myInterestCents == 0L && nativeInterestCents == 0L && totalInterestCents > 0L) {
            totalInterestCents
        } else {
            myInterestCents
        }

    /** Primary principal plus primary source native interest to be paid back to the primary source. */
    val sourcePaybackCents: Long
        get() = primaryPrincipalCents + nativeInterestCents

    /** Top-up principal recoup plus personal interest income returning to the lender. */
    val totalReturnToMeCents: Long
        get() = topUpPrincipalCents.coerceAtLeast(0L) + effectiveMyInterestCents

    /** Blended effective native rate (in bps) across total borrower principal. */
    val effectiveBlendedNativeRateBps: Int
        get() = effectiveBlendedNativeRateBps(dueDateIsoOverride = null)

    fun effectiveBlendedNativeRateBps(dueDateIsoOverride: String?): Int {
        val disb = LedgerDate.parseOrNull(disbursementDateIso)
        val due = LedgerDate.parseOrNull(dueDateIsoOverride ?: nextDueDateIso)
        val termDays = if (isShortTerm && disb != null && due != null) {
            disb.daysUntil(due).toInt().takeIf { it > 0 }
        } else {
            null
        }
        return com.example.domain.ScheduleGenerator.effectiveNativeRateBps(
            totalPrincipalCents = principalCents,
            nativeInterestCents = nativeInterestCents,
            nativeInterestType = parsedNativeInterestType,
            durationMonths = durationMonths,
            termDays = termDays,
        )
    }

    val totalDueWithFeesCents: Long
        get() = totalPayableCents + totalLateFeesCents

    val progressFraction: Float
        get() {
            val total = totalDueWithFeesCents
            if (total <= 0L) return 1f
            return (totalPaidCents.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }

    fun isOverdueOn(today: LedgerDate): Boolean {
        if (locked || parsedStatus.isClosed || remainingBalanceCents <= 0L) return false
        val due = LedgerDate.parseOrNull(nextDueDateIso) ?: return false
        return due < today
    }
}

@Entity(
    tableName = "installments",
    indices = [Index(value = ["loanId"])],
)
data class Installment(
    @PrimaryKey val id: String,
    val loanId: String,
    val sequenceNumber: Int,
    val dueDateIso: String,
    val expectedAmountCents: Long,
    val lateFeeCents: Long = 0L,
    val paidAmountCents: Long = 0L,
    val status: String = InstallmentStatus.PENDING.name,
    val paidAtMillis: Long? = null,
    val lastPaymentNote: String? = null,
    val locked: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val parsedStatus: InstallmentStatus
        get() = InstallmentStatus.fromRaw(status)

    val totalDueCents: Long
        get() = expectedAmountCents + lateFeeCents

    val remainingCents: Long
        get() = (totalDueCents - paidAmountCents).coerceAtLeast(0L)

    fun isOverdueOn(today: LedgerDate): Boolean {
        if (locked || parsedStatus.isCleared) return false
        val due = LedgerDate.parseOrNull(dueDateIso) ?: return false
        return due < today
    }

    /** Exact date 7 days prior to dueDateIso when the advance payment alert fires. */
    fun alertDate(): LedgerDate? = LedgerDate.parseOrNull(dueDateIso)?.plusDays(-7)

    fun daysUntilDue(today: LedgerDate): Long? {
        val due = LedgerDate.parseOrNull(dueDateIso) ?: return null
        return today.daysUntil(due)
    }

    fun isInAdvanceAlertWindow(today: LedgerDate, leadDays: Long = 7L): Boolean {
        if (locked || parsedStatus.isCleared) return false
        val days = daysUntilDue(today) ?: return false
        return days <= leadDays
    }
}

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["loanId"]), Index(value = ["createdAtMillis"])],
)
data class AuditLog(
    @PrimaryKey val id: String,
    val loanId: String? = null,
    val borrowerName: String? = null,
    val installmentSequence: Int? = null,
    val actionType: String = AuditActionType.LOAN_CREATED.name,
    val amountCents: Long = 0L,
    val summary: String,
    val signatureHash: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val parsedActionType: AuditActionType
        get() = AuditActionType.fromRaw(actionType)
}

@Entity(
    tableName = "payment_receipts",
    indices = [Index(value = ["loanId"]), Index(value = ["createdAtMillis"])],
)
data class PaymentReceipt(
    @PrimaryKey val id: String,
    val receiptNumber: String,
    val loanId: String,
    val borrowerName: String,
    val borrowerPhone: String = "",
    val fundingSource: String = FundingSource.MY_WALLET.name,
    val fundingSourceLabel: String = FundingSource.MY_WALLET.displayLabel,
    val paymentMode: String = "PAYMENT",
    val amountPaidCents: Long,
    val remainingBalanceAfterCents: Long,
    val totalDueWithFeesCents: Long,
    val totalPaidAfterCents: Long,
    val principalCents: Long,
    val sourcePaybackCents: Long,
    val myInterestCents: Long,
    val lateFeeSnapshotCents: Long = 0L,
    val coveredInstallmentsSummary: String = "",
    val paidInstallmentsAfter: Int = 0,
    val totalInstallments: Int = 1,
    val note: String = "",
    val proofImagePath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val parsedFundingSource: FundingSource
        get() = FundingSource.fromRaw(fundingSource)

    companion object {
        fun generateReceiptNumber(today: LedgerDate = LedgerDate.today(), uniqueSeed: String): String {
            val y = today.year.toString().padStart(4, '0')
            val m = today.month.toString().padStart(2, '0')
            val d = today.day.toString().padStart(2, '0')
            val suffix = uniqueSeed.replace("-", "").uppercase().take(4).padEnd(4, 'X')
            return "SLG-$y$m$d-$suffix"
        }
    }
}
