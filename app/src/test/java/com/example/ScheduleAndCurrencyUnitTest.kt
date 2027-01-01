package com.example

import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.Borrower
import com.example.data.FundingSource
import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.LedgerBackupCodec
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.data.PaymentReceipt
import com.example.data.ReceiptExportEngine
import com.example.domain.BiMonthlyRule
import com.example.domain.CurrencyFormatter
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.RepaymentFrequency
import com.example.domain.ScheduleGenerator
import com.example.notifications.PaymentAlertScheduler
import com.example.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleAndCurrencyUnitTest {

    @Test
    fun biMonthlyFixed15AndEndHandlesFebruaryAndShortMonths() {
        val schedule = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 500,
            durationMonths = 2,
            frequency = RepaymentFrequency.BI_MONTHLY,
            biMonthlyRule = BiMonthlyRule.FIXED_15_END,
            disbursementDate = LedgerDate(2026, 1, 31),
        )

        assertEquals(4, schedule.installmentCount)
        assertEquals(100_000L, schedule.totalInterestCents)
        assertEquals(1_100_000L, schedule.totalPayableCents)
        assertEquals(
            listOf("2026-02-15", "2026-02-28", "2026-03-15", "2026-03-31"),
            schedule.installments.map { it.dueDate.toIsoString() },
        )
        assertEquals(schedule.totalPayableCents, schedule.installments.sumOf { it.expectedAmountCents })
    }

    @Test
    fun biMonthlyLeapYearFebruaryUses29thAndExactCentavoSum() {
        val schedule = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.ZERO_INTEREST,
            interestRateBps = 0,
            durationMonths = 3,
            frequency = RepaymentFrequency.BI_MONTHLY,
            biMonthlyRule = BiMonthlyRule.FIXED_15_END,
            disbursementDate = LedgerDate(2028, 1, 31),
        )

        assertEquals(6, schedule.installmentCount)
        assertEquals("2028-02-29", schedule.installments[1].dueDate.toIsoString())
        assertEquals(1_000_000L, schedule.installments.sumOf { it.expectedAmountCents })
        assertEquals(166_666L, schedule.installments[0].expectedAmountCents)
        assertEquals(166_670L, schedule.installments.last().expectedAmountCents)
    }

    @Test
    fun monthlyScheduleClampsJan31ToFeb28AndApr30() {
        val schedule = ScheduleGenerator.generate(
            principalCents = 600_000L,
            interestType = InterestType.FLAT_TOTAL,
            interestRateBps = 1000,
            durationMonths = 4,
            frequency = RepaymentFrequency.MONTHLY,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = LedgerDate(2026, 1, 31),
        )

        assertEquals(4, schedule.installmentCount)
        assertEquals(660_000L, schedule.totalPayableCents)
        assertEquals(
            listOf("2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31"),
            schedule.installments.map { it.dueDate.toIsoString() },
        )
    }

    @Test
    fun phpCurrencyFormattingAndParsingAreCentavoExact() {
        assertEquals("₱12,500.75", CurrencyFormatter.formatPhp(1_250_075L))
        assertEquals("-₱250.00", CurrencyFormatter.formatPhp(-25_000L))
        assertEquals(1_250_075L, CurrencyFormatter.parsePesosToCentsOrNull("12,500.75"))
        assertEquals(50_050L, CurrencyFormatter.parsePesosToCentsOrNull("500.5"))
        assertNull(CurrencyFormatter.parsePesosToCentsOrNull("12.345"))
        assertEquals(500L, ScheduleGenerator.calculateLateFeeCents(10_000L, LateFeeType.PERCENT_BPS, 500L))
    }

    @Test
    fun sevenDayAdvanceAlertEngineComputesExactLeadDatesAndUrgency() {
        val today = LedgerDate(2026, 2, 8)
        val activeLoan = Loan(
            id = "loan_1",
            borrowerId = "brw_1",
            borrowerName = "Maria Santos",
            principalCents = 500_000L,
            disbursementDateIso = "2026-01-15",
            totalPayableCents = 550_000L,
            remainingBalanceCents = 550_000L,
            status = LoanStatus.ACTIVE.name,
            locked = false,
        )
        val openInstallments = listOf(
            Installment("loan_1_01", "loan_1", 1, "2026-02-15", 275_000L, status = InstallmentStatus.PENDING.name),
            Installment("loan_1_02", "loan_1", 2, "2026-03-15", 275_000L, status = InstallmentStatus.PENDING.name),
        )

        val alerts = PaymentAlertScheduler.buildAlertItems(listOf(activeLoan), openInstallments, today)
        assertEquals(2, alerts.size)
        assertEquals("2026-02-08", alerts[0].alertDateIso)
        assertEquals(7L, alerts[0].daysUntilDue)
        assertTrue(alerts[0].isWithinSevenDays)
        assertEquals("In 7d", alerts[0].badgeText)

        assertEquals("2026-03-08", alerts[1].alertDateIso)
        assertFalse(alerts[1].isWithinSevenDays)
    }

    @Test
    fun nativeSourceInterestAndMyActualInterestCombineAndDifferentiateAccurately() {
        // ₱10,000 principal, 3% monthly native interest (source), 5% monthly my interest, 3 months
        val schedule = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 500,
            durationMonths = 3,
            frequency = RepaymentFrequency.MONTHLY,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = LedgerDate(2026, 3, 10),
            nativeInterestType = InterestType.FLAT_MONTHLY,
            nativeInterestRateBps = 300,
        )

        assertEquals(90_000L, schedule.nativeInterestCents)       // ₱900.00 native
        assertEquals(150_000L, schedule.myInterestCents)          // ₱1,500.00 my income
        assertEquals(1_090_000L, schedule.sourcePaybackCents)     // ₱10,900.00 due to source
        assertEquals(240_000L, schedule.totalInterestCents)       // ₱2,400.00 combined interest
        assertEquals(1_240_000L, schedule.totalPayableCents)      // ₱12,400.00 borrower total
        assertEquals(schedule.totalPayableCents, schedule.installments.sumOf { it.expectedAmountCents })
    }

    @Test
    fun ledgerDateUtcMillisRoundTripsPastAndFutureDatesExactly() {
        val dates = listOf(
            LedgerDate(2020, 1, 1),
            LedgerDate(2024, 2, 29),
            LedgerDate(2026, 3, 15),
            LedgerDate(2028, 12, 31),
        )
        dates.forEach { date ->
            val millis = date.toUtcMillis()
            val roundTripped = LedgerDate.fromUtcMillis(millis)
            assertEquals("Round-trip failed for $date", date, roundTripped)
        }
    }

    @Test
    fun biMonthlyNativeInterestAppliesTwicePerMonthAlongsideMyInterest() {
        // ₱10,000 principal, 2% bi-monthly native (6 periods in 3 months = ₱1,200), 5% monthly my interest (= ₱1,500)
        val schedule = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 500,
            durationMonths = 3,
            frequency = RepaymentFrequency.BI_MONTHLY,
            biMonthlyRule = BiMonthlyRule.FIXED_15_END,
            disbursementDate = LedgerDate(2026, 3, 10),
            nativeInterestType = InterestType.FLAT_BI_MONTHLY,
            nativeInterestRateBps = 200,
        )

        assertEquals(120_000L, schedule.nativeInterestCents)
        assertEquals(150_000L, schedule.myInterestCents)
        assertEquals(1_120_000L, schedule.sourcePaybackCents)
        assertEquals(270_000L, schedule.totalInterestCents)
        assertEquals(1_270_000L, schedule.totalPayableCents)
        assertEquals(schedule.totalPayableCents, schedule.installments.sumOf { it.expectedAmountCents })
    }

    @Test
    fun receiptFormattingIncludesAllCriticalPaymentAndSourceFields() {
        val number = PaymentReceipt.generateReceiptNumber(LedgerDate(2026, 3, 1), "abcd1234")
        assertEquals("SLG-20260301-ABCD", number)

        val receipt = PaymentReceipt(
            id = "rcpt_test",
            receiptNumber = number,
            loanId = "loan_1",
            borrowerName = "Ana Reyes",
            borrowerPhone = "09170001111",
            fundingSource = FundingSource.SHOPEE_SLOAN.name,
            fundingSourceLabel = "Shopee SLoan",
            paymentMode = "Month Full",
            amountPaidCents = 413_333L,
            coveredInstallmentsSummary = "#01 · Paid in full (₱4,133.33)",
            principalCents = 1_000_000L,
            sourcePaybackCents = 1_090_000L,
            myInterestCents = 150_000L,
            totalDueWithFeesCents = 1_240_000L,
            totalPaidAfterCents = 413_333L,
            remainingBalanceAfterCents = 826_667L,
            paidInstallmentsAfter = 1,
            totalInstallments = 3,
            lateFeeSnapshotCents = 0L,
            note = "GCash ref 778899",
            proofImagePath = "/files/payment_proofs/proof_1.jpg",
            createdAtMillis = 1_772_352_000_000L,
        )

        val formatted = ReceiptExportEngine.formatReceiptText(receipt)
        assertTrue(formatted.contains(number))
        assertTrue(formatted.contains("Ana Reyes"))
        assertTrue(formatted.contains("Shopee SLoan"))
        assertTrue(formatted.contains("₱4,133.33"))
        assertTrue(formatted.contains("₱8,266.67"))
        assertTrue(formatted.contains("₱10,900.00"))
        assertTrue(formatted.contains("GCash ref 778899"))
        assertTrue(formatted.contains("Proof of Payment"))
    }

    @Test
    fun smartAlertComputesProportionalMoneySourcePaybackShare() {
        // Principal ₱10,000 + Native ₱900 = Source Payback ₱10,900; My Income ₱1,500; Total ₱12,400
        val loan = Loan(
            id = "loan_src",
            borrowerId = "brw_1",
            borrowerName = "Carlos Lim",
            principalCents = 1_000_000L,
            nativeInterestCents = 90_000L,
            myInterestCents = 150_000L,
            totalInterestCents = 240_000L,
            totalPayableCents = 1_240_000L,
            remainingBalanceCents = 1_240_000L,
            disbursementDateIso = "2026-02-01",
            fundingSource = FundingSource.SHOPEE_SPAYLATER.name,
            status = LoanStatus.ACTIVE.name,
        )
        val inst = Installment(
            id = "loan_src_01",
            loanId = "loan_src",
            sequenceNumber = 1,
            dueDateIso = "2026-03-01",
            expectedAmountCents = 620_000L, // exactly half of total
            status = InstallmentStatus.PENDING.name,
        )

        val share = PaymentAlertScheduler.computeInstallmentSourcePaybackShare(loan, inst)
        assertEquals(545_000L, share) // exactly half of ₱10,900.00 = ₱5,450.00

        val alerts = PaymentAlertScheduler.buildAlertItems(
            loans = listOf(loan),
            openInstallments = listOf(inst),
            today = LedgerDate(2026, 2, 26),
        )
        assertEquals(1, alerts.size)
        assertEquals("Shopee SPayLater", alerts[0].fundingSourceLabel)
        assertEquals(545_000L, alerts[0].sourcePaybackShareCents)
        assertEquals(3L, alerts[0].daysUntilDue)
    }

    @Test
    fun shortTermDateRangeLoanGeneratesSingleInstallmentWithProratedInterest() {
        val start = LedgerDate(2026, 12, 12)
        val due = LedgerDate(2026, 12, 25) // 13 days
        val prorated = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 500, // 5% per 30 days -> 10,000 * 0.05 * 13 / 30 = 216.67
            durationMonths = 0,
            frequency = RepaymentFrequency.ONE_TIME,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = start,
            customDueDate = due,
        )
        assertEquals(1, prorated.installmentCount)
        assertEquals("2026-12-25", prorated.installments.first().dueDate.toIsoString())
        assertEquals(21_667L, prorated.myInterestCents)
        assertEquals(1_021_667L, prorated.totalPayableCents)
        assertEquals(1_021_667L, prorated.installments.first().expectedAmountCents)

        val flatTotal = ScheduleGenerator.generate(
            principalCents = 500_000L,
            interestType = InterestType.FLAT_TOTAL,
            interestRateBps = 1000,
            durationMonths = 0,
            frequency = RepaymentFrequency.ONE_TIME,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = start,
            customDueDate = LedgerDate(2027, 1, 11), // 30 days across year boundary
        )
        assertEquals(1, flatTotal.installmentCount)
        assertEquals(50_000L, flatTotal.myInterestCents)
        assertEquals(550_000L, flatTotal.totalPayableCents)
        assertEquals("2027-01-11", flatTotal.installments.first().dueDate.toIsoString())

        val zeroInterest = ScheduleGenerator.generate(
            principalCents = 250_000L,
            interestType = InterestType.ZERO_INTEREST,
            interestRateBps = 0,
            durationMonths = 0,
            frequency = RepaymentFrequency.ONE_TIME,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = start,
            customDueDate = LedgerDate(2026, 12, 13), // 1 day
        )
        assertEquals(0L, zeroInterest.totalInterestCents)
        assertEquals(250_000L, zeroInterest.totalPayableCents)
    }

    @Test
    fun shortTermDateRangeRejectsInvalidOrOver30DayRange() {
        val start = LedgerDate(2026, 12, 12)
        val invalidDueDates = listOf(
            LedgerDate(2026, 12, 12), // 0 days
            LedgerDate(2026, 12, 10), // negative
            LedgerDate(2027, 1, 12),  // 31 days
        )
        invalidDueDates.forEach { badDue ->
            val threw = try {
                ScheduleGenerator.generate(
                    principalCents = 100_000L,
                    interestType = InterestType.ZERO_INTEREST,
                    interestRateBps = 0,
                    durationMonths = 0,
                    frequency = RepaymentFrequency.ONE_TIME,
                    biMonthlyRule = BiMonthlyRule.NONE,
                    disbursementDate = start,
                    customDueDate = badDue,
                )
                false
            } catch (_: IllegalArgumentException) {
                true
            }
            assertTrue("Expected IllegalArgumentException for $badDue", threw)
        }
    }

    @Test
    fun splitForInstallmentComputesExactPerTermSharesForBiMonthlyLoan() {
        // Matches 5m Bi-Monthly (10 terms): ₱20,000 principal, ₱5,000 native, ₱5,000 net -> ₱3,000/term
        val split = ScheduleGenerator.splitForInstallment(
            principalCents = 2_000_000L,
            nativeInterestCents = 500_000L,
            myInterestCents = 500_000L,
            installmentCount = 10,
            sequenceNumber = 1,
        )
        assertEquals(200_000L, split.principalCents)
        assertEquals(50_000L, split.nativeInterestCents)
        assertEquals(50_000L, split.myInterestCents)
        assertEquals(250_000L, split.sourcePaybackCents)
        assertEquals(300_000L, split.totalCents)
    }

    @Test
    fun splitForInstallmentAbsorbsCentavoRemaindersIntoFinalTerm() {
        val principal = 1_000_000L // ₱10,000.00 / 3
        val native = 100_000L      // ₱1,000.00 / 3
        val myIncome = 150_001L    // ₱1,500.01 / 3
        val splits = (1..3).map { seq ->
            ScheduleGenerator.splitForInstallment(
                principalCents = principal,
                nativeInterestCents = native,
                myInterestCents = myIncome,
                installmentCount = 3,
                sequenceNumber = seq,
            )
        }
        assertEquals(principal, splits.sumOf { it.principalCents })
        assertEquals(native, splits.sumOf { it.nativeInterestCents })
        assertEquals(myIncome, splits.sumOf { it.myInterestCents })
        assertEquals(principal + native + myIncome, splits.sumOf { it.totalCents })
        // First two terms share identical base amounts; final term takes remainder
        assertEquals(333_333L, splits[0].principalCents)
        assertEquals(333_334L, splits[2].principalCents)
    }

    @Test
    fun splitFundedBillEase9kPlusSavings1kMatchesUserScenario() {
        // Loaner needs ₱10,000 for 5m Monthly: BillEase ₱9,000 @ 4.22%/mo + My Savings ₱1,000 top-up
        // My Actual Interest on full ₱10,000 = 6.20%/mo -> ₱3,100.00
        val schedule = ScheduleGenerator.generate(
            principalCents = 1_000_000L,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 620,
            durationMonths = 5,
            frequency = RepaymentFrequency.MONTHLY,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = LedgerDate(2027, 1, 1),
            nativeInterestType = InterestType.FLAT_MONTHLY,
            nativeInterestRateBps = 422,
            topUpPrincipalCents = 100_000L,
        )

        assertTrue(schedule.isSplitFunded)
        assertEquals(900_000L, schedule.primaryPrincipalCents)
        assertEquals(100_000L, schedule.topUpPrincipalCents)
        assertEquals(189_900L, schedule.nativeInterestCents)       // ₱9,000 × 4.22% × 5 = ₱1,899.00
        assertEquals(1_089_900L, schedule.sourcePaybackCents)      // ₱10,899.00 due to BillEase
        assertEquals(310_000L, schedule.myInterestCents)           // ₱10,000 × 6.20% × 5 = ₱3,100.00
        assertEquals(410_000L, schedule.totalReturnToMeCents)      // ₱1,000 recoup + ₱3,100 net = ₱4,100.00
        assertEquals(1_499_900L, schedule.totalPayableCents)       // ₱14,999.00 total borrower pays
        assertEquals(schedule.totalPayableCents, schedule.installments.sumOf { it.expectedAmountCents })

        val effectiveBps = ScheduleGenerator.effectiveNativeRateBps(
            totalPrincipalCents = 1_000_000L,
            nativeInterestCents = schedule.nativeInterestCents,
            nativeInterestType = InterestType.FLAT_MONTHLY,
            durationMonths = 5,
            termDays = null,
        )
        assertEquals(380, effectiveBps) // 1899 / (10000 * 5) = 0.03798 -> 3.80%/mo blended

        val firstSplit = ScheduleGenerator.splitForInstallment(
            principalCents = 1_000_000L,
            nativeInterestCents = schedule.nativeInterestCents,
            myInterestCents = schedule.myInterestCents,
            installmentCount = 5,
            sequenceNumber = 1,
            topUpPrincipalCents = 100_000L,
        )
        assertEquals(180_000L, firstSplit.primaryPrincipalCents)   // ₱1,800/mo
        assertEquals(20_000L, firstSplit.topUpPrincipalCents)      // ₱200/mo recoup
        assertEquals(37_980L, firstSplit.nativeInterestCents)      // ₱379.80/mo native
        assertEquals(62_000L, firstSplit.myInterestCents)          // ₱620/mo net
        assertEquals(217_980L, firstSplit.sourcePaybackCents)      // ₱2,179.80/mo due to BillEase
        assertEquals(82_000L, firstSplit.totalReturnToMeCents)     // ₱820/mo back to me
        assertEquals(299_980L, firstSplit.totalCents)              // ₱2,999.80/mo total
    }

    @Test
    fun splitFundingAbsorbsCentavoRemaindersForUneven3TermLoan() {
        val topUp = 100_000L // ₱1,000 / 3 -> 333.33, 333.33, 333.34
        val principal = 1_000_000L
        val splits = (1..3).map { seq ->
            ScheduleGenerator.splitForInstallment(
                principalCents = principal,
                nativeInterestCents = 100_000L,
                myInterestCents = 150_000L,
                installmentCount = 3,
                sequenceNumber = seq,
                topUpPrincipalCents = topUp,
            )
        }
        assertEquals(topUp, splits.sumOf { it.topUpPrincipalCents })
        assertEquals(principal - topUp, splits.sumOf { it.primaryPrincipalCents })
        assertEquals(principal, splits.sumOf { it.principalCents })
        assertEquals(33_333L, splits[0].topUpPrincipalCents)
        assertEquals(33_334L, splits[2].topUpPrincipalCents)
    }

    @Test
    fun desiredOverallInterestOverrideComputesExactMineMinusNative() {
        // User screenshot scenario: ₱9,000 total (BillEase ₱8,000 @ 4.22%/mo + ₱1,000 top-up), 5m Monthly
        // Desired Overall = 10%/mo -> ₱4,500.00 total (₱900.00/mo)
        // Native on ₱8,000 = ₱1,688.00 total (₱337.60/mo)
        // Mine = Overall - Native = ₱2,812.00 exact (₱562.40/mo), no bps rounding drift
        val totalPrincipal = 900_000L
        val topUp = 100_000L
        val nativeCents = ScheduleGenerator.calculateInterestCents(
            principalCents = totalPrincipal - topUp,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 422,
            durationMonths = 5,
        )
        val overallTargetCents = ScheduleGenerator.calculateInterestCents(
            principalCents = totalPrincipal,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = 1000,
            durationMonths = 5,
        )
        val exactMineCents = overallTargetCents - nativeCents
        val effMyBps = ScheduleGenerator.effectiveNativeRateBps(
            totalPrincipalCents = totalPrincipal,
            nativeInterestCents = exactMineCents,
            nativeInterestType = InterestType.FLAT_MONTHLY,
            durationMonths = 5,
        )

        val schedule = ScheduleGenerator.generate(
            principalCents = totalPrincipal,
            interestType = InterestType.FLAT_MONTHLY,
            interestRateBps = effMyBps,
            durationMonths = 5,
            frequency = RepaymentFrequency.MONTHLY,
            biMonthlyRule = BiMonthlyRule.NONE,
            disbursementDate = LedgerDate(2027, 1, 2),
            nativeInterestType = InterestType.FLAT_MONTHLY,
            nativeInterestRateBps = 422,
            topUpPrincipalCents = topUp,
            myInterestCentsOverride = exactMineCents,
        )

        assertEquals(168_800L, schedule.nativeInterestCents)
        assertEquals(281_200L, schedule.myInterestCents)
        assertEquals(450_000L, schedule.totalInterestCents)
        assertEquals(1_350_000L, schedule.totalPayableCents)
        assertEquals(625, effMyBps) // 6.25%/mo effective net rate
        assertEquals(schedule.totalPayableCents, schedule.installments.sumOf { it.expectedAmountCents })

        val perMonth = ScheduleGenerator.splitForInstallment(
            principalCents = schedule.principalCents,
            nativeInterestCents = schedule.nativeInterestCents,
            myInterestCents = schedule.myInterestCents,
            installmentCount = 5,
            sequenceNumber = 1,
            topUpPrincipalCents = topUp,
        )
        assertEquals(33_760L, perMonth.nativeInterestCents)  // ₱337.60/mo
        assertEquals(56_240L, perMonth.myInterestCents)      // ₱562.40/mo
        assertEquals(90_000L, perMonth.nativeInterestCents + perMonth.myInterestCents) // ₱900.00/mo overall
    }

    @Test
    fun appUpdateCompareVersionsHandlesSemanticPrefixesAndMultiDigits() {
        assertTrue(AppUpdateManager.compareVersions("1.0.9", "1.0.8") > 0)
        assertTrue(AppUpdateManager.compareVersions("v1.10.0", "1.2.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("V2.0", "1.9.9") > 0)
        assertEquals(0, AppUpdateManager.compareVersions("v1.0.8", "1.0.8"))
        assertEquals(0, AppUpdateManager.compareVersions("1.2", "1.2.0"))
        assertTrue(AppUpdateManager.compareVersions("1.0.7", "1.0.8") < 0)
    }

    @Test
    fun appUpdateNormalizeRepoInputParsesOwnerRepoAndUrls() {
        assertEquals("AntonFPG/Sledger", AppUpdateManager.normalizeRepoInput("AntonFPG/Sledger"))
        assertEquals("AntonFPG/Sledger", AppUpdateManager.normalizeRepoInput(" https://github.com/AntonFPG/Sledger/ "))
        assertEquals("AntonFPG/My-App_2", AppUpdateManager.normalizeRepoInput("github.com/AntonFPG/My-App_2.git"))
        assertNull(AppUpdateManager.normalizeRepoInput("invalid"))
        assertNull(AppUpdateManager.normalizeRepoInput("a/b/c"))
        assertNull(AppUpdateManager.normalizeRepoInput("https://evil.example/owner/repo"))
    }

    @Test
    fun settledShortTermSplitLoanRetainsBlendedNativeRateWithDueDateOverride() {
        // 15-day short-term loan: ₱10,000 total (₱8,000 BillEase @ 4%/mo + ₱2,000 Savings top-up)
        // Native on ₱8,000 for 15d = 8000 * 0.04 * 15 / 30 = ₱160.00 -> blended on ₱10,000 = 3.20%/mo
        val settledLoan = Loan(
            id = "loan_short_settled",
            borrowerId = "brw_1",
            borrowerName = "Test Borrower",
            principalCents = 1_000_000L,
            durationMonths = 0,
            frequency = RepaymentFrequency.ONE_TIME.name,
            disbursementDateIso = "2027-01-01",
            nextDueDateIso = null, // cleared after payoff
            totalInterestCents = 16_000L,
            totalPayableCents = 1_016_000L,
            remainingBalanceCents = 0L,
            installmentCount = 1,
            paidInstallmentCount = 1,
            status = LoanStatus.CLOSED_PAID.name,
            locked = true,
            fundingSource = FundingSource.BILLEASE.name,
            nativeInterestType = InterestType.FLAT_MONTHLY.name,
            nativeInterestRateBps = 400,
            nativeInterestCents = 16_000L,
            myInterestCents = 0L,
            topUpSource = FundingSource.MY_SAVINGS.name,
            topUpPrincipalCents = 200_000L,
        )
        assertEquals(320, settledLoan.effectiveBlendedNativeRateBps(dueDateIsoOverride = "2027-01-16"))
    }
}
