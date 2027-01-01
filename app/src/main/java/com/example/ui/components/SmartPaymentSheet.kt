package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.Loan
import com.example.domain.CurrencyFormatter
import com.example.domain.PaymentAllocator
import com.example.domain.SmartPaymentMode
import com.example.domain.SmartPaymentPreview
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall
import kotlin.math.roundToInt

@Composable
fun SmartPaymentSheetDialog(
    loan: Loan,
    installments: List<Installment>,
    initialMode: SmartPaymentMode,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirmPayment: (amountCents: Long, mode: SmartPaymentMode, note: String, proofUri: Uri) -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val openInstallments = remember(installments) { PaymentAllocator.openInstallments(installments) }
    val monthTarget = remember(loan, installments) { PaymentAllocator.computeNextMonthFull(loan, installments) }
    val fullPayoffCents = remember(loan, installments) { PaymentAllocator.computeFullPayoffCents(loan, installments) }

    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }
    var customInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }

    val parsedCustomCents = remember(customInput) {
        if (customInput.isBlank()) null else CurrencyFormatter.parsePesosToCentsOrNull(customInput)
    }

    val effectiveAmountCents: Long = when (activeMode) {
        SmartPaymentMode.MONTH_FULL -> monthTarget?.totalRemainingCents ?: 0L
        SmartPaymentMode.CUSTOM_AMOUNT -> parsedCustomCents ?: 0L
        SmartPaymentMode.FULL_LOAN -> fullPayoffCents
    }

    val customError: String? = when {
        activeMode != SmartPaymentMode.CUSTOM_AMOUNT -> null
        customInput.isBlank() -> null
        parsedCustomCents == null || parsedCustomCents <= 0L -> "Enter a valid PHP amount."
        parsedCustomCents > fullPayoffCents -> "Exceeds remaining balance (${CurrencyFormatter.formatPhp(fullPayoffCents)})."
        else -> null
    }

    val canSubmit = !isMutating &&
        effectiveAmountCents > 0L &&
        effectiveAmountCents <= fullPayoffCents &&
        customError == null &&
        selectedProofUri != null

    val preview: SmartPaymentPreview = remember(loan, installments, effectiveAmountCents, customError) {
        val previewAmount = if (customError == null && effectiveAmountCents > 0L) effectiveAmountCents else 0L
        PaymentAllocator.allocateWaterfall(loan, installments, previewAmount)
    }

    Dialog(
        onDismissRequest = { if (!isMutating) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isMutating,
            dismissOnClickOutside = !isMutating,
            usePlatformDefaultWidth = false,
        ),
    ) {
        GlassDialogSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Payments,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Smart Payment",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Remaining ${CurrencyFormatter.formatPhp(fullPayoffCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!isMutating) onDismiss() },
                        modifier = Modifier.testTag("smart_pay_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close payment dialog",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 3-Mode Segmented Selector (Pay Full Loan is LAST)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ledgerColors.glassFill,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(ledgerColors.glassBorderTop, ledgerColors.glassBorderBottom),
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SmartModeTab(
                            label = "Month Full",
                            selected = activeMode == SmartPaymentMode.MONTH_FULL,
                            accent = ledgerColors.activeInk,
                            onClick = { activeMode = SmartPaymentMode.MONTH_FULL },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_pay_mode_month"),
                        )
                        SmartModeTab(
                            label = "Custom",
                            selected = activeMode == SmartPaymentMode.CUSTOM_AMOUNT,
                            accent = ledgerColors.pendingInk,
                            onClick = { activeMode = SmartPaymentMode.CUSTOM_AMOUNT },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_pay_mode_custom"),
                        )
                        SmartModeTab(
                            label = "Full Loan",
                            selected = activeMode == SmartPaymentMode.FULL_LOAN,
                            accent = ledgerColors.sealedInk,
                            onClick = { activeMode = SmartPaymentMode.FULL_LOAN },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_pay_mode_full"),
                        )
                    }
                }

                // Animated Mode Panel
                AnimatedContent(
                    targetState = activeMode,
                    transitionSpec = {
                        val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                            initialOffsetX = { it / 4 * direction },
                        ) + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(140),
                                targetOffsetX = { -it / 5 * direction },
                            ) + fadeOut(tween(120)))
                    },
                    label = "smartPaymentModePanel",
                ) { mode ->
                    when (mode) {
                        SmartPaymentMode.MONTH_FULL -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ledgerColors.activeBg.copy(alpha = if (ledgerColors.isDark) 0.72f else 0.80f),
                                border = BorderStroke(1.dp, ledgerColors.activeInk.copy(alpha = 0.42f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = ledgerColors.activeInk,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = monthTarget?.summaryLabel ?: "Next billing month",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ledgerColors.activeInk,
                                        )
                                    }
                                    AnimatedPhpAmount(
                                        amountCents = monthTarget?.totalRemainingCents ?: 0L,
                                        style = MonoFigureMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = if ((monthTarget?.installments?.size ?: 0) > 1) {
                                            "Clears both bi-monthly installments for this billing month at once."
                                        } else {
                                            "Clears the remaining balance for this billing month in full."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        SmartPaymentMode.CUSTOM_AMOUNT -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = customInput,
                                    onValueChange = { raw ->
                                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                                            customInput = raw
                                        }
                                    },
                                    label = { Text("Custom Payment Amount (₱)") },
                                    prefix = { Text("₱ ") },
                                    singleLine = true,
                                    isError = customError != null,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    supportingText = {
                                        Text(
                                            text = customError
                                                ?: "Extra amount cascades into upcoming installments in order.",
                                            color = if (customError != null) ledgerColors.overdueInk
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("smart_pay_custom_input"),
                                )

                                // Quick-fill smart chips
                                val nextDue = openInstallments.firstOrNull()
                                val halfRemaining = (fullPayoffCents / 2L).coerceAtLeast(0L)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (nextDue != null) {
                                        item(key = "quick_next") {
                                            QuickAmountChip(
                                                label = "#${nextDue.sequenceNumber.toString().padStart(2, '0')} · ${CurrencyFormatter.formatPhp(nextDue.remainingCents)}",
                                                onClick = { customInput = CurrencyFormatter.formatPlainPesos(nextDue.remainingCents) },
                                            )
                                        }
                                    }
                                    if (monthTarget != null && monthTarget.totalRemainingCents != nextDue?.remainingCents) {
                                        item(key = "quick_month") {
                                            QuickAmountChip(
                                                label = "Month · ${CurrencyFormatter.formatPhp(monthTarget.totalRemainingCents)}",
                                                onClick = { customInput = CurrencyFormatter.formatPlainPesos(monthTarget.totalRemainingCents) },
                                            )
                                        }
                                    }
                                    if (halfRemaining > 0L && halfRemaining != nextDue?.remainingCents) {
                                        item(key = "quick_half") {
                                            QuickAmountChip(
                                                label = "50% · ${CurrencyFormatter.formatPhp(halfRemaining)}",
                                                onClick = { customInput = CurrencyFormatter.formatPlainPesos(halfRemaining) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SmartPaymentMode.FULL_LOAN -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ledgerColors.sealedBg.copy(alpha = if (ledgerColors.isDark) 0.72f else 0.80f),
                                border = BorderStroke(1.dp, ledgerColors.sealedInk.copy(alpha = 0.42f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DoneAll,
                                            contentDescription = null,
                                            tint = ledgerColors.sealedInk,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "Full Contract Payoff",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ledgerColors.sealedInk,
                                        )
                                    }
                                    PayoffSpecRow("Principal", CurrencyFormatter.formatPhp(loan.principalCents))
                                    PayoffSpecRow("Full Scheduled Interest", CurrencyFormatter.formatPhp(loan.totalInterestCents))
                                    if (loan.totalLateFeesCents > 0L) {
                                        PayoffSpecRow("Late Fees", CurrencyFormatter.formatPhp(loan.totalLateFeesCents), ledgerColors.overdueInk)
                                    }
                                    if (loan.totalPaidCents > 0L) {
                                        PayoffSpecRow("Already Paid", "- ${CurrencyFormatter.formatPhp(loan.totalPaidCents)}", ledgerColors.sealedInk)
                                    }
                                    HorizontalDivider(color = ledgerColors.sealedInk.copy(alpha = 0.22f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Payoff Due",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = CurrencyFormatter.formatPhp(fullPayoffCents),
                                            style = MonoFigureMedium,
                                            color = ledgerColors.sealedInk,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Waterfall Preview & Dual-Layer Progress Track
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ledgerColors.glassFill,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(ledgerColors.glassBorderTop, ledgerColors.glassBorderBottom),
                        ),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_pay_preview_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val currentPct = (preview.currentProgressFraction * 100f).roundToInt()
                        val projectedPct = (preview.projectedProgressFraction * 100f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ledgerColors.sealedInk,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "ALLOCATION PREVIEW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (projectedPct > currentPct) "$currentPct% → $projectedPct%" else "$currentPct%",
                                style = MonoFigureSmall,
                                color = if (projectedPct > currentPct) ledgerColors.sealedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        DualLayerProgressTrack(
                            currentProgress = preview.currentProgressFraction,
                            projectedProgress = preview.projectedProgressFraction,
                            currentColor = ledgerColors.activeInk,
                            previewColor = ledgerColors.sealedInk,
                            height = 7.dp,
                        )

                        if (preview.allocations.isEmpty()) {
                            Text(
                                text = "Enter an amount to preview how installments will update.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            val shownSlices = preview.allocations.take(4)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                shownSlices.forEach { slice ->
                                    val isCleared = slice.resultingStatus == InstallmentStatus.PAID
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = if (isCleared) Icons.Rounded.CheckCircle else Icons.Rounded.PieChart,
                                                contentDescription = null,
                                                tint = if (isCleared) ledgerColors.sealedInk else ledgerColors.pendingInk,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = if (isCleared) {
                                                    "#${slice.installment.sequenceNumber.toString().padStart(2, '0')} · Paid in full"
                                                } else {
                                                    "#${slice.installment.sequenceNumber.toString().padStart(2, '0')} · Partial (${CurrencyFormatter.formatPhp(slice.resultingRemainingCents)} left)"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = CurrencyFormatter.formatPhp(slice.appliedCents),
                                            style = MonoFigureSmall,
                                            color = if (isCleared) ledgerColors.sealedInk else ledgerColors.pendingInk,
                                        )
                                    }
                                }
                                if (preview.allocations.size > shownSlices.size) {
                                    Text(
                                        text = "+${preview.allocations.size - shownSlices.size} more installment(s) cleared",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.sealedInk,
                                    )
                                }
                            }

                            HorizontalDivider(color = ledgerColors.hairline)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (preview.willCompleteLoan) "Loan Status" else "Remaining Balance",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (preview.willCompleteLoan) {
                                        "Complete · Seal PIN next"
                                    } else {
                                        CurrencyFormatter.formatPhp(preview.projectedRemainingCents)
                                    },
                                    style = MonoFigureSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (preview.willCompleteLoan) ledgerColors.sealedInk else MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }

                ProofOfPaymentPickerSection(
                    selectedProofUri = selectedProofUri,
                    onProofSelected = { selectedProofUri = it },
                    onClearProof = { selectedProofUri = null },
                    enabled = !isMutating,
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Payment Note / Reference # (optional)") },
                    placeholder = { Text("e.g. GCash Ref #123456 · Paid on time") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_pay_note_input"),
                )

                val buttonColor = when (activeMode) {
                    SmartPaymentMode.FULL_LOAN -> ledgerColors.sealedInk
                    SmartPaymentMode.CUSTOM_AMOUNT -> MaterialTheme.colorScheme.primary
                    SmartPaymentMode.MONTH_FULL -> MaterialTheme.colorScheme.primary
                }
                val buttonTextColor = if (activeMode == SmartPaymentMode.FULL_LOAN) {
                    MaterialTheme.colorScheme.background
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }

                Button(
                    onClick = {
                        val proof = selectedProofUri
                        if (canSubmit && proof != null) {
                            onConfirmPayment(effectiveAmountCents, activeMode, noteInput, proof)
                        }
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonColor,
                        contentColor = buttonTextColor,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("smart_pay_confirm_button"),
                ) {
                    val label = when {
                        selectedProofUri == null -> "Attach Proof to Confirm"
                        effectiveAmountCents > 0L && customError == null -> when (activeMode) {
                            SmartPaymentMode.MONTH_FULL -> "Pay Month · ${CurrencyFormatter.formatPhp(effectiveAmountCents)}"
                            SmartPaymentMode.CUSTOM_AMOUNT -> "Apply ${CurrencyFormatter.formatPhp(effectiveAmountCents)}"
                            SmartPaymentMode.FULL_LOAN -> "Pay Full Loan · ${CurrencyFormatter.formatPhp(effectiveAmountCents)}"
                        }
                        else -> "Apply Payment"
                    }
                    Text(label, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun SmartModeTab(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.20f) else Color.Transparent,
        animationSpec = tween(180),
        label = "smartTabBg_$label",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "smartTabText_$label",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickAmountChip(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val ledgerColors = LocalLedgerColors.current
        Surface(
            shape = CircleShape,
            color = ledgerColors.glassFill,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(ledgerColors.glassBorderTop, ledgerColors.glassBorderBottom),
                ),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun PayoffSpecRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoFigureSmall, color = valueColor)
    }
}
