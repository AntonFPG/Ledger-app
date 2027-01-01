package com.example.domain

import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.Loan

enum class SmartPaymentMode(val label: String) {
    MONTH_FULL("Pay Month Full"),
    CUSTOM_AMOUNT("Custom Amount"),
    FULL_LOAN("Pay Full Loan"),
}

data class MonthFullTarget(
    val monthNumber: Int,
    val installments: List<Installment>,
    val totalRemainingCents: Long,
    val summaryLabel: String,
)

data class InstallmentAllocationSlice(
    val installment: Installment,
    val appliedCents: Long,
    val resultingPaidCents: Long,
    val resultingRemainingCents: Long,
    val resultingStatus: InstallmentStatus,
)

data class SmartPaymentPreview(
    val requestedAmountCents: Long,
    val allocations: List<InstallmentAllocationSlice>,
    val clearedSequences: List<Int>,
    val partialSequence: Int?,
    val currentPaidCents: Long,
    val totalDueWithFeesCents: Long,
    val projectedPaidCents: Long,
    val projectedRemainingCents: Long,
    val willCompleteLoan: Boolean,
) {
    val currentProgressFraction: Float
        get() = if (totalDueWithFeesCents <= 0L) 1f
        else (currentPaidCents.toFloat() / totalDueWithFeesCents.toFloat()).coerceIn(0f, 1f)

    val projectedProgressFraction: Float
        get() = if (totalDueWithFeesCents <= 0L) 1f
        else (projectedPaidCents.toFloat() / totalDueWithFeesCents.toFloat()).coerceIn(0f, 1f)
}

/**
 * Pure deterministic payment engine for Sledger:
 * - Pay Month Full: clears all remaining open installments belonging to the next unpaid billing month.
 * - Custom Amount: cascades excess payment chronologically across upcoming installments in order.
 * - Pay Full Loan: always requires full principal + all scheduled interest + accrued late fees minus paid.
 */
object PaymentAllocator {

    fun openInstallments(installments: List<Installment>): List<Installment> {
        return installments
            .sortedBy { it.sequenceNumber }
            .filter { !it.locked && !it.parsedStatus.isCleared && it.remainingCents > 0L }
    }

    fun computeFullPayoffCents(loan: Loan, installments: List<Installment>): Long {
        val openSum = openInstallments(installments).sumOf { it.remainingCents }
        return openSum.coerceAtLeast(0L)
    }

    fun computeNextMonthFull(loan: Loan, installments: List<Installment>): MonthFullTarget? {
        val open = openInstallments(installments)
        if (open.isEmpty()) return null

        val firstOpen = open.first()
        if (loan.isShortTerm) {
            return MonthFullTarget(
                monthNumber = 1,
                installments = listOf(firstOpen),
                totalRemainingCents = firstOpen.remainingCents,
                summaryLabel = "Short-Term · #${firstOpen.sequenceNumber.toString().padStart(2, '0')}",
            )
        }

        val isMonthly = loan.parsedFrequency == RepaymentFrequency.MONTHLY
        val monthNumber = if (isMonthly) {
            firstOpen.sequenceNumber
        } else {
            ((firstOpen.sequenceNumber - 1) / 2) + 1
        }

        val group = if (isMonthly) {
            listOf(firstOpen)
        } else {
            open.filter { ((it.sequenceNumber - 1) / 2) + 1 == monthNumber }
        }

        val totalRemaining = group.sumOf { it.remainingCents }
        val seqList = group.joinToString(" & ") { "#${it.sequenceNumber.toString().padStart(2, '0')}" }
        return MonthFullTarget(
            monthNumber = monthNumber,
            installments = group,
            totalRemainingCents = totalRemaining,
            summaryLabel = "Month $monthNumber · $seqList",
        )
    }

    fun allocateWaterfall(
        loan: Loan,
        installments: List<Installment>,
        paymentAmountCents: Long,
    ): SmartPaymentPreview {
        val sortedAll = installments.sortedBy { it.sequenceNumber }
        val open = openInstallments(sortedAll)
        val totalLateFees = sortedAll.sumOf { it.lateFeeCents }
        val totalDueWithFees = loan.totalPayableCents + totalLateFees
        val currentPaid = sortedAll.sumOf { it.paidAmountCents }
        val maxApplicable = open.sumOf { it.remainingCents }

        val clampedPayment = paymentAmountCents.coerceIn(0L, maxApplicable)
        var left = clampedPayment
        val slices = mutableListOf<InstallmentAllocationSlice>()
        val cleared = mutableListOf<Int>()
        var partialSeq: Int? = null

        for (inst in open) {
            if (left <= 0L) break
            val applied = minOf(left, inst.remainingCents)
            val nextPaid = inst.paidAmountCents + applied
            val nextRemaining = (inst.totalDueCents - nextPaid).coerceAtLeast(0L)
            val nextStatus = if (nextRemaining == 0L) InstallmentStatus.PAID else InstallmentStatus.PARTIAL
            if (nextStatus == InstallmentStatus.PAID) {
                cleared.add(inst.sequenceNumber)
            } else {
                partialSeq = inst.sequenceNumber
            }
            slices.add(
                InstallmentAllocationSlice(
                    installment = inst,
                    appliedCents = applied,
                    resultingPaidCents = nextPaid,
                    resultingRemainingCents = nextRemaining,
                    resultingStatus = nextStatus,
                )
            )
            left -= applied
        }

        val totalApplied = slices.sumOf { it.appliedCents }
        val projectedPaid = currentPaid + totalApplied
        val projectedRemaining = (totalDueWithFees - projectedPaid).coerceAtLeast(0L)

        return SmartPaymentPreview(
            requestedAmountCents = paymentAmountCents,
            allocations = slices,
            clearedSequences = cleared,
            partialSequence = partialSeq,
            currentPaidCents = currentPaid,
            totalDueWithFeesCents = totalDueWithFees,
            projectedPaidCents = projectedPaid,
            projectedRemainingCents = projectedRemaining,
            willCompleteLoan = totalApplied > 0L && projectedRemaining == 0L,
        )
    }

    fun formatAllocationFeedback(preview: SmartPaymentPreview, mode: SmartPaymentMode): String {
        val appliedTotal = preview.allocations.sumOf { it.appliedCents }
        val amountStr = CurrencyFormatter.formatPhp(appliedTotal)
        if (preview.willCompleteLoan) {
            return "$amountStr paid in full — enter Seal PIN to lock loan."
        }
        val parts = mutableListOf<String>()
        if (preview.clearedSequences.isNotEmpty()) {
            val clearedText = if (preview.clearedSequences.size == 1) {
                "#${preview.clearedSequences.first().toString().padStart(2, '0')}"
            } else {
                "#${preview.clearedSequences.first().toString().padStart(2, '0')}–#${preview.clearedSequences.last().toString().padStart(2, '0')}"
            }
            parts.add("cleared $clearedText")
        }
        preview.partialSequence?.let { seq ->
            parts.add("partial on #${seq.toString().padStart(2, '0')}")
        }
        val modeTag = when (mode) {
            SmartPaymentMode.MONTH_FULL -> "Month Full"
            SmartPaymentMode.CUSTOM_AMOUNT -> "Applied"
            SmartPaymentMode.FULL_LOAN -> "Full Loan"
        }
        return if (parts.isEmpty()) {
            "$modeTag: $amountStr"
        } else {
            "$modeTag $amountStr · ${parts.joinToString(", ")}"
        }
    }
}
