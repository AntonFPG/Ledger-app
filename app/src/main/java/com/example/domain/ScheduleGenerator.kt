package com.example.domain

enum class InterestType(val label: String, val subtitle: String) {
    FLAT_MONTHLY("Flat Monthly %", "Rate applied per month of loan term"),
    FLAT_BI_MONTHLY("Bi-Monthly %", "Rate applied twice per month of loan term"),
    FLAT_TOTAL("Flat Total %", "Single flat rate applied across full term"),
    ZERO_INTEREST("0% Interest", "Principal-only friendly repayment");

    companion object {
        fun fromRaw(raw: String?): InterestType =
            entries.firstOrNull { it.name == raw } ?: FLAT_MONTHLY
    }
}

enum class RepaymentFrequency(val label: String) {
    MONTHLY("Monthly (1×/mo)"),
    BI_MONTHLY("Bi-Monthly (2×/mo)");

    companion object {
        fun fromRaw(raw: String?): RepaymentFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class BiMonthlyRule(val label: String, val description: String) {
    FIXED_15_END("15th & Month-End", "Fixed to 15th and last valid day of each month (Feb 28/29 safe)"),
    DISBURSEMENT_PLUS_15("Disbursement + 15d", "Aligned to release day and +15 days, clamped for short months"),
    NONE("N/A", "Monthly schedule");

    companion object {
        fun fromRaw(raw: String?): BiMonthlyRule =
            entries.firstOrNull { it.name == raw } ?: FIXED_15_END
    }
}

enum class LateFeeType(val label: String) {
    NONE("No Late Fee"),
    FLAT_CENTS("Flat Fee (₱)"),
    PERCENT_BPS("% of Installment");

    companion object {
        fun fromRaw(raw: String?): LateFeeType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class ScheduledInstallmentDraft(
    val sequenceNumber: Int,
    val dueDate: LedgerDate,
    val expectedAmountCents: Long,
)

data class GeneratedLoanSchedule(
    val principalCents: Long,
    val nativeInterestCents: Long = 0L,
    val myInterestCents: Long = 0L,
    val totalInterestCents: Long,
    val totalPayableCents: Long,
    val installmentCount: Int,
    val installments: List<ScheduledInstallmentDraft>,
) {
    /** Principal + Money Source Native Interest to be paid back to the funding source. */
    val sourcePaybackCents: Long
        get() = principalCents + nativeInterestCents
}

/**
 * Deterministic 1-to-6-month repayment schedule generator supporting Monthly (1x/mo)
 * and Bi-Monthly (2x/mo) terms with exact centavo allocation, short-month date safety,
 * and differentiated Money Source Native Interest vs. My Actual Interest income.
 */
object ScheduleGenerator {

    fun calculateInterestCents(
        principalCents: Long,
        interestType: InterestType,
        interestRateBps: Int,
        durationMonths: Int,
    ): Long = when (interestType) {
        InterestType.ZERO_INTEREST -> 0L
        InterestType.FLAT_TOTAL ->
            (principalCents * interestRateBps.toLong() + 5_000L) / 10_000L
        InterestType.FLAT_MONTHLY ->
            (principalCents * interestRateBps.toLong() * durationMonths.toLong() + 5_000L) / 10_000L
        InterestType.FLAT_BI_MONTHLY ->
            (principalCents * interestRateBps.toLong() * (durationMonths.toLong() * 2L) + 5_000L) / 10_000L
    }

    fun generate(
        principalCents: Long,
        interestType: InterestType,
        interestRateBps: Int,
        durationMonths: Int,
        frequency: RepaymentFrequency,
        biMonthlyRule: BiMonthlyRule,
        disbursementDate: LedgerDate,
        nativeInterestType: InterestType = InterestType.ZERO_INTEREST,
        nativeInterestRateBps: Int = 0,
    ): GeneratedLoanSchedule {
        require(principalCents > 0L) { "Principal must be greater than zero" }
        require(durationMonths in 1..6) { "Duration must be between 1 and 6 months" }
        require(interestRateBps >= 0) { "Interest rate cannot be negative" }
        require(nativeInterestRateBps >= 0) { "Native interest rate cannot be negative" }

        val nativeInterestCents = calculateInterestCents(
            principalCents = principalCents,
            interestType = nativeInterestType,
            interestRateBps = nativeInterestRateBps,
            durationMonths = durationMonths,
        )
        val myInterestCents = calculateInterestCents(
            principalCents = principalCents,
            interestType = interestType,
            interestRateBps = interestRateBps,
            durationMonths = durationMonths,
        )
        val totalInterestCents = nativeInterestCents + myInterestCents
        val totalPayableCents = principalCents + totalInterestCents

        val installmentCount = when (frequency) {
            RepaymentFrequency.MONTHLY -> durationMonths
            RepaymentFrequency.BI_MONTHLY -> durationMonths * 2
        }

        val dueDates = when (frequency) {
            RepaymentFrequency.MONTHLY -> generateMonthlyDates(disbursementDate, installmentCount)
            RepaymentFrequency.BI_MONTHLY -> when (biMonthlyRule) {
                BiMonthlyRule.FIXED_15_END, BiMonthlyRule.NONE ->
                    generateFixed15AndMonthEndDates(disbursementDate, installmentCount)
                BiMonthlyRule.DISBURSEMENT_PLUS_15 ->
                    generateDisbursementPlus15Dates(disbursementDate, installmentCount)
            }
        }

        val baseAmountCents = totalPayableCents / installmentCount.toLong()
        val remainderCents = totalPayableCents % installmentCount.toLong()

        val drafts = dueDates.mapIndexed { idx, dueDate ->
            val seq = idx + 1
            // Absorb exact rounding remainder into final installment so sum == totalPayableCents
            val amount = if (seq == installmentCount) {
                baseAmountCents + remainderCents
            } else {
                baseAmountCents
            }
            ScheduledInstallmentDraft(
                sequenceNumber = seq,
                dueDate = dueDate,
                expectedAmountCents = amount,
            )
        }

        return GeneratedLoanSchedule(
            principalCents = principalCents,
            nativeInterestCents = nativeInterestCents,
            myInterestCents = myInterestCents,
            totalInterestCents = totalInterestCents,
            totalPayableCents = totalPayableCents,
            installmentCount = installmentCount,
            installments = drafts,
        )
    }

    /**
     * Computes optional late fee for an overdue installment based on loan contract rules.
     */
    fun calculateLateFeeCents(
        expectedAmountCents: Long,
        lateFeeType: LateFeeType,
        lateFeeValue: Long,
    ): Long = when (lateFeeType) {
        LateFeeType.NONE -> 0L
        LateFeeType.FLAT_CENTS -> lateFeeValue.coerceAtLeast(0L)
        LateFeeType.PERCENT_BPS ->
            ((expectedAmountCents * lateFeeValue.coerceAtLeast(0L)) + 5_000L) / 10_000L
    }

    private fun generateMonthlyDates(start: LedgerDate, count: Int): List<LedgerDate> {
        return (1..count).map { monthOffset ->
            start.addMonthsClamped(monthOffset)
        }
    }

    /**
     * Fixed 15th & Month-End schedule: picks strictly future 15th or month-end anchors
     * after disbursementDate (e.g., Jan 31 -> Feb 15 -> Feb 28/29 -> Mar 15 -> Mar 31).
     */
    private fun generateFixed15AndMonthEndDates(start: LedgerDate, count: Int): List<LedgerDate> {
        val result = ArrayList<LedgerDate>(count)
        var cursorYear = start.year
        var cursorMonth = start.month

        // Check candidates in the starting month first
        val fifteenth = LedgerDate(cursorYear, cursorMonth, 15)
        val monthEnd = LedgerDate(cursorYear, cursorMonth, LedgerDate.daysInMonth(cursorYear, cursorMonth))
        if (fifteenth > start && result.size < count) {
            result.add(fifteenth)
        }
        if (monthEnd > start && result.size < count) {
            result.add(monthEnd)
        }

        while (result.size < count) {
            cursorMonth += 1
            if (cursorMonth > 12) {
                cursorMonth = 1
                cursorYear += 1
            }
            val mid = LedgerDate(cursorYear, cursorMonth, 15)
            result.add(mid)
            if (result.size < count) {
                val end = LedgerDate(cursorYear, cursorMonth, LedgerDate.daysInMonth(cursorYear, cursorMonth))
                result.add(end)
            }
        }
        return result
    }

    /**
     * Disbursement-anchored bi-monthly schedule:
     * Odd installments (1, 3, 5...): half-cycle (+15 days from previous month's clamped anchor).
     * Even installments (2, 4, 6...): full month cycle (disbursement day clamped to short months).
     * Example: Jan 31 -> Feb 15 -> Feb 28 -> Mar 15 -> Mar 31 -> Apr 15 -> Apr 30.
     */
    private fun generateDisbursementPlus15Dates(start: LedgerDate, count: Int): List<LedgerDate> {
        val result = ArrayList<LedgerDate>(count)
        for (i in 1..count) {
            val date = if (i % 2 == 1) {
                val monthBaseIndex = (i - 1) / 2
                val cycleStart = start.addMonthsClamped(monthBaseIndex)
                val halfStep = cycleStart.plusDays(15)
                val nextFullAnchor = start.addMonthsClamped(monthBaseIndex + 1)
                // Guard against February overlap where +15d could collide with clamped Feb 28
                if (halfStep >= nextFullAnchor) {
                    nextFullAnchor.plusDays(-14)
                } else {
                    halfStep
                }
            } else {
                val monthOffset = i / 2
                start.addMonthsClamped(monthOffset)
            }
            result.add(date)
        }
        return result
    }
}
