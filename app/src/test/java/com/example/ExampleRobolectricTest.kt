package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.Borrower
import com.example.data.FundingSource
import com.example.data.Installment
import com.example.data.LedgerBackupCodec
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.data.PaymentReceipt
import com.example.data.ReceiptExportEngine
import com.example.domain.InterestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name is Sledger`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Sledger", appName)
    }

    @Test
    fun `opens straight to dashboard with source breakdown and zero sign-in`() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("dashboard_total_collectible")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Zero sign-in or startup lock gate
        assertEquals(
            "Sign-in prompt should never appear",
            0,
            composeRule.onAllNodesWithText("Sign in", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            "Launch lock screen should never appear",
            0,
            composeRule.onAllNodesWithTag("lock_screen_title").fetchSemanticsNodes().size,
        )

        composeRule.onNodeWithTag("dashboard_total_collectible").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_source_payback").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_my_income").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_source_breakdown").assertIsDisplayed()
        assertTrue(
            "Expected Shopee SPayLater row on front page without Principal prefix",
            composeRule.onAllNodesWithText("Shopee SPayLater").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "Expected BillEase row on front page without Principal prefix",
            composeRule.onAllNodesWithText("BillEase").fetchSemanticsNodes().isNotEmpty(),
        )
        assertEquals(
            "Principal prefix should be removed from money source rows",
            0,
            composeRule.onAllNodesWithText("Principal - ", substring = true).fetchSemanticsNodes().size,
        )
        assertEquals(
            "Floating plus button above navigation should be removed",
            0,
            composeRule.onAllNodesWithTag("fab_issue_loan").fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("empty_state_issue_loan_button"))
        composeRule.onNodeWithTag("empty_state_issue_loan_button").assertIsDisplayed()

        // Navigate across tabs smoothly
        composeRule.onNodeWithTag("nav_tab_vault").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("SMART NOTIFICATIONS").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("toggle_alert_due").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_alert_overdue").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_alert_source").assertExists()

        composeRule.onNodeWithTag("nav_tab_borrowers").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_borrower_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("add_borrower_button").assertIsDisplayed()
        composeRule.onNodeWithTag("add_borrower_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dialog_borrower_name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dialog_borrower_name").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_borrower_phone").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_borrower_notes").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_borrower_save_button").assertIsDisplayed()
        composeRule.onAllNodesWithText("Cancel")[0].performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dashboard_lazy_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_total_collectible"))
        composeRule.onNodeWithTag("dashboard_total_collectible").assertIsDisplayed()
    }

    @Test
    fun `json backup codec round trips funding sources and rejects invalid files`() {
        val borrowers = listOf(Borrower("brw_1", "Juan Dela Cruz", "09171234567", "VIP"))
        val loans = listOf(
            Loan(
                id = "loan_1",
                borrowerId = "brw_1",
                borrowerName = "Juan Dela Cruz",
                principalCents = 1_000_000L,
                interestRateBps = 500,
                nativeInterestType = "FLAT_MONTHLY",
                nativeInterestRateBps = 300,
                nativeInterestCents = 30_000L,
                myInterestCents = 50_000L,
                disbursementDateIso = "2026-01-15",
                totalInterestCents = 80_000L,
                totalPayableCents = 1_080_000L,
                remainingBalanceCents = 1_080_000L,
                installmentCount = 1,
                status = LoanStatus.ACTIVE.name,
                fundingSource = FundingSource.SHOPEE_SPAYLATER.name,
            ),
            Loan(
                id = "loan_2",
                borrowerId = "brw_1",
                borrowerName = "Juan Dela Cruz",
                principalCents = 500_000L,
                disbursementDateIso = "2026-01-20",
                totalInterestCents = 25_000L,
                myInterestCents = 25_000L,
                totalPayableCents = 525_000L,
                remainingBalanceCents = 525_000L,
                installmentCount = 1,
                status = LoanStatus.ACTIVE.name,
                fundingSource = FundingSource.OTHERS.name,
                fundingSourceCustom = "BPI Credit Card 2026 EXTRA",
            ),
        )
        val installments = listOf(
            Installment("loan_1_01", "loan_1", 1, "2026-02-15", 1_080_000L)
        )
        val logs = listOf(
            AuditLog("log_1", "loan_1", "Juan Dela Cruz", null, AuditActionType.LOAN_CREATED.name, 1_080_000L, "Issued"),
            AuditLog("log_2", null, "Juan Dela Cruz", null, AuditActionType.LOAN_DELETED.name, 0L, "Deleted"),
        )

        val receipts = listOf(
            PaymentReceipt(
                id = "rcpt_1",
                receiptNumber = "SLG-20260215-ABCD",
                loanId = "loan_1",
                borrowerName = "Juan Dela Cruz",
                borrowerPhone = "09171234567",
                fundingSource = FundingSource.SHOPEE_SPAYLATER.name,
                fundingSourceLabel = "Shopee SPayLater",
                paymentMode = "Month Full",
                amountPaidCents = 360_000L,
                coveredInstallmentsSummary = "#01 · Paid in full (₱3,600.00)",
                principalCents = 1_000_000L,
                sourcePaybackCents = 1_030_000L,
                myInterestCents = 50_000L,
                totalDueWithFeesCents = 1_080_000L,
                totalPaidAfterCents = 360_000L,
                remainingBalanceAfterCents = 720_000L,
                paidInstallmentsAfter = 1,
                totalInstallments = 3,
                lateFeeSnapshotCents = 0L,
                note = "GCash Ref #998877",
                proofImagePath = "/tmp/proof_sample.jpg",
                createdAtMillis = 123456L,
            ),
        )

        val json = LedgerBackupCodec.encode(
            borrowers = borrowers,
            loans = loans,
            installments = installments,
            auditLogs = logs,
            receipts = receipts,
            exportedAtMillis = 123456L,
        )
        val decoded = LedgerBackupCodec.decode(json).getOrThrow()

        assertEquals(5, decoded.schemaVersion)
        assertEquals(1, decoded.borrowers.size)
        assertEquals("Juan Dela Cruz", decoded.borrowers.first().fullName)
        assertEquals(2, decoded.loans.size)
        assertEquals(FundingSource.SHOPEE_SPAYLATER, decoded.loans[0].parsedFundingSource)
        assertEquals("Shopee SPayLater", decoded.loans[0].fundingSourceLabel)
        assertEquals(300, decoded.loans[0].nativeInterestRateBps)
        assertEquals(30_000L, decoded.loans[0].nativeInterestCents)
        assertEquals(50_000L, decoded.loans[0].effectiveMyInterestCents)
        assertEquals(1_030_000L, decoded.loans[0].sourcePaybackCents)
        assertEquals(FundingSource.OTHERS, decoded.loans[1].parsedFundingSource)
        assertEquals(FundingSource.MAX_CUSTOM_LABEL_LENGTH, decoded.loans[1].fundingSourceCustom?.length)
        assertEquals("BPI Credit Card 2026", decoded.loans[1].fundingSourceLabel)
        assertEquals(1, decoded.installments.size)
        assertEquals(2, decoded.auditLogs.size)
        assertEquals(AuditActionType.LOAN_DELETED, decoded.auditLogs[1].parsedActionType)
        assertEquals(1, decoded.receipts.size)
        assertEquals("SLG-20260215-ABCD", decoded.receipts[0].receiptNumber)
        assertEquals(360_000L, decoded.receipts[0].amountPaidCents)
        assertEquals("GCash Ref #998877", decoded.receipts[0].note)
        assertEquals("/tmp/proof_sample.jpg", decoded.receipts[0].proofImagePath)

        assertTrue(LedgerBackupCodec.decode("""{"format":"wrong"}""").isFailure)
    }

    @Test
    fun `backup codec round trips split funding v5 and supports legacy v4`() {
        val borrower = Borrower(id = "brw_split", fullName = "Juan Cruz")
        val splitLoan = Loan(
            id = "loan_split",
            borrowerId = "brw_split",
            borrowerName = "Juan Cruz",
            principalCents = 1_000_000L,
            disbursementDateIso = "2027-01-01",
            totalInterestCents = 499_900L,
            totalPayableCents = 1_499_900L,
            remainingBalanceCents = 1_499_900L,
            fundingSource = FundingSource.BILLEASE.name,
            nativeInterestType = InterestType.FLAT_MONTHLY.name,
            nativeInterestRateBps = 422,
            nativeInterestCents = 189_900L,
            myInterestCents = 310_000L,
            topUpSource = FundingSource.MY_SAVINGS.name,
            topUpPrincipalCents = 100_000L,
        )
        val encoded = LedgerBackupCodec.encode(
            borrowers = listOf(borrower),
            loans = listOf(splitLoan),
            installments = emptyList(),
            auditLogs = emptyList(),
            receipts = emptyList(),
        )
        val decoded = LedgerBackupCodec.decode(encoded).getOrThrow()
        assertEquals(5, decoded.schemaVersion)
        assertEquals(FundingSource.MY_SAVINGS.name, decoded.loans.first().topUpSource)
        assertEquals(100_000L, decoded.loans.first().topUpPrincipalCents)
        assertEquals(900_000L, decoded.loans.first().primaryPrincipalCents)
        assertEquals(1_089_900L, decoded.loans.first().sourcePaybackCents)

        val legacyV4 = """
            {
              "format": "sledger_backup",
              "schemaVersion": 4,
              "exportedAtMillis": 1700000000000,
              "borrowers": [],
              "loans": [
                {
                  "id": "loan_old",
                  "borrowerId": "brw_old",
                  "borrowerName": "Old Borrower",
                  "principalCents": 500000,
                  "interestType": "FLAT_MONTHLY",
                  "interestRateBps": 500,
                  "durationMonths": 3,
                  "frequency": "MONTHLY",
                  "disbursementDateIso": "2026-10-01",
                  "totalInterestCents": 75000,
                  "totalPayableCents": 575000,
                  "remainingBalanceCents": 575000,
                  "installmentCount": 3,
                  "status": "ACTIVE"
                }
              ],
              "installments": [],
              "auditLogs": []
            }
        """.trimIndent()
        val oldDecoded = LedgerBackupCodec.decode(legacyV4).getOrThrow()
        assertEquals(4, oldDecoded.schemaVersion)
        assertNull(oldDecoded.loans.first().topUpSource)
        assertEquals(0L, oldDecoded.loans.first().topUpPrincipalCents)
        assertEquals(500_000L, oldDecoded.loans.first().primaryPrincipalCents)

        val malformedSplit = """
            {
              "format": "sledger_backup",
              "schemaVersion": 5,
              "exportedAtMillis": 1700000000000,
              "borrowers": [],
              "loans": [
                {
                  "id": "loan_bad_split",
                  "borrowerId": "brw_1",
                  "borrowerName": "Split Test",
                  "principalCents": 100000,
                  "interestType": "ZERO_INTEREST",
                  "interestRateBps": 0,
                  "durationMonths": 1,
                  "frequency": "MONTHLY",
                  "disbursementDateIso": "2027-01-01",
                  "totalInterestCents": 0,
                  "totalPayableCents": 100000,
                  "remainingBalanceCents": 100000,
                  "installmentCount": 1,
                  "status": "ACTIVE",
                  "topUpSource": "MY_SAVINGS",
                  "topUpPrincipalCents": 250000
                }
              ],
              "installments": [],
              "auditLogs": []
            }
        """.trimIndent()
        val clamped = LedgerBackupCodec.decode(malformedSplit).getOrThrow().loans.first()
        assertEquals(99_999L, clamped.topUpPrincipalCents)
        assertEquals(1L, clamped.primaryPrincipalCents)
    }

    @Test
    fun `receipt export engine renders high-res bitmap safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val receipt = PaymentReceipt(
            id = "rcpt_render",
            receiptNumber = "SLG-20260301-1234",
            loanId = "loan_render",
            borrowerName = "Maria Santos",
            borrowerPhone = "09189998888",
            fundingSource = FundingSource.BILLEASE.name,
            fundingSourceLabel = "BillEase",
            paymentMode = "Custom Payment",
            amountPaidCents = 500_000L,
            coveredInstallmentsSummary = "#01 · Paid in full, #02 · Partial",
            principalCents = 1_000_000L,
            sourcePaybackCents = 1_090_000L,
            myInterestCents = 150_000L,
            totalDueWithFeesCents = 1_240_000L,
            totalPaidAfterCents = 500_000L,
            remainingBalanceAfterCents = 740_000L,
            paidInstallmentsAfter = 1,
            totalInstallments = 3,
            lateFeeSnapshotCents = 0L,
            note = "Paid via Maya transfer",
            proofImagePath = "",
            createdAtMillis = 1_772_352_000_000L,
        )

        val bitmap = ReceiptExportEngine.renderReceiptBitmap(context, receipt)
        assertEquals(1080, bitmap.width)
        assertTrue(bitmap.height >= 1260)
        bitmap.recycle()
    }
}
