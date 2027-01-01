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
    BI_MONTHLY("Bi-Monthly (2×/mo)"),
    ONE_TIME("Custom Range");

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
    val topUpPrincipalCents: Long = 0L,
) {
    val primaryPrincipalCents: Long
        get() = (principalCents - topUpPrincipalCents).coerceAtLeast(0L)

    val isSplitFunded: Boolean
        get() = topUpPrincipalCents > 0L

    /** Primary principal + source native interest to be paid back to the primary funding source. */
    val sourcePaybackCents: Long
        get() = primaryPrincipalCents + nativeInterestCents

    /** Top-up principal recoup + personal interest income coming back to the lender. */
    val totalReturnToMeCents: Long
        get() = topUpPrincipalCents + myInterestCents
}

data class InstallmentSplit(
    val principalCents: Long,
    val nativeInterestCents: Long,
    val myInterestCents: Long,
    val topUpPrincipalCents: Long = 0L,
) {
    val primaryPrincipalCents: Long
        get() = (principalCents - topUpPrincipalCents).coerceAtLeast(0L)

    val isSplitFunded: Boolean
        get() = topUpPrincipalCents > 0L

    /** Amount owed back to the primary funding source for this term. */
    val sourcePaybackCents: Long
        get() = primaryPrincipalCents + nativeInterestCents

    /** Top-up principal recoup + lender net income coming back to the lender for this term. */
    val totalReturnToMeCents: Long
        get() = topUpPrincipalCents + myInterestCents

    val totalCents: Long
        get() = principalCents + nativeInterestCents + myInterestCents
}

/**
 * Deterministic <1-month (1–30 day custom date range) and 1-to-6-month repayment schedule generator
 * supporting One-Time custom range, Monthly (1x/mo), and Bi-Monthly (2x/mo) terms with exact
 * centavo allocation, optional 2-source split funding (primary + top-up recoup), short-month date
 * safety, and differentiated Money Source Native Interest vs. My Actual Interest income.
 */
object ScheduleGenerator {

    const val MIN_SHORT_TERM_DAYS = 1L
    const val MAX_SHORT_TERM_DAYS = 30L

    fun calculateInterestCents(
        principalCents: Long,
        interestType: InterestType,
        interestRateBps: Int,
        durationMonths: Int,
        termDays: Int? = null,
    ): Long = when (interestType) {
        InterestType.ZERO_INTEREST -> 0L
        InterestType.FLAT_TOTAL ->
            (principalCents * interestRateBps.toLong() + 5_000L) / 10_000L
        InterestType.FLAT_MONTHLY -> if (durationMonths == 0 && termDays != null) {
            (principalCents * interestRateBps.toLong() * termDays.toLong() + 150_000L) / 300_000L
        } else {
            (principalCents * interestRateBps.toLong() * durationMonths.toLong() + 5_000L) / 10_000L
        }
        InterestType.FLAT_BI_MONTHLY -> if (durationMonths == 0 && termDays != null) {
            (principalCents * interestRateBps.toLong() * termDays.toLong() + 75_000L) / 150_000L
        } else {
            (principalCents * interestRateBps.toLong() * (durationMonths.toLong() * 2L) + 5_000L) / 10_000L
        }
    }

    /**
     * Computes the effective blended native rate (in basis points, e.g. 380 = 3.80%) across the
     * full borrower [totalPrincipalCents] when native interest is charged only on the primary
     * source portion.
     */
    fun effectiveNativeRateBps(
        totalPrincipalCents: Long,
        nativeInterestCents: Long,
        nativeInterestType: InterestType,
        durationMonths: Int,
        termDays: Int? = null,
    ): Int {
        if (totalPrincipalCents <= 0L || nativeInterestCents <= 0L || nativeInterestType == InterestType.ZERO_INTEREST) {
            return 0
        }
        val num = nativeInterestCents * 10_000L
        val bpsLong = when (nativeInterestType) {
            InterestType.ZERO_INTEREST -> 0L
            InterestType.FLAT_TOTAL -> (num + totalPrincipalCents / 2L) / totalPrincipalCents
            InterestType.FLAT_MONTHLY -> if (durationMonths == 0 && termDays != null && termDays > 0) {
                val denom = totalPrincipalCents * termDays.toLong()
                (nativeInterestCents * 300_000L + denom / 2L) / denom
            } else {
                val denom = totalPrincipalCents * durationMonths.coerceAtLeast(1).toLong()
                (num + denom / 2L) / denom
            }
            InterestType.FLAT_BI_MONTHLY -> if (durationMonths == 0 && termDays != null && termDays > 0) {
                val denom = totalPrincipalCents * termDays.toLong()
                (nativeInterestCents * 150_000L + denom / 2L) / denom
            } else {
                val denom = totalPrincipalCents * (durationMonths.coerceAtLeast(1).toLong() * 2L)
                (num + denom / 2L) / denom
            }
        }
        return bpsLong.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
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
        customDueDate: LedgerDate? = null,
        topUpPrincipalCents: Long = 0L,
        myInterestCentsOverride: Long? = null,
    ): GeneratedLoanSchedule {
        require(principalCents > 0L) { "Principal must be greater than zero" }
        require(myInterestCentsOverride == null || myInterestCentsOverride >= 0L) {
            "My interest cannot be negative"
        }
        require(topUpPrincipalCents in 0L until principalCents) {
            "Top-up amount must be non-negative and less than total principal"
        }
        require(interestRateBps >= 0) { "Interest rate cannot be negative" }
        require(nativeInterestRateBps >= 0) { "Native interest rate cannot be negative" }

        val primaryPrincipalCents = principalCents - topUpPrincipalCents

        val isShortTerm = durationMonths == 0 || frequency == RepaymentFrequency.ONE_TIME
        if (isShortTerm) {
            require(durationMonths == 0) { "Short-term custom range loans must use durationMonths = 0" }
            val dueDate = requireNotNull(customDueDate) { "Due date is required for loans under 1 month" }
            val termDaysLong = disbursementDate.daysUntil(dueDate)
            require(termDaysLong in MIN_SHORT_TERM_DAYS..MAX_SHORT_TERM_DAYS) {
                "Custom date range must be between $MIN_SHORT_TERM_DAYS and $MAX_SHORT_TERM_DAYS days"
            }
            val termDays = termDaysLong.toInt()
            val nativeInterestCents = calculateInterestCents(
                principalCents = primaryPrincipalCents,
                interestType = nativeInterestType,
                interestRateBps = nativeInterestRateBps,
                durationMonths = 0,
                termDays = termDays,
            )
            val myInterestCents = myInterestCentsOverride ?: calculateInterestCents(
                principalCents = principalCents,
                interestType = interestType,
                interestRateBps = interestRateBps,
                durationMonths = 0,
                termDays = termDays,
            )
            val totalInterestCents = nativeInterestCents + myInterestCents
            val totalPayableCents = principalCents + totalInterestCents
            return GeneratedLoanSchedule(
                principalCents = principalCents,
                nativeInterestCents = nativeInterestCents,
                myInterestCents = myInterestCents,
                totalInterestCents = totalInterestCents,
                totalPayableCents = totalPayableCents,
                installmentCount = 1,
                installments = listOf(
                    ScheduledInstallmentDraft(
                        sequenceNumber = 1,
                        dueDate = dueDate,
                        expectedAmountCents = totalPayableCents,
                    )
                ),
                topUpPrincipalCents = topUpPrincipalCents,
            )
        }

        require(durationMonths in 1..6) { "Duration must be between 1 and 6 months" }

        val nativeInterestCents = calculateInterestCents(
            principalCents = primaryPrincipalCents,
            interestType = nativeInterestType,
            interestRateBps = nativeInterestRateBps,
            durationMonths = durationMonths,
        )
        val myInterestCents = myInterestCentsOverride ?: calculateInterestCents(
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
            RepaymentFrequency.ONE_TIME -> 1
        }

        val dueDates = when (frequency) {
            RepaymentFrequency.MONTHLY -> generateMonthlyDates(disbursementDate, installmentCount)
            RepaymentFrequency.BI_MONTHLY -> when (biMonthlyRule) {
                BiMonthlyRule.FIXED_15_END, BiMonthlyRule.NONE ->
                    generateFixed15AndMonthEndDates(disbursementDate, installmentCount)
                BiMonthlyRule.DISBURSEMENT_PLUS_15 ->
                    generateDisbursementPlus15Dates(disbursementDate, installmentCount)
            }
            RepaymentFrequency.ONE_TIME -> listOf(disbursementDate.plusDays(15))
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
            topUpPrincipalCents = topUpPrincipalCents,
        )
    }

    /**
     * Splits primary principal, top-up principal recoup, source native interest, and lender net
     * income across [installmentCount] terms with exact centavo allocation. Any rounding remainder
     * is absorbed into the final term so the sum across all installments equals the exact loan totals.
     */
    fun splitForInstallment(
        principalCents: Long,
        nativeInterestCents: Long,
        myInterestCents: Long,
        installmentCount: Int,
        sequenceNumber: Int,
        topUpPrincipalCents: Long = 0L,
    ): InstallmentSplit {
        val count = installmentCount.coerceAtLeast(1).toLong()
        val isFinal = sequenceNumber >= count
        val safeTopUp = topUpPrincipalCents.coerceIn(0L, principalCents.coerceAtLeast(0L))
        val primaryPrincipal = (principalCents - safeTopUp).coerceAtLeast(0L)
        fun share(total: Long): Long {
            val base = total / count
            return if (isFinal) base + (total % count) else base
        }
        val primaryShare = share(primaryPrincipal)
        val topUpShare = share(safeTopUp)
        return InstallmentSplit(
            principalCents = primaryShare + topUpShare,
            nativeInterestCents = share(nativeInterestCents),
            myInterestCents = share(myInterestCents),
            topUpPrincipalCents = topUpShare,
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
