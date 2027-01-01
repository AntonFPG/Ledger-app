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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudAuthManager
import com.example.cloud.CloudAuthResult
import com.example.cloud.CloudSyncState
import com.example.cloud.CloudSyncStatus
import com.example.data.AdminProfile
import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.LedgerBackupSnapshot
import com.example.data.RestoreSummary
import kotlinx.coroutines.launch
import com.example.domain.CurrencyFormatter
import com.example.domain.LedgerDate
import com.example.notifications.PaymentAlertReceiver
import com.example.notifications.SmartAlertPreferences
import com.example.ui.components.LedgerStatusStamp
import com.example.ui.components.MasterPasscodeSetupDialog
import com.example.ui.components.NumericPasscodeKeypad
import com.example.ui.components.PasscodeDotRow
import com.example.ui.components.SledgerAnimatedSwitch
import com.example.ui.components.SledgerCard
import com.example.ui.components.SledgerEmptyStateCard
import com.example.ui.components.SledgerFilterPill
import com.example.ui.components.SledgerScreenHeader
import com.example.ui.components.SledgerSectionLabel
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.StampTone
import com.example.ui.components.formatTimestampShort
import com.example.BuildConfig
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureSmall
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateRelease
import com.example.update.AppUpdateUiState
import java.io.File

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
    cloudState: CloudSyncState,
    updateRepo: String,
    updateState: AppUpdateUiState,
    isDarkTheme: Boolean,
    isBusy: Boolean,
    onUpdateAlertPreferences: (SmartAlertPreferences) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSendTestAlert: () -> Unit,
    onCloudSignInResult: (CloudAuthResult) -> Unit,
    onCloudSignOut: () -> Unit,
    onToggleCloudAutoSync: (Boolean) -> Unit,
    onCloudBackupNow: () -> Unit,
    onPrepareCloudRestore: () -> Unit,
    onConfirmCloudRestore: () -> Unit,
    onDismissCloudRestore: () -> Unit,
    onSaveUpdateRepo: (String) -> Result<String>,
    onCheckForUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateRelease) -> Unit,
    onInstallReadyApk: (File, AppUpdateRelease) -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onReadBackupUri: (Uri, (Result<Pair<String, LedgerBackupSnapshot>>) -> Unit) -> Unit,
    onRestoreBackupWithPasscode: (String, String, (Result<RestoreSummary>) -> Unit) -> Unit,
    onRotatePasscode: (currentPasscode: String, newPasscode: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onInitializePasscode: (newPasscode: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current
    var isSigningIn by remember { mutableStateOf(false) }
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
    var showEditRepoDialog by remember { mutableStateOf(false) }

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
                    subtitle = "Alerts, Cloud & JSON backup",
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
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, ledgerColors.hairline),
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
                                    if (urgentAlertCount > 0) ledgerColors.overdueInk else MaterialTheme.colorScheme.onSurfaceVariant,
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

            // 2. Cloud Backup (Optional Google Sign-In) Card
            item(key = "section_cloud_backup") {
                StaggeredReveal(index = 1) {
                    val isSyncing = cloudState.status == CloudSyncStatus.SYNCING
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val (stampLabel, stampTone) = when (cloudState.status) {
                                CloudSyncStatus.SYNCED -> "Synced" to StampTone.SEALED
                                CloudSyncStatus.SYNCING -> "Syncing" to StampTone.ACTIVE
                                CloudSyncStatus.ERROR -> "Retry" to StampTone.OVERDUE
                                CloudSyncStatus.IDLE -> "Ready" to StampTone.ACTIVE
                                CloudSyncStatus.SIGNED_OUT -> "Offline" to StampTone.NEUTRAL
                            }
                            SledgerSectionLabel(
                                text = "CLOUD BACKUP",
                                icon = if (cloudState.isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                iconTint = when (cloudState.status) {
                                    CloudSyncStatus.SYNCED -> ledgerColors.sealedInk
                                    CloudSyncStatus.ERROR -> ledgerColors.overdueInk
                                    CloudSyncStatus.SYNCING -> ledgerColors.activeInk
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                trailing = {
                                    LedgerStatusStamp(
                                        label = stampLabel,
                                        tone = stampTone,
                                        modifier = Modifier.testTag("cloud_sync_status_stamp"),
                                    )
                                },
                            )

                            if (!cloudState.isSignedIn) {
                                Text(
                                    text = "Optionally sign in with Google to back up loans, borrowers, schedules, and receipt metadata to your private Firebase cloud. Local JSON backup stays available.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        if (!isSigningIn) {
                                            isSigningIn = true
                                            scope.launch {
                                                val result = CloudAuthManager.signInWithGoogle(context)
                                                isSigningIn = false
                                                onCloudSignInResult(result)
                                            }
                                        }
                                    },
                                    enabled = !isBusy && !isSigningIn,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cloud_google_sign_in_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (isSigningIn) "Signing in..." else "Sign in with Google")
                                }
                            } else {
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
                                        VaultSpecRow(
                                            label = "Account",
                                            value = cloudState.userEmail ?: "Google Account",
                                            valueColor = MaterialTheme.colorScheme.onBackground,
                                        )
                                        HorizontalDivider(color = ledgerColors.hairline)
                                        VaultSpecRow(
                                            label = "Last backup",
                                            value = cloudState.lastSyncedAtMillis?.let { formatTimestampShort(it) } ?: "Not synced yet",
                                            valueColor = if (cloudState.lastSyncedAtMillis != null) {
                                                ledgerColors.sealedInk
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }

                                SmartAlertToggleRow(
                                    title = "Auto-sync to cloud",
                                    subtitle = "Syncs changes automatically after edits",
                                    checked = cloudState.autoSyncEnabled,
                                    testTag = "toggle_cloud_auto_sync",
                                    onCheckedChange = onToggleCloudAutoSync,
                                )

                                if (!cloudState.lastError.isNullOrBlank()) {
                                    Text(
                                        text = cloudState.lastError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.overdueInk,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = onCloudBackupNow,
                                        enabled = !isBusy && !isSyncing,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("cloud_backup_now_button"),
                                    ) {
                                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isSyncing) "Syncing..." else "Backup Now")
                                    }
                                    OutlinedButton(
                                        onClick = onPrepareCloudRestore,
                                        enabled = !isBusy && !isSyncing,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, ledgerColors.hairline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("cloud_restore_button"),
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restore")
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Proof photos remain local on this device.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    TextButton(
                                        onClick = onCloudSignOut,
                                        enabled = !isBusy && !isSyncing,
                                        modifier = Modifier.testTag("cloud_sign_out_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = ledgerColors.overdueInk,
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sign out", color = ledgerColors.overdueInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. JSON Backup & Restore Card
            item(key = "section_backup") {
                StaggeredReveal(index = 2) {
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

            // 4. App Updates (GitHub Releases) Card
            item(key = "section_app_updates") {
                StaggeredReveal(index = 3) {
                    val (stampLabel, stampTone) = when (updateState) {
                        is AppUpdateUiState.UpdateAvailable -> "v${updateState.release.versionName}" to StampTone.ACTIVE
                        is AppUpdateUiState.Downloading -> "${(updateState.progress * 100).toInt()}%" to StampTone.ACTIVE
                        is AppUpdateUiState.ReadyToInstall -> "Ready" to StampTone.SEALED
                        is AppUpdateUiState.UpToDate -> "Latest" to StampTone.SEALED
                        is AppUpdateUiState.Checking -> "Checking" to StampTone.ACTIVE
                        is AppUpdateUiState.Error -> "Retry" to StampTone.OVERDUE
                        AppUpdateUiState.Idle -> "v${BuildConfig.VERSION_NAME}" to StampTone.NEUTRAL
                    }
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SledgerSectionLabel(
                                text = "APP UPDATES",
                                icon = Icons.Rounded.SystemUpdate,
                                iconTint = when (updateState) {
                                    is AppUpdateUiState.UpToDate,
                                    is AppUpdateUiState.ReadyToInstall -> ledgerColors.sealedInk
                                    is AppUpdateUiState.Error -> ledgerColors.overdueInk
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                trailing = {
                                    LedgerStatusStamp(
                                        label = stampLabel,
                                        tone = stampTone,
                                        modifier = Modifier.testTag("app_update_status_stamp"),
                                    )
                                },
                            )

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, ledgerColors.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "GitHub Releases · v${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = updateRepo,
                                            style = MonoFigureSmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    IconButton(
                                        onClick = { showEditRepoDialog = true },
                                        enabled = updateState !is AppUpdateUiState.Downloading &&
                                            updateState !is AppUpdateUiState.Checking,
                                        modifier = Modifier.testTag("edit_update_repo_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit GitHub repository",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }

                            when (val state = updateState) {
                                AppUpdateUiState.Idle -> Unit
                                AppUpdateUiState.Checking -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Checking latest GitHub release...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                is AppUpdateUiState.UpToDate -> {
                                    Text(
                                        text = "You're running the latest version (v${state.currentVersion}).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ledgerColors.sealedInk,
                                    )
                                }
                                is AppUpdateUiState.UpdateAvailable -> {
                                    val sizeLabel = AppUpdateManager.formatFileSize(state.release.apkSizeBytes)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = buildString {
                                                append("Version v${state.release.versionName} available")
                                                if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ledgerColors.activeInk,
                                        )
                                        if (state.release.releaseNotes.isNotBlank()) {
                                            Text(
                                                text = state.release.releaseNotes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                is AppUpdateUiState.Downloading -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Downloading v${state.release.versionName}... ${(state.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        LinearProgressIndicator(
                                            progress = { state.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        )
                                    }
                                }
                                is AppUpdateUiState.ReadyToInstall -> {
                                    Text(
                                        text = "v${state.release.versionName} downloaded. Tap below if the installer didn't open.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ledgerColors.sealedInk,
                                    )
                                }
                                is AppUpdateUiState.Error -> {
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.overdueInk,
                                    )
                                }
                            }

                            when (val state = updateState) {
                                is AppUpdateUiState.UpdateAvailable -> {
                                    Button(
                                        onClick = { onDownloadAndInstallUpdate(state.release) },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("download_install_update_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Download & Install v${state.release.versionName}")
                                    }
                                }
                                is AppUpdateUiState.ReadyToInstall -> {
                                    Button(
                                        onClick = { onInstallReadyApk(state.apkFile, state.release) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("install_ready_update_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Install v${state.release.versionName}")
                                    }
                                }
                                else -> {
                                    val isWorking = state is AppUpdateUiState.Checking || state is AppUpdateUiState.Downloading
                                    OutlinedButton(
                                        onClick = onCheckForUpdates,
                                        enabled = !isWorking,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, ledgerColors.hairline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("check_for_updates_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            when (state) {
                                                is AppUpdateUiState.Checking -> "Checking..."
                                                is AppUpdateUiState.Downloading -> "Downloading..."
                                                else -> "Check for Updates"
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Downloaded APKs are deleted automatically after updating.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 5. Verdict Seal PIN Card
            item(key = "section_security") {
                StaggeredReveal(index = 4) {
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

            // 6. Appearance & Local Spec Card
            item(key = "section_appearance") {
                StaggeredReveal(index = 5) {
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
                                        imageVector = Icons.Rounded.DarkMode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text("Dark Mode", style = MaterialTheme.typography.titleMedium)
                            }
                            LedgerStatusStamp(
                                label = "Always On",
                                tone = StampTone.ACTIVE,
                                modifier = Modifier.testTag("dark_theme_always_on_stamp"),
                            )
                        }
                        HorizontalDivider(color = ledgerColors.hairline)
                        Text(
                            text = "Offline-First SQLite · PHP (₱) · <1–6 Months · Optional Cloud Sync",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                }
            }
        }
    }

    // Edit GitHub Repository Dialog
    if (showEditRepoDialog) {
        var repoDraft by remember(updateRepo) { mutableStateOf(updateRepo) }
        var repoError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showEditRepoDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("GitHub Repository", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your public GitHub repo in owner/repo format (or paste its URL).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = repoDraft,
                        onValueChange = {
                            repoDraft = it
                            repoError = null
                        },
                        singleLine = true,
                        label = { Text("owner/repo") },
                        placeholder = { Text(AppUpdateManager.DEFAULT_GITHUB_REPO) },
                        isError = repoError != null,
                        supportingText = repoError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_repo_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveUpdateRepo(repoDraft)
                            .onSuccess { showEditRepoDialog = false }
                            .onFailure { err -> repoError = err.localizedMessage ?: "Invalid repository format." }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_update_repo_button"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditRepoDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Cloud Restore Confirmation Dialog
    val pendingCloudMeta = cloudState.pendingRestoreMeta
    if (pendingCloudMeta != null) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) onDismissCloudRestore() },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Restore from Cloud?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Replace your local ledger with the cloud backup saved on ${formatTimestampShort(pendingCloudMeta.lastBackupAtMillis)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, ledgerColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VaultSpecRow("Loans", "${pendingCloudMeta.loanCount}", ledgerColors.activeInk)
                            VaultSpecRow("Borrowers", "${pendingCloudMeta.borrowerCount}", MaterialTheme.colorScheme.onBackground)
                            VaultSpecRow("Receipts", "${pendingCloudMeta.receiptCount} (no photos)", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCloudRestore,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_cloud_restore_button"),
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissCloudRestore,
                    enabled = !isBusy,
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    // Passcode Confirmation Dialog before Restoring JSON Backup
    val restorePair = pendingRestorePayload
    if (restorePair != null) {
        val (jsonText, snapshot) = restorePair
        var restorePin by remember(jsonText) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingRestorePayload = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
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
            containerColor = MaterialTheme.colorScheme.surface,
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
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, ledgerColors.hairline, rowShape)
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
        SledgerAnimatedSwitch(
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
