package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AdminProfile
import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.LedgerBackupSnapshot
import com.example.data.RestoreSummary
import com.example.domain.CurrencyFormatter
import com.example.domain.LedgerDate
import com.example.notifications.PaymentAlertReceiver
import com.example.notifications.SmartAlertPreferences
import com.example.ui.components.LedgerStatusStamp
import com.example.ui.components.MasterPasscodeSetupDialog
import com.example.ui.components.NumericPasscodeKeypad
import com.example.ui.components.PasscodeDotRow
import com.example.ui.components.SledgerCard
import com.example.ui.components.SledgerEmptyStateCard
import com.example.ui.components.SledgerFilterPill
import com.example.ui.components.SledgerScreenHeader
import com.example.ui.components.SledgerSectionLabel
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.StampTone
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureSmall

private enum class AuditFilter(val label: String) {
    ALL("All"),
    PAYMENTS("Payments"),
    VERDICTS("Verdicts"),
    LOANS("Loans"),
    ADJUSTMENTS("Adjustments"),
}

@Composable
fun AuditLogScreen(
    auditLogs: List<AuditLog>,
    onOpenLoan: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    var selectedFilter by rememberSaveable { mutableStateOf(AuditFilter.ALL) }

    val filteredLogs = remember(auditLogs, selectedFilter) {
        when (selectedFilter) {
            AuditFilter.ALL -> auditLogs
            AuditFilter.PAYMENTS -> auditLogs.filter {
                it.parsedActionType == AuditActionType.PAYMENT_FULL ||
                    it.parsedActionType == AuditActionType.PAYMENT_PARTIAL ||
                    it.parsedActionType == AuditActionType.LATE_FEE_APPLIED
            }
            AuditFilter.VERDICTS -> auditLogs.filter {
                it.parsedActionType == AuditActionType.PENDING_VERDICT_ENTERED ||
                    it.parsedActionType == AuditActionType.VERDICT_SEALED
            }
            AuditFilter.LOANS -> auditLogs.filter {
                it.parsedActionType == AuditActionType.LOAN_CREATED ||
                    it.parsedActionType == AuditActionType.LOAN_DELETED
            }
            AuditFilter.ADJUSTMENTS -> auditLogs.filter {
                it.parsedActionType == AuditActionType.POST_CLOSE_ADJUSTMENT ||
                    it.parsedActionType == AuditActionType.PASSCODE_UPDATED ||
                    it.parsedActionType == AuditActionType.BACKUP_RESTORED ||
                    it.parsedActionType == AuditActionType.LOAN_DELETED ||
                    it.parsedActionType == AuditActionType.BORROWER_DELETED
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "audit_header") {
                SledgerScreenHeader(
                    title = "Audit",
                    subtitle = when (auditLogs.size) {
                        0 -> "Append-only ledger log"
                        1 -> "1 recorded event"
                        else -> "${auditLogs.size} recorded events"
                    },
                )
            }

            item(key = "audit_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(AuditFilter.entries) { filter ->
                        val accent = when (filter) {
                            AuditFilter.ALL -> MaterialTheme.colorScheme.primary
                            AuditFilter.PAYMENTS -> ledgerColors.sealedInk
                            AuditFilter.VERDICTS -> ledgerColors.pendingInk
                            AuditFilter.LOANS -> ledgerColors.activeInk
                            AuditFilter.ADJUSTMENTS -> MaterialTheme.colorScheme.onBackground
                        }
                        SledgerFilterPill(
                            label = filter.label,
                            selected = selectedFilter == filter,
                            accentColor = accent,
                            onClick = { selectedFilter = filter },
                            modifier = Modifier.testTag("audit_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredLogs.isEmpty()) {
                item(key = "audit_empty") {
                    SledgerEmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "No audit entries yet",
                        subtitle = "Payments, newly issued loans, sealed verdicts, and backup restores are logged here.",
                    )
                }
            } else {
                itemsIndexed(filteredLogs, key = { _, log -> log.id }) { index, log ->
                    val (stampTone, amountColor) = when (log.parsedActionType) {
                        AuditActionType.VERDICT_SEALED, AuditActionType.PAYMENT_FULL ->
                            StampTone.SEALED to ledgerColors.sealedInk
                        AuditActionType.PENDING_VERDICT_ENTERED, AuditActionType.PAYMENT_PARTIAL ->
                            StampTone.PENDING to ledgerColors.pendingInk
                        AuditActionType.LATE_FEE_APPLIED,
                        AuditActionType.LOAN_DELETED,
                        AuditActionType.BORROWER_DELETED ->
                            StampTone.OVERDUE to ledgerColors.overdueInk
                        AuditActionType.LOAN_CREATED ->
                            StampTone.ACTIVE to ledgerColors.activeInk
                        else -> StampTone.NEUTRAL to MaterialTheme.colorScheme.onBackground
                    }

                    StaggeredReveal(
                        index = index.coerceAtMost(6),
                        modifier = Modifier.animateItem(),
                    ) {
                        SledgerCard(
                            onClick = if (log.loanId != null) { { onOpenLoan(log.loanId) } } else null,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LedgerStatusStamp(
                                    label = log.parsedActionType.displayLabel,
                                    tone = stampTone,
                                )
                                Text(
                                    text = formatTimestampShort(log.createdAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                )
                                if (log.amountCents != 0L) {
                                    Text(
                                        text = CurrencyFormatter.formatSignedPhp(log.amountCents),
                                        style = MonoFigureSmall,
                                        color = amountColor,
                                    )
                                }
                            }

                            if (!log.borrowerName.isNullOrBlank() || !log.signatureHash.isNullOrBlank()) {
                                val detail = buildString {
                                    if (!log.borrowerName.isNullOrBlank()) append(log.borrowerName)
                                    if (!log.signatureHash.isNullOrBlank()) {
                                        if (isNotEmpty()) append(" · ")
                                        append("SHA-256 ${log.signatureHash.take(12)}")
                                    }
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultSettingsScreen(
    adminProfile: AdminProfile?,
    scheduledAlertCount: Int,
    urgentAlertCount: Int,
    alertPreferences: SmartAlertPreferences,
    isDarkTheme: Boolean,
    isBusy: Boolean,
    onUpdateAlertPreferences: (SmartAlertPreferences) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSendTestAlert: () -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onReadBackupUri: (Uri, (Result<Pair<String, LedgerBackupSnapshot>>) -> Unit) -> Unit,
    onRestoreBackupWithPasscode: (String, String, (Result<RestoreSummary>) -> Unit) -> Unit,
    onRotatePasscode: (currentPasscode: String, newPasscode: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onInitializePasscode: (newPasscode: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    var hasNotifPermission by remember {
        mutableStateOf(PaymentAlertReceiver.hasNotificationPermission(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted || PaymentAlertReceiver.hasNotificationPermission(context)
        if (hasNotifPermission) {
            onSendTestAlert()
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            onExportBackupUri(uri)
        }
    }

    var pendingRestorePayload by remember { mutableStateOf<Pair<String, LedgerBackupSnapshot>?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onReadBackupUri(uri) { result ->
                result.onSuccess { pair ->
                    restoreError = null
                    pendingRestorePayload = pair
                }
            }
        }
    }

    var showVerifyCurrentForRotate by remember { mutableStateOf(false) }
    var verifiedCurrentPasscode by remember { mutableStateOf<String?>(null) }
    var rotateError by remember { mutableStateOf<String?>(null) }
    var showInitPasscodeDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "vault_header") {
                SledgerScreenHeader(
                    title = "Vault",
                    subtitle = "Alerts, JSON backup & local settings",
                )
            }

            // 1. Smart Notifications Card
            item(key = "section_alerts") {
                StaggeredReveal(index = 0) {
                SledgerCard(shape = RoundedCornerShape(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SledgerSectionLabel(
                            text = "SMART NOTIFICATIONS",
                            icon = Icons.Rounded.NotificationsActive,
                            iconTint = ledgerColors.activeInk,
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ledgerColors.glassFill,
                            border = BorderStroke(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    listOf(ledgerColors.glassBorderTop, ledgerColors.glassBorderBottom),
                                ),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VaultSpecRow("Tracked open", "$scheduledAlertCount installments", ledgerColors.activeInk)
                                HorizontalDivider(color = ledgerColors.hairline)
                                VaultSpecRow(
                                    "Due within 7d",
                                    "$urgentAlertCount urgent",
                                    if (urgentAlertCount > 0) ledgerColors.pendingInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(color = ledgerColors.hairline)
                                VaultSpecRow(
                                    "Notifications",
                                    if (hasNotifPermission) "Enabled" else "Off",
                                    if (hasNotifPermission) ledgerColors.sealedInk else ledgerColors.overdueInk,
                                )
                            }
                        }

                        // 3 Smart Alert Category Toggles
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SmartAlertToggleRow(
                                title = "Tiered Due Reminders",
                                subtitle = "7d, 3d, 1d before & due day (9:00 AM)",
                                checked = alertPreferences.dueRemindersEnabled,
                                testTag = "toggle_alert_due",
                                onCheckedChange = { checked ->
                                    onUpdateAlertPreferences(alertPreferences.copy(dueRemindersEnabled = checked))
                                },
                            )
                            HorizontalDivider(color = ledgerColors.hairline)
                            SmartAlertToggleRow(
                                title = "Overdue & Late-Fee Alerts",
                                subtitle = "+1d, +3d & +7d past due until cleared",
                                checked = alertPreferences.overdueAlertsEnabled,
                                testTag = "toggle_alert_overdue",
                                onCheckedChange = { checked ->
                                    onUpdateAlertPreferences(alertPreferences.copy(overdueAlertsEnabled = checked))
                                },
                            )
                            HorizontalDivider(color = ledgerColors.hairline)
                            SmartAlertToggleRow(
                                title = "Money-Source Payback",
                                subtitle = "3d before & due day source share (10:00 AM)",
                                checked = alertPreferences.sourcePaybackEnabled,
                                testTag = "toggle_alert_source",
                                onCheckedChange = { checked ->
                                    onUpdateAlertPreferences(alertPreferences.copy(sourcePaybackEnabled = checked))
                                },
                            )
                        }

                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("enable_notifications_button"),
                            ) {
                                Text("Enable Alerts")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSendTestAlert,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ledgerColors.hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_test_alert_button"),
                            ) {
                                Text("Send Test Alert")
                            }
                        }
                    }
                }
                }
            }

            // 2. JSON Backup & Restore Card
            item(key = "section_backup") {
                StaggeredReveal(index = 1) {
                SledgerCard(shape = RoundedCornerShape(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SledgerSectionLabel(
                            text = "LOCAL JSON BACKUP",
                            icon = Icons.Rounded.CloudUpload,
                            iconTint = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    val stamp = LedgerDate.today().toIsoString()
                                    exportBackupLauncher.launch("sledger_backup_$stamp.json")
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_json_backup_button"),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export")
                            }
                            OutlinedButton(
                                onClick = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ledgerColors.hairline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("restore_json_backup_button"),
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
                }
            }

            // 3. Verdict Seal PIN Card
            item(key = "section_security") {
                StaggeredReveal(index = 2) {
                SledgerCard(shape = RoundedCornerShape(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SledgerSectionLabel(
                            text = "VERDICT SEAL PIN",
                            icon = Icons.Rounded.Key,
                            iconTint = ledgerColors.sealedInk,
                        )
                        VaultActionRow(
                            icon = Icons.Rounded.Key,
                            label = if (adminProfile != null) "Change Seal PIN" else "Set Seal PIN",
                            enabled = !isBusy,
                            testTag = "rotate_master_passcode_button",
                            onClick = {
                                rotateError = null
                                if (adminProfile != null) {
                                    showVerifyCurrentForRotate = true
                                } else {
                                    showInitPasscodeDialog = true
                                }
                            },
                        )
                    }
                }
                }
            }

            // 4. Appearance & Local Spec Card
            item(key = "section_appearance") {
                StaggeredReveal(index = 3) {
                SledgerCard(shape = RoundedCornerShape(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text("Dark Mode", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = isDarkTheme,
                                onCheckedChange = onToggleDarkTheme,
                                modifier = Modifier.testTag("toggle_dark_theme_switch"),
                            )
                        }
                        HorizontalDivider(color = ledgerColors.hairline)
                        Text(
                            text = "Local-Only SQLite · PHP (₱) · 1–6 Months · Zero Sign-In",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                }
            }
        }
    }

    // Passcode Confirmation Dialog before Restoring JSON Backup
    val restorePair = pendingRestorePayload
    if (restorePair != null) {
        val (jsonText, snapshot) = restorePair
        var restorePin by remember(jsonText) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingRestorePayload = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = ledgerColors.glassFillStrong,
            title = { Text("Confirm Restore", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Replace local ledger with ${snapshot.loans.size} loans and ${snapshot.borrowers.size} borrowers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PasscodeDotRow(enteredCount = restorePin.length, errorTrigger = restoreError)
                    if (!restoreError.isNullOrBlank()) {
                        Text(
                            text = restoreError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = ledgerColors.overdueInk,
                        )
                    }
                    NumericPasscodeKeypad(
                        enabled = !isBusy,
                        onDigit = { d ->
                            restoreError = null
                            if (restorePin.length < 6) {
                                val next = restorePin + d
                                restorePin = next
                                if (next.length == 6) {
                                    onRestoreBackupWithPasscode(next, jsonText) { result ->
                                        result.onSuccess {
                                            pendingRestorePayload = null
                                        }.onFailure { err ->
                                            restoreError = err.localizedMessage ?: "Restore failed."
                                            restorePin = ""
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = {
                            if (restorePin.isNotEmpty()) restorePin = restorePin.dropLast(1)
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { pendingRestorePayload = null },
                    enabled = !isBusy,
                ) { Text("Cancel") }
            },
        )
    }

    if (showInitPasscodeDialog) {
        MasterPasscodeSetupDialog(
            title = "Set Seal PIN",
            subtitle = "Enter a 6-digit PIN for sealing loans.",
            isBusy = isBusy,
            errorMessage = rotateError,
            onDismiss = { showInitPasscodeDialog = false },
            onPasscodeConfirmed = { newCode ->
                onInitializePasscode(newCode) { result ->
                    result.onSuccess { showInitPasscodeDialog = false }
                        .onFailure { rotateError = it.localizedMessage }
                }
            },
        )
    }

    if (showVerifyCurrentForRotate && adminProfile != null) {
        var currentPinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) showVerifyCurrentForRotate = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = ledgerColors.glassFillStrong,
            title = { Text("Current Seal PIN", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PasscodeDotRow(enteredCount = currentPinInput.length, errorTrigger = rotateError)
                    if (!rotateError.isNullOrBlank()) {
                        Text(
                            text = rotateError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = ledgerColors.overdueInk,
                        )
                    }
                    NumericPasscodeKeypad(
                        enabled = !isBusy,
                        onDigit = { d ->
                            rotateError = null
                            if (currentPinInput.length < 6) {
                                val next = currentPinInput + d
                                currentPinInput = next
                                if (next.length == 6) {
                                    verifiedCurrentPasscode = next
                                    showVerifyCurrentForRotate = false
                                }
                            }
                        },
                        onBackspace = {
                            if (currentPinInput.isNotEmpty()) currentPinInput = currentPinInput.dropLast(1)
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showVerifyCurrentForRotate = false }) { Text("Cancel") }
            },
        )
    }

    val currentPin = verifiedCurrentPasscode
    if (currentPin != null && adminProfile != null) {
        MasterPasscodeSetupDialog(
            title = "New Seal PIN",
            subtitle = "Enter a new 6-digit PIN.",
            isBusy = isBusy,
            errorMessage = rotateError,
            onDismiss = { verifiedCurrentPasscode = null },
            onPasscodeConfirmed = { newCode ->
                onRotatePasscode(currentPin, newCode) { result ->
                    result.onSuccess {
                        verifiedCurrentPasscode = null
                    }.onFailure { err ->
                        rotateError = err.localizedMessage ?: "Failed to update PIN."
                        verifiedCurrentPasscode = null
                    }
                }
            },
        )
    }
}

@Composable
private fun VaultActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val rowShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(rowShape)
            .background(ledgerColors.glassFill)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(ledgerColors.glassBorderTop, ledgerColors.glassBorderBottom),
                ),
                shape = rowShape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SmartAlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun VaultSpecRow(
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
