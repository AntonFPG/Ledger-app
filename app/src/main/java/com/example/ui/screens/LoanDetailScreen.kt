package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.data.PaymentReceipt
import com.example.data.ReceiptExportEngine
import com.example.data.VerdictType
import com.example.domain.CurrencyFormatter
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.PaymentAllocator
import com.example.domain.RepaymentFrequency
import com.example.domain.ScheduleGenerator
import com.example.domain.SmartPaymentMode
import com.example.ui.components.AnimatedCheckmarkBadge
import com.example.ui.components.AnimatedPhpAmount
import com.example.ui.components.AnimatedProgressTrack
import com.example.ui.components.FundingSourceTag
import com.example.ui.components.LedgerStatusStamp
import com.example.ui.components.MasterPasscodeSetupDialog
import com.example.ui.components.PaymentCelebrationBurst
import com.example.ui.components.PaymentReceiptModal
import com.example.ui.components.ProofOfPaymentPickerSection
import com.example.ui.components.SledgerCard
import com.example.ui.components.SledgerSectionLabel
import com.example.ui.components.SledgerTonalIconButton
import com.example.ui.components.SmartPaymentSheetDialog
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.StampTone
import com.example.ui.components.VerdictSignOffModal
import com.example.ui.components.formatTimestampShort
import com.example.ui.components.fundingSourceColor
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureLarge
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall
import com.example.ui.viewmodel.LedgerUiState
import com.example.ui.viewmodel.LoanDetailViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    viewModel: LoanDetailViewModel,
    onNavigateBack: () -> Unit,
    onLoanDeleted: () -> Unit,
) {
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val celebrationEvent by viewModel.celebrationEvent.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val today = remember { LedgerDate.today() }
    val ledgerColors = LocalLedgerColors.current

    var activeInstallmentDialog by remember { mutableStateOf<Installment?>(null) }
    var smartPaymentSheetMode by remember { mutableStateOf<SmartPaymentMode?>(null) }
    var viewingReceipt by remember { mutableStateOf<PaymentReceipt?>(null) }
    var pendingSealAfterReceipt by remember { mutableStateOf<Triple<VerdictType, Long, String>?>(null) }
    var forgiveDialogVisible by remember { mutableStateOf(false) }
    var deleteLoanDialogVisible by remember { mutableStateOf(false) }
    var showVerdictModal by remember { mutableStateOf(false) }
    var showInlinePasscodeSetup by remember { mutableStateOf(false) }
    var inlinePasscodeError by remember { mutableStateOf<String?>(null) }
    var verdictModalError by remember { mutableStateOf<String?>(null) }
    var pendingVerdictType by remember { mutableStateOf(VerdictType.FULLY_PAID) }
    var pendingSettlementCents by remember { mutableLongStateOf(0L) }
    var pendingVerdictNote by remember { mutableStateOf("") }
    var showPostCloseAdjustmentDialog by remember { mutableStateOf(false) }

    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(celebrationEvent?.id) {
        if (celebrationEvent != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    val loanTitle = (state as? LedgerUiState.Success)?.data?.loan?.borrowerName ?: "Loan"
                    Text(loanTitle, style = MaterialTheme.typography.headlineSmall)
                },
                navigationIcon = {
                    SledgerTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .testTag("loan_detail_back_button"),
                    )
                },
                actions = {
                    val hasLoan = (state as? LedgerUiState.Success)?.data?.loan != null
                    if (hasLoan) {
                        SledgerTonalIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete loan",
                            tint = ledgerColors.overdueInk,
                            onClick = { deleteLoanDialogVisible = true },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("delete_loan_button"),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (val current = state) {
                is LedgerUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                    }
                }
                is LedgerUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ledgerColors.overdueInk,
                        )
                    }
                }
                is LedgerUiState.Success -> {
                    val detail = current.data
                    val loan = detail.loan
                    if (loan == null) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("Loan not found.", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        val openVerdictOrSetup: (VerdictType, Long, String) -> Unit = { vType, settleCents, note ->
                            pendingVerdictType = vType
                            pendingSettlementCents = settleCents
                            pendingVerdictNote = note
                            verdictModalError = null
                            if (detail.adminProfile == null) {
                                inlinePasscodeError = null
                                showInlinePasscodeSetup = true
                            } else {
                                showVerdictModal = true
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 660.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // 1. Unified Soft Rounded Loan Summary Card + Payment Celebration Overlay
                            item(key = "contract_sheet") {
                                StaggeredReveal(index = 0) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        UnifiedLoanSummaryCard(
                                            loan = loan,
                                            today = today,
                                            singleDueDateIso = detail.installments.firstOrNull()?.dueDateIso,
                                        )
                                        PaymentCelebrationBurst(
                                            trigger = celebrationEvent,
                                            onFinished = { viewModel.clearCelebration() },
                                            modifier = Modifier.matchParentSize(),
                                        )
                                    }
                                }
                            }

                            // 2. Verdict Seal OR Pending Action OR Smart Payment Actions
                            if (loan.locked || loan.parsedStatus.isClosed) {
                                item(key = "sealed_certificate") {
                                    StaggeredReveal(index = 1) {
                                        UnifiedSealedCard(
                                            loan = loan,
                                            onAddAdjustment = { showPostCloseAdjustmentDialog = true },
                                        )
                                    }
                                }
                            } else if (loan.parsedStatus == LoanStatus.PENDING_VERIFICATION) {
                                item(key = "pending_verdict_banner") {
                                    StaggeredReveal(index = 1) {
                                        SledgerCard(
                                            shape = RoundedCornerShape(20.dp),
                                            containerColor = ledgerColors.pendingBg,
                                            borderColor = ledgerColors.pendingInk.copy(alpha = 0.30f),
                                            contentPadding = PaddingValues(16.dp),
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.VerifiedUser,
                                                        contentDescription = null,
                                                        tint = ledgerColors.pendingInk,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Text(
                                                        text = "READY TO SEAL",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ledgerColors.pendingInk,
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        openVerdictOrSetup(
                                                            loan.parsedVerdictType ?: VerdictType.FULLY_PAID,
                                                            loan.finalSettlementCents ?: loan.totalPaidCents,
                                                            loan.verdictNote.orEmpty(),
                                                        )
                                                    },
                                                    enabled = !isMutating,
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = ledgerColors.pendingInk,
                                                        contentColor = MaterialTheme.colorScheme.background,
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("sign_final_verdict_button"),
                                                ) {
                                                    Text("Verify & Seal Loan")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                item(key = "smart_payment_actions") {
                                    StaggeredReveal(index = 1) {
                                        SledgerCard(
                                            shape = RoundedCornerShape(20.dp),
                                            contentPadding = PaddingValues(14.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Button(
                                                    onClick = { smartPaymentSheetMode = SmartPaymentMode.MONTH_FULL },
                                                    enabled = !isMutating,
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1.4f)
                                                        .height(48.dp)
                                                        .testTag("smart_pay_button"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Payments,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Record Payment", style = MaterialTheme.typography.labelLarge)
                                                }
                                                OutlinedButton(
                                                    onClick = { forgiveDialogVisible = true },
                                                    enabled = !isMutating,
                                                    shape = RoundedCornerShape(14.dp),
                                                    border = BorderStroke(1.dp, ledgerColors.hairline),
                                                    modifier = Modifier
                                                        .weight(0.85f)
                                                        .height(48.dp)
                                                        .testTag("forgive_loan_button"),
                                                ) {
                                                    Text("Forgive", style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Grouped Schedule Checklist Card
                            item(key = "checklist_card") {
                                StaggeredReveal(index = 2) {
                                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                                        SledgerSectionLabel(
                                            text = "SCHEDULE (${detail.installments.size})",
                                            icon = Icons.Rounded.CalendarMonth,
                                            iconTint = if (loan.locked) ledgerColors.sealedInk else MaterialTheme.colorScheme.primary,
                                            trailing = {
                                                Text(
                                                    text = if (loan.locked) "LOCKED" else "TAP TO PAY",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (loan.locked) ledgerColors.sealedInk else MaterialTheme.colorScheme.primary,
                                                )
                                            },
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        detail.installments.forEachIndexed { idx, installment ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = ledgerColors.hairline)
                                            }
                                            FlatInstallmentRow(
                                                installment = installment,
                                                loan = loan,
                                                installmentCount = detail.installments.size.coerceAtLeast(1),
                                                loanLocked = loan.locked,
                                                today = today,
                                                onTap = {
                                                    if (!loan.locked && !installment.locked) {
                                                        activeInstallmentDialog = installment
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Receipts & Proofs Archive Card
                            if (detail.receipts.isNotEmpty()) {
                                item(key = "receipts_archive_card") {
                                    StaggeredReveal(index = 3) {
                                        SledgerCard(shape = RoundedCornerShape(20.dp)) {
                                            SledgerSectionLabel(
                                                text = "RECEIPTS & PROOFS (${detail.receipts.size})",
                                                icon = Icons.Rounded.Verified,
                                                iconTint = ledgerColors.sealedInk,
                                                trailing = {
                                                    Text(
                                                        text = "TAP TO VIEW",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ledgerColors.sealedInk,
                                                    )
                                                },
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            detail.receipts.forEachIndexed { idx, receipt ->
                                                if (idx > 0) {
                                                    HorizontalDivider(color = ledgerColors.hairline)
                                                }
                                                ReceiptArchiveRow(
                                                    receipt = receipt,
                                                    onClick = { viewingReceipt = receipt },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 5. Grouped Audit History Card
                            if (detail.loanAuditLogs.isNotEmpty()) {
                                item(key = "loan_audit_card") {
                                    StaggeredReveal(index = 4) {
                                        SledgerCard(shape = RoundedCornerShape(20.dp)) {
                                            SledgerSectionLabel(
                                                text = "HISTORY",
                                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            detail.loanAuditLogs.forEachIndexed { idx, log ->
                                                if (idx > 0) {
                                                    HorizontalDivider(color = ledgerColors.hairline)
                                                }
                                                FlatAuditLine(log = log)
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "detail_bottom_spacer") {
                                Spacer(modifier = Modifier.height(20.dp))
                            }
                        }

                        // Smart Payment Sheet (Pay Month Full, Custom Amount, Pay Full Loan + Required Proof)
                        val activeSmartMode = smartPaymentSheetMode
                        if (activeSmartMode != null && !loan.locked && !loan.parsedStatus.isClosed) {
                            SmartPaymentSheetDialog(
                                loan = loan,
                                installments = detail.installments,
                                initialMode = activeSmartMode,
                                isMutating = isMutating,
                                onDismiss = { smartPaymentSheetMode = null },
                                onConfirmPayment = { amountCents, mode, note, proofUri ->
                                    viewModel.recordSmartPayment(
                                        amountCents = amountCents,
                                        mode = mode,
                                        note = note,
                                        proofUri = proofUri,
                                    ) { result ->
                                        result.onSuccess { payResult ->
                                            smartPaymentSheetMode = null
                                            if (payResult.enteredPendingVerification) {
                                                pendingSealAfterReceipt = Triple(
                                                    VerdictType.FULLY_PAID,
                                                    payResult.totalPaidAfterCents,
                                                    note,
                                                )
                                            }
                                            viewingReceipt = payResult.receipt
                                        }
                                    }
                                },
                            )
                        }

                        // Record Payment / Late Fee Dialog (with required proof + overflow cascading)
                        val selectedInst = activeInstallmentDialog
                        if (selectedInst != null && !loan.locked) {
                            val fullPayoffCents = remember(loan, detail.installments) {
                                PaymentAllocator.computeFullPayoffCents(loan, detail.installments)
                            }
                            RecordPaymentDialog(
                                loan = loan,
                                installment = selectedInst,
                                maxLoanRemainingCents = fullPayoffCents,
                                today = today,
                                isMutating = isMutating,
                                onDismiss = { activeInstallmentDialog = null },
                                onPayFull = { note, proofUri ->
                                    val delta = selectedInst.remainingCents
                                    viewModel.recordPayment(
                                        targetInstallment = selectedInst,
                                        paymentDeltaCents = delta,
                                        note = note,
                                        proofUri = proofUri,
                                    ) { result ->
                                        result.onSuccess { payResult ->
                                            activeInstallmentDialog = null
                                            if (payResult.enteredPendingVerification) {
                                                pendingSealAfterReceipt = Triple(
                                                    VerdictType.FULLY_PAID,
                                                    payResult.totalPaidAfterCents,
                                                    note,
                                                )
                                            }
                                            viewingReceipt = payResult.receipt
                                        }
                                    }
                                },
                                onPayPartial = { partialCents, note, proofUri ->
                                    if (partialCents > selectedInst.remainingCents) {
                                        viewModel.recordSmartPayment(
                                            amountCents = partialCents,
                                            mode = SmartPaymentMode.CUSTOM_AMOUNT,
                                            note = note,
                                            proofUri = proofUri,
                                        ) { result ->
                                            result.onSuccess { payResult ->
                                                activeInstallmentDialog = null
                                                if (payResult.enteredPendingVerification) {
                                                    pendingSealAfterReceipt = Triple(
                                                        VerdictType.FULLY_PAID,
                                                        payResult.totalPaidAfterCents,
                                                        note,
                                                    )
                                                }
                                                viewingReceipt = payResult.receipt
                                            }
                                        }
                                    } else {
                                        viewModel.recordPayment(
                                            targetInstallment = selectedInst,
                                            paymentDeltaCents = partialCents,
                                            note = note,
                                            proofUri = proofUri,
                                        ) { result ->
                                            result.onSuccess { payResult ->
                                                activeInstallmentDialog = null
                                                if (payResult.enteredPendingVerification) {
                                                    pendingSealAfterReceipt = Triple(
                                                        VerdictType.FULLY_PAID,
                                                        payResult.totalPaidAfterCents,
                                                        note,
                                                    )
                                                }
                                                viewingReceipt = payResult.receipt
                                            }
                                        }
                                    }
                                },
                                onApplyLateFee = { feeCents, reason ->
                                    viewModel.updateLateFee(
                                        targetInstallment = selectedInst,
                                        newLateFeeCents = feeCents,
                                        reason = reason,
                                    ) { result ->
                                        result.onSuccess { activeInstallmentDialog = null }
                                    }
                                },
                            )
                        }

                        // Official Payment Receipt Modal (Download PNG, Share PNG, Share Text)
                        val activeReceipt = viewingReceipt
                        if (activeReceipt != null) {
                            PaymentReceiptModal(
                                receipt = activeReceipt,
                                isBusy = isMutating,
                                showSealHint = pendingSealAfterReceipt != null,
                                onDismiss = {
                                    viewingReceipt = null
                                    val queuedSeal = pendingSealAfterReceipt
                                    if (queuedSeal != null) {
                                        pendingSealAfterReceipt = null
                                        openVerdictOrSetup(queuedSeal.first, queuedSeal.second, queuedSeal.third)
                                    }
                                },
                                onDownloadPng = {
                                    viewModel.downloadReceiptPng(activeReceipt)
                                },
                                onShareImage = {
                                    viewModel.prepareShareReceiptImage(activeReceipt) { res ->
                                        res.onSuccess { uri ->
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                putExtra(Intent.EXTRA_SUBJECT, "Payment Receipt ${activeReceipt.receiptNumber}")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(sendIntent, "Share Payment Receipt"))
                                            }
                                        }
                                    }
                                },
                                onShareText = {
                                    val textBody = ReceiptExportEngine.formatReceiptText(activeReceipt)
                                    val textIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Payment Receipt ${activeReceipt.receiptNumber}")
                                        putExtra(Intent.EXTRA_TEXT, textBody)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(textIntent, "Share Receipt Summary"))
                                    }
                                },
                            )
                        }

                        if (forgiveDialogVisible && !loan.locked) {
                            EarlyVerdictProposalDialog(
                                loan = loan,
                                verdictType = VerdictType.FORGIVEN,
                                isMutating = isMutating,
                                onDismiss = { forgiveDialogVisible = false },
                                onProceedToPasscode = { settlementCents, note ->
                                    viewModel.initiatePendingVerdict(
                                        verdictType = VerdictType.FORGIVEN,
                                        proposedSettlementCents = settlementCents,
                                        note = note,
                                    ) { result ->
                                        result.onSuccess {
                                            forgiveDialogVisible = false
                                            openVerdictOrSetup(VerdictType.FORGIVEN, settlementCents, note)
                                        }
                                    }
                                },
                            )
                        }

                        if (showInlinePasscodeSetup && !loan.locked) {
                            MasterPasscodeSetupDialog(
                                title = "Set Seal PIN",
                                subtitle = "Create a 6-digit PIN used to seal closed loans.",
                                isBusy = isMutating,
                                errorMessage = inlinePasscodeError,
                                onDismiss = { showInlinePasscodeSetup = false },
                                onPasscodeConfirmed = { newPin ->
                                    inlinePasscodeError = null
                                    viewModel.initializeMasterPasscode(newPin) { result ->
                                        result.onSuccess {
                                            showInlinePasscodeSetup = false
                                            showVerdictModal = true
                                        }.onFailure { err ->
                                            inlinePasscodeError = err.localizedMessage ?: "Failed to create PIN."
                                        }
                                    }
                                },
                            )
                        }

                        if (showVerdictModal && detail.adminProfile != null && !loan.locked) {
                            VerdictSignOffModal(
                                borrowerName = loan.borrowerName,
                                verdictType = pendingVerdictType,
                                finalSettlementCents = pendingSettlementCents,
                                verdictNote = pendingVerdictNote,
                                isBusy = isMutating,
                                errorMessage = verdictModalError,
                                onDismiss = { showVerdictModal = false },
                                onSubmitPasscode = { candidate ->
                                    verdictModalError = null
                                    viewModel.sealWithMasterPasscode(
                                        adminProfile = detail.adminProfile,
                                        candidatePasscode = candidate,
                                        verdictType = pendingVerdictType,
                                        finalSettlementCents = pendingSettlementCents,
                                        verdictNote = pendingVerdictNote,
                                    ) { result ->
                                        result.onSuccess {
                                            showVerdictModal = false
                                        }.onFailure { err ->
                                            verdictModalError = err.localizedMessage ?: "Verification failed."
                                        }
                                    }
                                },
                            )
                        }

                        if (showPostCloseAdjustmentDialog && loan.locked) {
                            PostCloseAdjustmentDialog(
                                isMutating = isMutating,
                                onDismiss = { showPostCloseAdjustmentDialog = false },
                                onSubmit = { deltaCents, reason ->
                                    viewModel.appendPostCloseAdjustment(
                                        loan = loan,
                                        adjustmentDeltaCents = deltaCents,
                                        reason = reason,
                                    ) { result ->
                                        result.onSuccess { showPostCloseAdjustmentDialog = false }
                                    }
                                },
                            )
                        }

                        if (deleteLoanDialogVisible) {
                            AlertDialog(
                                onDismissRequest = { if (!isMutating) deleteLoanDialogVisible = false },
                                shape = RoundedCornerShape(22.dp),
                                containerColor = MaterialTheme.colorScheme.surface,
                                title = {
                                    Text("Delete Loan?", style = MaterialTheme.typography.headlineSmall)
                                },
                                text = {
                                    Text(
                                        text = "Permanently delete ${loan.borrowerName}'s loan (${CurrencyFormatter.formatPhp(loan.principalCents)}) and all its scheduled installments? This cannot be undone.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            viewModel.deleteLoan { res ->
                                                res.onSuccess {
                                                    deleteLoanDialogVisible = false
                                                    onLoanDeleted()
                                                }
                                            }
                                        },
                                        enabled = !isMutating,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ledgerColors.overdueInk,
                                            contentColor = MaterialTheme.colorScheme.background,
                                        ),
                                        modifier = Modifier.testTag("confirm_delete_loan_button"),
                                    ) {
                                        Text("Delete Loan")
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { deleteLoanDialogVisible = false },
                                        enabled = !isMutating,
                                    ) {
                                        Text("Cancel")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedLoanSummaryCard(
    loan: Loan,
    today: LedgerDate,
    singleDueDateIso: String? = null,
) {
    val ledgerColors = LocalLedgerColors.current
    val freqLabel = when {
        loan.isShortTerm -> "Custom Range"
        loan.parsedFrequency == RepaymentFrequency.MONTHLY -> "Monthly"
        else -> "Bi-Monthly"
    }
    val isOverdue = loan.isOverdueOn(today)
    val nextDueDate = LedgerDate.parseOrNull(loan.nextDueDateIso)
    val daysToNext = nextDueDate?.let { today.daysUntil(it) }
    val isDueSoon = !loan.locked && !loan.parsedStatus.isClosed && !isOverdue && daysToNext != null && daysToNext in 0L..7L

    val (stampLabel, stampTone, barColor) = when {
        loan.locked || loan.parsedStatus.isClosed -> Triple(loan.parsedStatus.displayLabel, StampTone.SEALED, ledgerColors.sealedInk)
        loan.parsedStatus == LoanStatus.PENDING_VERIFICATION -> Triple("Pending Seal", StampTone.PENDING, ledgerColors.pendingInk)
        isOverdue -> Triple("Overdue", StampTone.OVERDUE, ledgerColors.overdueInk)
        isDueSoon -> Triple(if (daysToNext == 0L) "Due Today" else "Due in ${daysToNext}d", StampTone.OVERDUE, ledgerColors.overdueInk)
        else -> Triple("Active", StampTone.ACTIVE, ledgerColors.activeInk)
    }

    SledgerCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (loan.locked) "SETTLED" else "REMAINING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LedgerStatusStamp(label = stampLabel, tone = stampTone)
            }

            AnimatedPhpAmount(
                amountCents = if (loan.locked) (loan.finalSettlementCents ?: loan.totalPaidCents)
                else loan.remainingBalanceCents,
                style = MonoFigureLarge,
                color = if (loan.locked) ledgerColors.sealedInk else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("loan_detail_balance"),
            )

            AnimatedProgressTrack(
                progress = loan.progressFraction,
                color = barColor,
                height = 6.dp,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, ledgerColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (loan.isSplitFunded) "Sources" else "Source",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FundingSourceTag(
                                source = loan.parsedFundingSource,
                                label = loan.fundingSourceLabel,
                            )
                            val topUpSrc = loan.parsedTopUpSource
                            val topUpLbl = loan.topUpSourceShortLabel
                            if (loan.isSplitFunded && topUpSrc != null && topUpLbl != null) {
                                FundingSourceTag(
                                    source = topUpSrc,
                                    label = "+$topUpLbl",
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = ledgerColors.hairline)
                    val sourceAccent = fundingSourceColor(loan.parsedFundingSource)
                    val topUpAccent = loan.parsedTopUpSource?.let { fundingSourceColor(it) } ?: ledgerColors.activeInk
                    val termCount = loan.installmentCount.coerceAtLeast(1)
                    val isMultiTerm = termCount > 1 && !loan.isShortTerm
                    val isBiMonthly = isMultiTerm && loan.parsedFrequency == RepaymentFrequency.BI_MONTHLY && loan.durationMonths > 0
                    val termSuffix = when {
                        !isMultiTerm -> ""
                        loan.parsedFrequency == RepaymentFrequency.MONTHLY -> "/mo"
                        else -> "/term"
                    }
                    val perTerm = remember(
                        loan.principalCents,
                        loan.nativeInterestCents,
                        loan.effectiveMyInterestCents,
                        loan.topUpPrincipalCents,
                        termCount,
                    ) {
                        ScheduleGenerator.splitForInstallment(
                            principalCents = loan.principalCents,
                            nativeInterestCents = loan.nativeInterestCents,
                            myInterestCents = loan.effectiveMyInterestCents,
                            installmentCount = termCount,
                            sequenceNumber = 1,
                            topUpPrincipalCents = loan.topUpPrincipalCents,
                        )
                    }
                    val perMonth = remember(
                        loan.principalCents,
                        loan.nativeInterestCents,
                        loan.effectiveMyInterestCents,
                        loan.topUpPrincipalCents,
                        loan.durationMonths,
                        isBiMonthly,
                    ) {
                        if (isBiMonthly) {
                            ScheduleGenerator.splitForInstallment(
                                principalCents = loan.principalCents,
                                nativeInterestCents = loan.nativeInterestCents,
                                myInterestCents = loan.effectiveMyInterestCents,
                                installmentCount = loan.durationMonths,
                                sequenceNumber = 1,
                                topUpPrincipalCents = loan.topUpPrincipalCents,
                            )
                        } else {
                            null
                        }
                    }

                    DetailPairRow(
                        label = "Principal",
                        value = CurrencyFormatter.formatPhp(loan.principalCents),
                        subLabel = if (loan.isSplitFunded) {
                            "${loan.fundingSourceLabel} ${CurrencyFormatter.formatPhp(loan.primaryPrincipalCents)} + ${loan.topUpSourceShortLabel ?: "Top-up"} ${CurrencyFormatter.formatPhp(loan.topUpPrincipalCents)}"
                        } else {
                            perMonth?.let { "${CurrencyFormatter.formatPhp(it.principalCents)}/mo" }
                        },
                        subValue = if (isMultiTerm) "${CurrencyFormatter.formatPhp(perTerm.principalCents)}$termSuffix" else null,
                    )
                    if (loan.nativeInterestCents > 0L) {
                        val nativePeriod = when (loan.parsedNativeInterestType) {
                            InterestType.FLAT_BI_MONTHLY -> "/bi-mo"
                            InterestType.FLAT_MONTHLY -> "/mo"
                            else -> ""
                        }
                        val blendedBps = loan.effectiveBlendedNativeRateBps(singleDueDateIso)
                        val nativeSubLabel = buildString {
                            if (loan.isSplitFunded && blendedBps > 0) {
                                append("Eff. ${CurrencyFormatter.formatRateBps(blendedBps)}$nativePeriod on total")
                            }
                            if (perMonth != null) {
                                if (isNotEmpty()) append(" · ")
                                append("${CurrencyFormatter.formatPhp(perMonth.nativeInterestCents)}/mo")
                            }
                        }.ifBlank { null }
                        DetailPairRow(
                            label = "Source Native (${CurrencyFormatter.formatRateBps(loan.nativeInterestRateBps)}$nativePeriod)",
                            value = CurrencyFormatter.formatPhp(loan.nativeInterestCents),
                            valueColor = sourceAccent,
                            subLabel = nativeSubLabel,
                            subValue = if (isMultiTerm) "${CurrencyFormatter.formatPhp(perTerm.nativeInterestCents)}$termSuffix" else null,
                        )
                    }
                    DetailPairRow(
                        label = "Due to ${loan.fundingSourceLabel}",
                        value = CurrencyFormatter.formatPhp(loan.sourcePaybackCents),
                        valueColor = sourceAccent,
                        subLabel = perMonth?.let { "${CurrencyFormatter.formatPhp(it.sourcePaybackCents)}/mo" },
                        subValue = if (isMultiTerm) "${CurrencyFormatter.formatPhp(perTerm.sourcePaybackCents)}$termSuffix" else null,
                    )
                    if (loan.isSplitFunded) {
                        DetailPairRow(
                            label = "Top-Up Recoup (${loan.topUpSourceLabel ?: "Top-up"})",
                            value = CurrencyFormatter.formatPhp(loan.topUpPrincipalCents),
                            valueColor = topUpAccent,
                            subLabel = perMonth?.let { "${CurrencyFormatter.formatPhp(it.topUpPrincipalCents)}/mo" },
                            subValue = if (isMultiTerm) "${CurrencyFormatter.formatPhp(perTerm.topUpPrincipalCents)}$termSuffix" else null,
                        )
                    }
                    val myPeriod = when (loan.parsedInterestType) {
                        InterestType.FLAT_BI_MONTHLY -> "/bi-mo"
                        InterestType.FLAT_MONTHLY -> "/mo"
                        else -> ""
                    }
                    DetailPairRow(
                        label = "My Net Income (${CurrencyFormatter.formatRateBps(loan.interestRateBps)}$myPeriod)",
                        value = CurrencyFormatter.formatPhp(loan.effectiveMyInterestCents),
                        valueColor = if (loan.effectiveMyInterestCents > 0L) ledgerColors.sealedInk
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        subLabel = perMonth?.let {
                            if (loan.effectiveMyInterestCents > 0L) "${CurrencyFormatter.formatPhp(it.myInterestCents)}/mo" else null
                        },
                        subValue = if (isMultiTerm && loan.effectiveMyInterestCents > 0L) {
                            "${CurrencyFormatter.formatPhp(perTerm.myInterestCents)}$termSuffix"
                        } else null,
                    )
                    if (loan.isSplitFunded) {
                        HorizontalDivider(color = ledgerColors.hairline)
                        DetailPairRow(
                            label = "Total Back to Me (Recoup + Net)",
                            value = CurrencyFormatter.formatPhp(loan.totalReturnToMeCents),
                            valueColor = ledgerColors.sealedInk,
                            subLabel = perMonth?.let { "${CurrencyFormatter.formatPhp(it.totalReturnToMeCents)}/mo" },
                            subValue = if (isMultiTerm) "${CurrencyFormatter.formatPhp(perTerm.totalReturnToMeCents)}$termSuffix" else null,
                        )
                    }
                    if (loan.totalLateFeesCents > 0L) {
                        DetailPairRow(
                            label = "Late Fees",
                            value = CurrencyFormatter.formatPhp(loan.totalLateFeesCents),
                            valueColor = ledgerColors.overdueInk,
                        )
                    }
                    DetailPairRow(
                        label = "Paid / Total",
                        value = "${CurrencyFormatter.formatPhp(loan.totalPaidCents)} / ${CurrencyFormatter.formatPhp(loan.totalDueWithFeesCents)}",
                        valueColor = if (loan.totalPaidCents > 0L) ledgerColors.sealedInk else MaterialTheme.colorScheme.onSurface,
                    )
                    val termsValue = if (loan.isShortTerm) {
                        val disb = LedgerDate.parseOrNull(loan.disbursementDateIso)
                        val due = LedgerDate.parseOrNull(singleDueDateIso)
                        if (disb != null && due != null) {
                            val days = disb.daysUntil(due)
                            "${disb.toShortDisplayString()} – ${due.toShortDisplayString()} (${days}d)"
                        } else {
                            "Custom Range · ${LedgerDate.parseOrNull(loan.disbursementDateIso)?.toShortDisplayString() ?: loan.disbursementDateIso}"
                        }
                    } else {
                        "${loan.durationMonths}m $freqLabel · ${LedgerDate.parseOrNull(loan.disbursementDateIso)?.toShortDisplayString() ?: loan.disbursementDateIso}"
                    }
                    DetailPairRow("Terms", termsValue)
                }
            }
        }
    }
}

@Composable
private fun DetailPairRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    subLabel: String? = null,
    subValue: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(value, style = MonoFigureSmall, color = valueColor)
            if (subValue != null) {
                Text(
                    text = subValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = valueColor.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun UnifiedSealedCard(
    loan: Loan,
    onAddAdjustment: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    SledgerCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = ledgerColors.sealedBg,
        borderColor = ledgerColors.sealedInk.copy(alpha = 0.28f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedCheckmarkBadge(
                    color = ledgerColors.sealedInk,
                    size = 28.dp,
                )
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.cd_locked_loan),
                    tint = ledgerColors.sealedInk,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "SEALED · ${formatTimestampShort(loan.verifiedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ledgerColors.sealedInk,
                )
            }
            DetailPairRow("Seal Hash", (loan.signatureHash ?: "").take(18) + "…")
            if (!loan.verdictNote.isNullOrBlank()) {
                Text(
                    text = loan.verdictNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onAddAdjustment,
                modifier = Modifier.testTag("append_post_close_adjustment_button"),
            ) {
                Text("Append Audit Adjustment", color = ledgerColors.sealedInk)
            }
        }
    }
}

@Composable
private fun FlatInstallmentRow(
    installment: Installment,
    loan: Loan,
    installmentCount: Int,
    loanLocked: Boolean,
    today: LedgerDate,
    onTap: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val sourceAccent = fundingSourceColor(loan.parsedFundingSource)
    val topUpAccent = loan.parsedTopUpSource?.let { fundingSourceColor(it) } ?: ledgerColors.activeInk
    val split = remember(
        loan.principalCents,
        loan.nativeInterestCents,
        loan.effectiveMyInterestCents,
        loan.topUpPrincipalCents,
        installmentCount,
        installment.sequenceNumber,
    ) {
        ScheduleGenerator.splitForInstallment(
            principalCents = loan.principalCents,
            nativeInterestCents = loan.nativeInterestCents,
            myInterestCents = loan.effectiveMyInterestCents,
            installmentCount = installmentCount,
            sequenceNumber = installment.sequenceNumber,
            topUpPrincipalCents = loan.topUpPrincipalCents,
        )
    }
    val isOverdue = installment.isOverdueOn(today)
    val dueDate = LedgerDate.parseOrNull(installment.dueDateIso)
    val daysLeft = installment.daysUntilDue(today)

    val isDueSoon = !loanLocked && !installment.locked && !installment.parsedStatus.isCleared && !isOverdue && daysLeft != null && daysLeft in 0L..7L

    val stateKey = when {
        loanLocked || installment.locked -> "locked"
        installment.parsedStatus.isCleared -> "cleared"
        isOverdue -> "overdue"
        isDueSoon -> "due_soon"
        installment.parsedStatus == InstallmentStatus.PARTIAL -> "partial"
        else -> "open"
    }

    val secondaryLine = when {
        installment.paidAtMillis != null && installment.parsedStatus.isCleared ->
            "Paid ${formatTimestampShort(installment.paidAtMillis)}"
        installment.parsedStatus == InstallmentStatus.PARTIAL ->
            "Paid ${CurrencyFormatter.formatPhp(installment.paidAmountCents)} · Left ${CurrencyFormatter.formatPhp(installment.remainingCents)}"
        isOverdue && daysLeft != null ->
            "Overdue ${-daysLeft}d" + if (installment.lateFeeCents > 0L) " · Fee ${CurrencyFormatter.formatPhp(installment.lateFeeCents)}" else ""
        daysLeft == 0L -> "Due today"
        daysLeft != null && daysLeft <= 7L -> "Due in ${daysLeft}d"
        else -> installment.alertDate()?.toShortDisplayString()?.let { "Alert $it" } ?: "Scheduled"
    }

    val secondaryColor = when {
        installment.parsedStatus.isCleared -> ledgerColors.sealedInk
        isOverdue || isDueSoon -> ledgerColors.overdueInk
        installment.parsedStatus == InstallmentStatus.PARTIAL -> ledgerColors.pendingInk
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val rowModifier = if (loanLocked || installment.locked) {
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(vertical = 10.dp)
            .testTag("installment_row_${installment.sequenceNumber}")
    } else {
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onTap)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag("installment_row_${installment.sequenceNumber}")
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedContent(
            targetState = stateKey,
            transitionSpec = {
                (scaleIn(tween(180), initialScale = 0.72f) + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
            },
            label = "installmentIconMorph",
        ) { key ->
            val (icon, tint) = when (key) {
                "locked" -> Icons.Rounded.Lock to ledgerColors.sealedInk
                "cleared" -> Icons.Rounded.CheckCircle to ledgerColors.sealedInk
                "partial" -> Icons.Rounded.PieChart to ledgerColors.pendingInk
                "overdue", "due_soon" -> Icons.Rounded.RadioButtonUnchecked to ledgerColors.overdueInk
                else -> Icons.Rounded.RadioButtonUnchecked to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Icon(
                imageVector = icon,
                contentDescription = installment.parsedStatus.displayLabel,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "#${installment.sequenceNumber.toString().padStart(2, '0')} · ${dueDate?.toShortDisplayString() ?: installment.dueDateIso}",
                style = MonoFigureSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = secondaryLine,
                style = MaterialTheme.typography.labelSmall,
                color = secondaryColor,
            )
            if (split.nativeInterestCents > 0L || split.myInterestCents > 0L || split.isSplitFunded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (split.nativeInterestCents > 0L) {
                        Text(
                            text = "Nat ${CurrencyFormatter.formatPhp(split.nativeInterestCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = sourceAccent.copy(alpha = 0.9f),
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = "Prin ${CurrencyFormatter.formatPhp(split.primaryPrincipalCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                    }
                    if (split.isSplitFunded) {
                        Text(
                            text = "Recoup ${CurrencyFormatter.formatPhp(split.topUpPrincipalCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = topUpAccent,
                            maxLines = 1,
                        )
                    }
                    if (split.myInterestCents > 0L) {
                        Text(
                            text = "Net +${CurrencyFormatter.formatPhp(split.myInterestCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ledgerColors.sealedInk,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Text(
            text = CurrencyFormatter.formatPhp(installment.totalDueCents),
            style = MonoFigureSmall,
            color = when {
                installment.parsedStatus.isCleared -> ledgerColors.sealedInk
                isOverdue || isDueSoon -> ledgerColors.overdueInk
                else -> MaterialTheme.colorScheme.onBackground
            },
        )
    }
}

@Composable
private fun FlatAuditLine(log: AuditLog) {
    val ledgerColors = LocalLedgerColors.current
    val actionColor = when (log.parsedActionType) {
        AuditActionType.VERDICT_SEALED, AuditActionType.PAYMENT_FULL -> ledgerColors.sealedInk
        AuditActionType.PENDING_VERDICT_ENTERED, AuditActionType.PAYMENT_PARTIAL -> ledgerColors.pendingInk
        AuditActionType.LATE_FEE_APPLIED -> ledgerColors.overdueInk
        AuditActionType.LOAN_CREATED -> ledgerColors.activeInk
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = log.parsedActionType.displayLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = actionColor,
            )
            Text(
                text = formatTimestampShort(log.createdAtMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = log.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ReceiptArchiveRow(
    receipt: PaymentReceipt,
    onClick: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val proofFile = remember(receipt.proofImagePath) {
        if (receipt.proofImagePath.isNotBlank()) File(receipt.proofImagePath) else null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("receipt_row_${receipt.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (proofFile != null && proofFile.exists()) {
                AsyncImage(
                    model = proofFile,
                    contentDescription = "Proof thumbnail for ${receipt.receiptNumber}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = receipt.receiptNumber,
                style = MonoFigureSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (receipt.note.isNotBlank()) {
                    "${formatTimestampShort(receipt.createdAtMillis)} · ${receipt.note}"
                } else {
                    "${formatTimestampShort(receipt.createdAtMillis)} · ${receipt.paymentMode}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = CurrencyFormatter.formatPhp(receipt.amountPaidCents),
                style = MonoFigureSmall,
                color = ledgerColors.sealedInk,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open receipt",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RecordPaymentDialog(
    loan: Loan,
    installment: Installment,
    maxLoanRemainingCents: Long,
    today: LedgerDate,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onPayFull: (String, Uri) -> Unit,
    onPayPartial: (Long, String, Uri) -> Unit,
    onApplyLateFee: (Long, String) -> Unit,
) {
    var partialInput by remember { mutableStateOf("") }
    var paymentNote by remember { mutableStateOf("") }
    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val isOverdue = installment.isOverdueOn(today)
    val parsedCents = remember(partialInput) {
        if (partialInput.isBlank()) null else CurrencyFormatter.parsePesosToCentsOrNull(partialInput)
    }
    val willCascade = parsedCents != null &&
        parsedCents > installment.remainingCents &&
        parsedCents <= maxLoanRemainingCents
    val suggestedFeeCents = remember(loan, installment) {
        ScheduleGenerator.calculateLateFeeCents(
            expectedAmountCents = installment.expectedAmountCents,
            lateFeeType = loan.parsedLateFeeType,
            lateFeeValue = loan.lateFeeValue,
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isMutating) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Installment #${installment.sequenceNumber}",
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Due ${CurrencyFormatter.formatPhp(installment.remainingCents)}",
                    style = MonoFigureMedium,
                    color = if (isOverdue) LocalLedgerColors.current.overdueInk else MaterialTheme.colorScheme.primary,
                )
                if (installment.remainingCents > 0L) {
                    OutlinedTextField(
                        value = partialInput,
                        onValueChange = { partialInput = it; localError = null },
                        label = { Text("Custom / Partial Amount (₱)") },
                        prefix = { Text("₱ ") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        supportingText = if (willCascade) {
                            {
                                val extra = (parsedCents ?: 0L) - installment.remainingCents
                                Text(
                                    text = "Extra ${CurrencyFormatter.formatPhp(extra)} cascades into next installments.",
                                    color = LocalLedgerColors.current.sealedInk,
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partial_payment_input"),
                    )

                    ProofOfPaymentPickerSection(
                        selectedProofUri = selectedProofUri,
                        onProofSelected = {
                            selectedProofUri = it
                            localError = null
                        },
                        onClearProof = { selectedProofUri = null },
                        enabled = !isMutating,
                    )

                    OutlinedTextField(
                        value = paymentNote,
                        onValueChange = { paymentNote = it },
                        label = { Text("Payment Note / Ref # (optional)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_note_input"),
                    )
                }

                if (isOverdue && loan.parsedLateFeeType != LateFeeType.NONE) {
                    if (installment.lateFeeCents == 0L && suggestedFeeCents > 0L) {
                        OutlinedButton(
                            onClick = { onApplyLateFee(suggestedFeeCents, "Overdue late fee") },
                            enabled = !isMutating,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("apply_late_fee_button"),
                        ) {
                            Text("Add Late Fee (${CurrencyFormatter.formatPhp(suggestedFeeCents)})", color = LocalLedgerColors.current.overdueInk)
                        }
                    } else if (installment.lateFeeCents > 0L) {
                        OutlinedButton(
                            onClick = { onApplyLateFee(0L, "Late fee waived") },
                            enabled = !isMutating,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("waive_late_fee_button"),
                        ) {
                            Text("Waive Late Fee")
                        }
                    }
                }

                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalLedgerColors.current.overdueInk,
                    )
                }
            }
        },
        confirmButton = {
            if (installment.remainingCents > 0L) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (partialInput.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val parsed = CurrencyFormatter.parsePesosToCentsOrNull(partialInput)
                                val proof = selectedProofUri
                                when {
                                    proof == null -> localError = "Attach a proof of payment photo first."
                                    parsed == null || parsed <= 0L -> localError = "Enter a valid amount."
                                    parsed > maxLoanRemainingCents -> localError = "Exceeds total loan balance (${CurrencyFormatter.formatPhp(maxLoanRemainingCents)})."
                                    else -> onPayPartial(parsed, paymentNote, proof)
                                }
                            },
                            enabled = !isMutating && selectedProofUri != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("record_partial_payment_button"),
                        ) {
                            Text(if (willCascade) "Apply" else "Partial")
                        }
                    }
                    Button(
                        onClick = {
                            val proof = selectedProofUri
                            if (proof == null) {
                                localError = "Attach a proof of payment photo first."
                            } else {
                                onPayFull(paymentNote, proof)
                            }
                        },
                        enabled = !isMutating && selectedProofUri != null,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LocalLedgerColors.current.sealedInk,
                            contentColor = MaterialTheme.colorScheme.background,
                        ),
                        modifier = Modifier.testTag("mark_paid_full_button"),
                    ) {
                        Text("Pay Full")
                    }
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isMutating) { Text("Cancel") }
        },
    )
}

@Composable
private fun EarlyVerdictProposalDialog(
    loan: Loan,
    verdictType: VerdictType,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onProceedToPasscode: (Long, String) -> Unit,
) {
    val defaultAmount = if (verdictType == VerdictType.FORGIVEN) {
        CurrencyFormatter.formatPlainPesos(loan.totalPaidCents)
    } else {
        CurrencyFormatter.formatPlainPesos(loan.totalDueWithFeesCents)
    }
    var amountInput by remember { mutableStateOf(defaultAmount) }
    var noteInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isMutating) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(text = verdictType.displayLabel, style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it; errorText = null },
                    label = { Text("Final Settlement (₱)") },
                    prefix = { Text("₱ ") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Note (optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorText.isNullOrBlank()) {
                    Text(errorText ?: "", style = MaterialTheme.typography.bodySmall, color = LocalLedgerColors.current.overdueInk)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = CurrencyFormatter.parsePesosToCentsOrNull(amountInput)
                    if (cents == null || cents < 0L) {
                        errorText = "Enter a valid amount."
                    } else {
                        onProceedToPasscode(cents, noteInput)
                    }
                },
                enabled = !isMutating,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("proceed_to_verdict_passcode_button"),
            ) {
                Text("Continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isMutating) { Text("Cancel") }
        },
    )
}

@Composable
private fun PostCloseAdjustmentDialog(
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Long, String) -> Unit,
) {
    var deltaInput by remember { mutableStateOf("0") }
    var reasonInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isMutating) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Audit Adjustment", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = deltaInput,
                    onValueChange = { deltaInput = it; errorText = null },
                    label = { Text("Amount (₱)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it; errorText = null },
                    label = { Text("Reason") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorText.isNullOrBlank()) {
                    Text(errorText ?: "", style = MaterialTheme.typography.bodySmall, color = LocalLedgerColors.current.overdueInk)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = deltaInput.trim()
                    val sign = if (trimmed.startsWith("-")) -1L else 1L
                    val absVal = trimmed.removePrefix("-").removePrefix("+")
                    val cents = CurrencyFormatter.parsePesosToCentsOrNull(absVal)
                    when {
                        cents == null -> errorText = "Enter a valid amount."
                        reasonInput.trim().isEmpty() -> errorText = "Reason is required."
                        else -> onSubmit(sign * cents, reasonInput.trim())
                    }
                },
                enabled = !isMutating,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("submit_post_close_adjustment_button"),
            ) {
                Text("Record")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isMutating) { Text("Cancel") }
        },
    )
}
