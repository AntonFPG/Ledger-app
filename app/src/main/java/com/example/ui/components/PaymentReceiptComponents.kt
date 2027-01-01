package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.PaymentReceipt
import com.example.data.ProofImageStorage
import com.example.data.ReceiptExportEngine
import com.example.domain.CurrencyFormatter
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureLarge
import com.example.ui.theme.MonoFigureSmall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val ReceiptHeaderTeal = Color(0xFF056C69)
private val ReceiptHeaderCream = Color(0xFFFCFBE6)
private val ReceiptHeaderGold = Color(0xFFFFC557)
private val ReceiptHeaderMint = Color(0xFFD8F3F0)

/**
 * Mandatory Proof of Payment picker supporting zero-permission Android Photo Picker uploads
 * and camera photo capture with runtime CAMERA permission handling.
 */
@Composable
fun ProofOfPaymentPickerSection(
    selectedProofUri: Uri?,
    onProofSelected: (Uri) -> Unit,
    onClearProof: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current

    val scope = rememberCoroutineScope()
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraFeedback by remember { mutableStateOf<String?>(null) }
    var isStagingProof by remember { mutableStateOf(false) }
    var showFullPreview by remember { mutableStateOf(false) }

    val stageAndSelectUri: (Uri) -> Unit = { rawUri ->
        cameraFeedback = null
        isStagingProof = true
        val previousProof = selectedProofUri
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ProofImageStorage.stageProofFromUri(context, rawUri)
            }
            isStagingProof = false
            result.onSuccess { stagedUri ->
                if (previousProof != null && previousProof != stagedUri) {
                    withContext(Dispatchers.IO) { ProofImageStorage.deleteStagedFileIfNeeded(previousProof) }
                }
                onProofSelected(stagedUri)
            }.onFailure { err ->
                cameraFeedback = err.localizedMessage
                    ?: "Could not open selected image. Try another screenshot or take a photo."
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            stageAndSelectUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { captured ->
        val uri = pendingCameraUriString?.let(Uri::parse)
        pendingCameraUriString = null
        if (captured && uri != null) {
            stageAndSelectUri(uri)
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val tempUri = ProofImageStorage.createTempCameraUri(context)
            pendingCameraUriString = tempUri.toString()
            takePictureLauncher.launch(tempUri)
        }.onFailure {
            pendingCameraUriString = null
            cameraFeedback = "No camera app available. Upload an image instead."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraFeedback = null
            launchCameraCapture()
        } else {
            cameraFeedback = "Camera permission denied. Upload a screenshot from your gallery instead."
        }
    }

    val hasProof = selectedProofUri != null
    val borderColor = if (hasProof) {
        ledgerColors.sealedInk.copy(alpha = 0.42f)
    } else {
        ledgerColors.pendingInk.copy(alpha = 0.42f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                        imageVector = if (hasProof) Icons.Rounded.CheckCircle else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = if (hasProof) ledgerColors.sealedInk else ledgerColors.pendingInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "PROOF OF PAYMENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LedgerStatusStamp(
                    label = if (hasProof) "Attached" else "Required",
                    tone = if (hasProof) StampTone.SEALED else StampTone.PENDING,
                    showDot = false,
                )
            }

            if (selectedProofUri != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .clickable { showFullPreview = true }
                        .testTag("proof_preview_thumbnail"),
                ) {
                    AsyncImage(
                        model = selectedProofUri,
                        contentDescription = "Selected proof of payment image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Tap to view",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val toDelete = selectedProofUri
                            onClearProof()
                            scope.launch(Dispatchers.IO) {
                                ProofImageStorage.deleteStagedFileIfNeeded(toDelete)
                            }
                        },
                        enabled = enabled && !isStagingProof,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .testTag("proof_remove_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove proof image",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            } else if (isStagingProof) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Loading selected image…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = "Attach a transfer screenshot or photo receipt to enable payment confirmation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        cameraFeedback = null
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = enabled && !isStagingProof,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ledgerColors.hairline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("proof_upload_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasProof) "Replace" else "Upload Image",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = {
                        val hasCamPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCamPermission) {
                            launchCameraCapture()
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    enabled = enabled && !isStagingProof,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ledgerColors.hairline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("proof_camera_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Take Photo",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!cameraFeedback.isNullOrBlank()) {
                Text(
                    text = cameraFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = ledgerColors.overdueInk,
                )
            }
        }
    }

    if (showFullPreview && selectedProofUri != null) {
        FullScreenProofViewerDialog(
            imageModel = selectedProofUri,
            title = "Selected Proof of Payment",
            note = "",
            onDismiss = { showFullPreview = false },
        )
    }
}

/**
 * Rich, auto-generated Sledger Official Payment Receipt modal with PNG download,
 * PNG image sharing, text summary sharing, and full-screen proof inspection.
 */
@Composable
fun PaymentReceiptModal(
    receipt: PaymentReceipt,
    isBusy: Boolean,
    showSealHint: Boolean = false,
    onDismiss: () -> Unit,
    onDownloadPng: () -> Unit,
    onShareImage: () -> Unit,
    onShareText: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val sourceAccent = fundingSourceColor(receipt.parsedFundingSource)
    val proofFile = remember(receipt.proofImagePath) {
        if (receipt.proofImagePath.isNotBlank()) File(receipt.proofImagePath) else null
    }
    var showFullProof by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        FlatDialogSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .testTag("payment_receipt_modal"),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                // Deep Teal Editorial Receipt Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ReceiptHeaderTeal)
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedCheckmarkBadge(
                                    color = ReceiptHeaderGold,
                                    size = 30.dp,
                                )
                                Text(
                                    text = "Sledger",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ReceiptHeaderCream,
                                )
                            }
                            Text(
                                text = "OFFICIAL PAYMENT RECEIPT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ReceiptHeaderGold,
                            )
                            Text(
                                text = "${receipt.receiptNumber} · ${ReceiptExportEngine.formatReceiptTimestamp(receipt.createdAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ReceiptHeaderMint,
                            )
                        }
                        IconButton(
                            onClick = { if (!isBusy) onDismiss() },
                            modifier = Modifier.testTag("receipt_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close receipt",
                                tint = ReceiptHeaderCream,
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Status + Money Source Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LedgerStatusStamp(
                            label = receipt.paymentMode,
                            tone = StampTone.SEALED,
                        )
                        FundingSourceTag(
                            source = receipt.parsedFundingSource,
                            label = receipt.fundingSourceLabel,
                        )
                    }

                    // Hero Paid Amount
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "AMOUNT PAID",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = CurrencyFormatter.formatPhp(receipt.amountPaidCents),
                            style = MonoFigureLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("receipt_amount_paid"),
                        )
                    }

                    // Essential Loan & Balance Details
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, ledgerColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReceiptPairRow("Borrower", receipt.borrowerName)
                            if (receipt.borrowerPhone.isNotBlank()) {
                                ReceiptPairRow("Contact", receipt.borrowerPhone)
                            }
                            HorizontalDivider(color = ledgerColors.hairline)
                            ReceiptPairRow(
                                label = "Remaining Balance",
                                value = CurrencyFormatter.formatPhp(receipt.remainingBalanceAfterCents),
                                valueColor = if (receipt.remainingBalanceAfterCents == 0L) {
                                    ledgerColors.sealedInk
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                },
                            )
                            ReceiptPairRow(
                                label = "Paid / Total Due",
                                value = "${CurrencyFormatter.formatPhp(receipt.totalPaidAfterCents)} / ${CurrencyFormatter.formatPhp(receipt.totalDueWithFeesCents)}",
                                valueColor = ledgerColors.sealedInk,
                            )
                            ReceiptPairRow(
                                label = "Progress",
                                value = "${receipt.paidInstallmentsAfter} / ${receipt.totalInstallments} installments",
                            )
                            HorizontalDivider(color = ledgerColors.hairline)
                            ReceiptPairRow("Principal", CurrencyFormatter.formatPhp(receipt.principalCents))
                            ReceiptPairRow(
                                label = "Due to ${receipt.fundingSourceLabel}",
                                value = CurrencyFormatter.formatPhp(receipt.sourcePaybackCents),
                                valueColor = sourceAccent,
                            )
                            if (receipt.myInterestCents > 0L) {
                                ReceiptPairRow(
                                    label = "My Net Income",
                                    value = CurrencyFormatter.formatPhp(receipt.myInterestCents),
                                    valueColor = ledgerColors.sealedInk,
                                )
                            }
                            if (receipt.lateFeeSnapshotCents > 0L) {
                                ReceiptPairRow(
                                    label = "Late Fees",
                                    value = CurrencyFormatter.formatPhp(receipt.lateFeeSnapshotCents),
                                    valueColor = ledgerColors.overdueInk,
                                )
                            }
                        }
                    }

                    // Applied Installments
                    if (receipt.coveredInstallmentsSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, ledgerColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "APPLIED TO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = receipt.coveredInstallmentsSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    // Payment Note
                    if (receipt.note.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ledgerColors.pendingBg.copy(alpha = if (ledgerColors.isDark) 0.72f else 0.80f),
                            border = BorderStroke(1.dp, ledgerColors.pendingInk.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Notes,
                                        contentDescription = null,
                                        tint = ledgerColors.pendingInk,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "PAYMENT NOTE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.pendingInk,
                                    )
                                }
                                Text(
                                    text = receipt.note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }

                    // Proof of Payment Photo Preview
                    if (proofFile != null && proofFile.exists()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "PROOF OF PAYMENT (TAP TO EXPAND)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .clickable { showFullProof = true }
                                    .testTag("receipt_proof_preview"),
                            ) {
                                AsyncImage(
                                    model = proofFile,
                                    contentDescription = "Proof of payment photo for ${receipt.receiptNumber}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.62f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ZoomIn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Full Photo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Download & Share Actions
                    Button(
                        onClick = onDownloadPng,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("receipt_download_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Download PNG Receipt", style = MaterialTheme.typography.labelLarge)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onShareImage,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("receipt_share_image_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Image", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onShareText,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ledgerColors.hairline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("receipt_share_text_button"),
                        ) {
                            Text("Share Text", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (showSealHint) {
                        Button(
                            onClick = onDismiss,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ledgerColors.sealedInk,
                                contentColor = MaterialTheme.colorScheme.background,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("receipt_proceed_seal_button"),
                        ) {
                            Text("Continue to Seal Loan", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    if (showFullProof && proofFile != null && proofFile.exists()) {
        FullScreenProofViewerDialog(
            imageModel = proofFile,
            title = "${receipt.receiptNumber} · ${receipt.borrowerName}",
            note = receipt.note,
            onDismiss = { showFullProof = false },
        )
    }
}

@Composable
fun FullScreenProofViewerDialog(
    imageModel: Any,
    title: String,
    note: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B0D11),
            border = BorderStroke(1.dp, Color(0xFF252C38)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("full_proof_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close full photo viewer",
                            tint = Color.White,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = "Full-size proof of payment photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (note.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151921),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "NOTE",
                                style = MaterialTheme.typography.labelSmall,
                                color = ReceiptHeaderGold,
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptPairRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            style = MonoFigureSmall,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
