package com.example

import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.domain.BiMonthlyRule
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.PaymentAllocator
import com.example.domain.RepaymentFrequency
import com.example.domain.ScheduleGenerator
import com.example.domain.SmartPaymentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentAllocatorTest {

    private fun buildSampleLoanAndSchedule(
        principalCents: Long = 1_000_000L, // ₱10,000.00
        interestRateBps: Int = 500, // 5%
        durationMonths: Int = 3,
        frequency: RepaymentFrequency = RepaymentFrequency.BI_MONTHLY,
    ): Pair<Loan, List<Installment>> {
        val rule = if (frequency == RepaymentFrequency.BI_MONTHLY) BiMonthlyRule.FIXED_15_END else BiMonthlyRule.NONE
        val schedule = ScheduleGenerator.generate(
            principalCents = principalCents,
            interestRateBps = interestRateBps,
            interestType = InterestType.FLAT_MONTHLY,
            durationMonths = durationMonths,
            frequency = frequency,
            biMonthlyRule = rule,
            disbursementDate = LedgerDate(2026, 1, 1),
        )
        val loan = Loan(
            id = "loan-1",
            borrowerId = "borrower-1",
            borrowerName = "Juan Dela Cruz",
            principalCents = principalCents,
            interestRateBps = interestRateBps,
            interestType = InterestType.FLAT_MONTHLY.name,
            durationMonths = durationMonths,
            frequency = frequency.name,
            biMonthlyRule = rule.name,
            lateFeeType = LateFeeType.NONE.name,
            lateFeeValue = 0L,
            disbursementDateIso = "2026-01-01",
            totalInterestCents = schedule.totalInterestCents,
            totalPayableCents = schedule.totalPayableCents,
            totalLateFeesCents = 0L,
            totalPaidCents = 0L,
            remainingBalanceCents = schedule.totalPayableCents,
            installmentCount = schedule.installments.size,
            paidInstallmentCount = 0,
            nextDueDateIso = schedule.installments.first().dueDate.toIsoString(),
            status = LoanStatus.ACTIVE.name,
            locked = false,
            createdAtMillis = 1L,
            updatedAtMillis = 1L,
        )
        val installments = schedule.installments.map { item ->
            Installment(
                id = "inst-${item.sequenceNumber}",
                loanId = loan.id,
                sequenceNumber = item.sequenceNumber,
                dueDateIso = item.dueDate.toIsoString(),
                expectedAmountCents = item.expectedAmountCents,
                lateFeeCents = 0L,
                paidAmountCents = 0L,
                status = InstallmentStatus.PENDING.name,
                locked = false,
            )
        }
        return loan to installments
    }

    @Test
    fun customAmount5000On10kFivePercentThreeMonthsBiMonthlyCascadesAndStaysActive() {
        val (loan, installments) = buildSampleLoanAndSchedule(
            principalCents = 1_000_000L, // ₱10,000
            interestRateBps = 500,       // 5% monthly flat -> ₱1,500 interest
            durationMonths = 3,          // Total payable = ₱11,500 across 6 bi-monthly installments
            frequency = RepaymentFrequency.BI_MONTHLY,
        )

        assertEquals(1_150_000L, loan.totalPayableCents)
        assertEquals(6, installments.size)

        val preview = PaymentAllocator.allocateWaterfall(
            loan = loan,
            installments = installments,
            paymentAmountCents = 500_000L, // ₱5,000.00
        )

        // Must NOT close or complete the loan!
        assertFalse(preview.willCompleteLoan)
        assertEquals(500_000L, preview.projectedPaidCents)
        assertEquals(650_000L, preview.projectedRemainingCents) // ₱6,500.00 remaining
        // Clears #01 and #02 completely, applies remainder as partial on #03
        assertEquals(listOf(1, 2), preview.clearedSequences)
        assertEquals(3, preview.partialSequence)
        assertEquals(3, preview.allocations.size)
        assertEquals(InstallmentStatus.PAID, preview.allocations[0].resultingStatus)
        assertEquals(InstallmentStatus.PAID, preview.allocations[1].resultingStatus)
        assertEquals(InstallmentStatus.PARTIAL, preview.allocations[2].resultingStatus)
    }

    @Test
    fun payMonthFullGroupsTwoInstallmentsForBiMonthlyAndSingleRemainingAfterPartialMonth() {
        val (loan, installments) = buildSampleLoanAndSchedule(
            frequency = RepaymentFrequency.BI_MONTHLY,
        )

        val month1 = PaymentAllocator.computeNextMonthFull(loan, installments)
        assertNotNull(month1)
        assertEquals(1, month1!!.monthNumber)
        assertEquals(listOf(1, 2), month1.installments.map { it.sequenceNumber })
        assertEquals("Month 1 · #01 & #02", month1.summaryLabel)
        assertEquals(
            installments[0].remainingCents + installments[1].remainingCents,
            month1.totalRemainingCents,
        )

        // After #01 is paid, Month 1 Full should target only #02
        val afterFirstPaid = installments.map {
            if (it.sequenceNumber == 1) it.copy(
                paidAmountCents = it.expectedAmountCents,
                status = InstallmentStatus.PAID.name,
            ) else it
        }
        val month1Remainder = PaymentAllocator.computeNextMonthFull(loan, afterFirstPaid)
        assertNotNull(month1Remainder)
        assertEquals(1, month1Remainder!!.monthNumber)
        assertEquals(listOf(2), month1Remainder.installments.map { it.sequenceNumber })
        assertEquals("Month 1 · #02", month1Remainder.summaryLabel)
    }

    @Test
    fun payMonthFullTargetsSingleInstallmentForMonthlySchedule() {
        val (loan, installments) = buildSampleLoanAndSchedule(
            frequency = RepaymentFrequency.MONTHLY,
        )

        val month1 = PaymentAllocator.computeNextMonthFull(loan, installments)
        assertNotNull(month1)
        assertEquals(1, month1!!.monthNumber)
        assertEquals(listOf(1), month1.installments.map { it.sequenceNumber })
        assertEquals("Month 1 · #01", month1.summaryLabel)
    }

    @Test
    fun payFullLoanAlwaysRequiresFullPrincipalPlusScheduledInterestAndCompletesLoan() {
        val (loan, installments) = buildSampleLoanAndSchedule(
            principalCents = 1_000_000L,
            interestRateBps = 500,
            durationMonths = 3,
            frequency = RepaymentFrequency.BI_MONTHLY,
        )

        val fullPayoff = PaymentAllocator.computeFullPayoffCents(loan, installments)
        assertEquals(1_150_000L, fullPayoff) // Full ₱10,000 + ₱1,500 scheduled interest

        val preview = PaymentAllocator.allocateWaterfall(loan, installments, fullPayoff)
        assertTrue(preview.willCompleteLoan)
        assertEquals(0L, preview.projectedRemainingCents)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), preview.clearedSequences)
        assertEquals(null, preview.partialSequence)

        val feedback = PaymentAllocator.formatAllocationFeedback(preview, SmartPaymentMode.FULL_LOAN)
        assertTrue(feedback.contains("Seal PIN"))
    }
}
