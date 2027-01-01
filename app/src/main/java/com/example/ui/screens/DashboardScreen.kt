package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FundingSource
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.domain.CurrencyFormatter
import com.example.domain.LedgerDate
import com.example.domain.RepaymentFrequency
import com.example.notifications.PaymentAlertItem
import com.example.ui.components.AnimatedPhpAmount
import com.example.ui.components.AnimatedProgressTrack
import com.example.ui.components.FundingSourceTag
import com.example.ui.components.LedgerStatusStamp
import com.example.ui.components.PulsingStatusDot
import com.example.ui.components.SledgerCard
import com.example.ui.components.AnimatedArcProgress
import com.example.ui.components.SledgerEmptyStateCard
import com.example.ui.components.SledgerFilterPill
import com.example.ui.components.SledgerScreenHeader
import com.example.ui.components.SledgerSectionLabel
import com.example.ui.components.SledgerTonalIconButton
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.StampTone
import com.example.ui.components.fundingSourceColor
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureLarge
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall
import com.example.ui.viewmodel.LedgerHomeData
import com.example.ui.viewmodel.SourceBreakdownItem
import kotlin.math.roundToInt

private enum class DashboardFilter(val label: String) {
    ACTIVE("Active"),
    PENDING("Pending"),
    SEALED("Sealed"),
    ALL("All"),
}

@Composable
fun DashboardScreen(
    data: LedgerHomeData,
    onOpenLoan: (String) -> Unit,
    onCreateLoan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { LedgerDate.today() }
    val ledgerColors = LocalLedgerColors.current
    var selectedFilter by rememberSaveable { mutableStateOf(DashboardFilter.ACTIVE) }
    var selectedSourceKey by rememberSaveable { mutableStateOf<String?>(null) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredLoans = remember(data.loans, selectedFilter, selectedSourceKey, searchQuery) {
        val byStatus = when (selectedFilter) {
            DashboardFilter.ACTIVE -> data.loans.filter { it.parsedStatus == LoanStatus.ACTIVE }
            DashboardFilter.PENDING -> data.loans.filter { it.parsedStatus == LoanStatus.PENDING_VERIFICATION }
            DashboardFilter.SEALED -> data.loans.filter { it.parsedStatus.isClosed }
            DashboardFilter.ALL -> data.loans
        }
        val bySource = if (selectedSourceKey.isNullOrBlank()) {
            byStatus
        } else {
            byStatus.filter { loan ->
                val primaryMatch = "${loan.parsedFundingSource.name}|${loan.fundingSourceLabel}" == selectedSourceKey
                val topUpMatch = loan.isSplitFunded &&
                    loan.parsedTopUpSource != null &&
                    loan.topUpSourceLabel != null &&
                    "${loan.parsedTopUpSource!!.name}|${loan.topUpSourceLabel}" == selectedSourceKey
                primaryMatch || topUpMatch
            }
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) bySource else bySource.filter {
            it.borrowerName.contains(query, ignoreCase = true) ||
                it.fundingSourceLabel.contains(query, ignoreCase = true) ||
                (it.topUpSourceLabel?.contains(query, ignoreCase = true) == true)
        }
    }

    val pendingLoans = remember(data.loans) {
        data.loans.filter { it.parsedStatus == LoanStatus.PENDING_VERIFICATION }
    }

    val headerSubtitle = remember(data.summary.activeLoanCount, data.loans.size) {
        when {
            data.loans.isEmpty() -> "Personal local ledger"
            data.summary.activeLoanCount == 1 -> "1 active · ${data.loans.size} total"
            else -> "${data.summary.activeLoanCount} active · ${data.loans.size} total"
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .testTag("dashboard_lazy_list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Unified Screen Header
            item(key = "masthead") {
                SledgerScreenHeader(
                    title = stringResource(R.string.app_name),
                    subtitle = headerSubtitle,
                    actions = {
                        SledgerTonalIconButton(
                            icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchVisible) "Close search" else "Search loans",
                            active = searchVisible,
                            onClick = {
                                searchVisible = !searchVisible
                                if (!searchVisible) searchQuery = ""
                            },
                            modifier = Modifier.testTag("dashboard_toggle_search"),
                        )
                        if (data.loans.isNotEmpty()) {
                            SledgerTonalIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_new_loan),
                                active = true,
                                onClick = onCreateLoan,
                                modifier = Modifier.testTag("dashboard_add_loan_button"),
                            )
                        }
                    },
                )
            }

            // Smooth Expandable Search
            item(key = "search_bar") {
                AnimatedVisibility(
                    visible = searchVisible,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search borrower or funding source") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_search_input"),
                    )
                }
            }

            // Single Unified Portfolio + Principal by Source Card
            item(key = "unified_portfolio_card") {
                StaggeredReveal(index = 0) {
                    UnifiedPortfolioCard(
                        data = data,
                        selectedSourceKey = selectedSourceKey,
                        onToggleSourceKey = { key ->
                            selectedSourceKey = if (selectedSourceKey == key) null else key
                            if (selectedSourceKey != null) {
                                selectedFilter = DashboardFilter.ALL
                            }
                        },
                    )
                }
            }

            // Pending Verdict Card (Amber tinted soft card)
            if (pendingLoans.isNotEmpty()) {
                item(key = "pending_verdict_row") {
                    SledgerCard(
                        onClick = { onOpenLoan(pendingLoans.first().id) },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = ledgerColors.pendingBg,
                        borderColor = ledgerColors.pendingInk.copy(alpha = 0.28f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = ledgerColors.pendingInk,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "${pendingLoans.size} awaiting seal · ${pendingLoans.first().borrowerName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ledgerColors.pendingInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = ledgerColors.pendingInk,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // 7-Day Payment Alerts Card
            if (data.urgentSevenDayAlerts.isNotEmpty()) {
                val alertTone = ledgerColors.overdueInk
                item(key = "alerts_card") {
                    SledgerCard(
                        shape = RoundedCornerShape(20.dp),
                        borderColor = alertTone.copy(alpha = 0.30f),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        SledgerSectionLabel(
                            text = "DUE WITHIN 7 DAYS",
                            icon = Icons.Rounded.NotificationsActive,
                            iconTint = alertTone,
                            trailing = {
                                Text(
                                    text = "${data.urgentSevenDayAlerts.size} due",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = alertTone,
                                )
                            },
                            modifier = Modifier.testTag("dashboard_alerts_header"),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        data.urgentSevenDayAlerts.forEachIndexed { idx, alert ->
                            if (idx > 0) {
                                HorizontalDivider(color = ledgerColors.hairline)
                            }
                            AlertRowItem(
                                alert = alert,
                                onClick = { onOpenLoan(alert.loanId) },
                            )
                        }
                    }
                }
            } else if (data.allScheduledAlerts.isNotEmpty()) {
                val nextAlert = data.allScheduledAlerts.first()
                val nextAlertDate = LedgerDate.parseOrNull(nextAlert.alertDateIso)?.toShortDisplayString() ?: nextAlert.alertDateIso
                item(key = "next_alert_card") {
                    SledgerCard(
                        onClick = { onOpenLoan(nextAlert.loanId) },
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ledgerColors.activeInk.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = ledgerColors.activeInk,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = "Next smart alert · ${nextAlert.borrowerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = nextAlertDate,
                                style = MonoFigureSmall,
                                color = ledgerColors.activeInk,
                            )
                        }
                    }
                }
            }

            // Active Source Filter Indicator (when user tapped a breakdown row)
            if (selectedSourceKey != null) {
                val activeLabel = selectedSourceKey!!.substringAfter('|')
                item(key = "active_source_filter_bar") {
                    SledgerCard(
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Source: $activeLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { selectedSourceKey = null }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Unified Pill Filter Bar
            item(key = "filter_tabs") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(DashboardFilter.entries) { filter ->
                        val count = when (filter) {
                            DashboardFilter.ACTIVE -> data.summary.activeLoanCount
                            DashboardFilter.PENDING -> data.summary.pendingVerdictCount
                            DashboardFilter.SEALED -> data.summary.sealedLoanCount
                            DashboardFilter.ALL -> data.loans.size
                        }
                        val activeAccent = when (filter) {
                            DashboardFilter.ACTIVE -> ledgerColors.activeInk
                            DashboardFilter.PENDING -> ledgerColors.pendingInk
                            DashboardFilter.SEALED -> ledgerColors.sealedInk
                            DashboardFilter.ALL -> MaterialTheme.colorScheme.primary
                        }
                        SledgerFilterPill(
                            label = if (count > 0) "${filter.label} · $count" else filter.label,
                            selected = selectedFilter == filter,
                            accentColor = activeAccent,
                            onClick = { selectedFilter = filter },
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            // Empty State or Soft Rounded Loan Cards
            if (filteredLoans.isEmpty()) {
                item(key = "empty_ledger") {
                    SledgerEmptyStateCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = if (data.loans.isEmpty()) "No loans recorded yet" else "No matching loans",
                        subtitle = if (data.loans.isEmpty()) {
                            "Track loans by money source with smart payment reminders & receipts."
                        } else {
                            "Try clearing the filter or switching loan status."
                        },
                        actionLabel = if (data.loans.isEmpty()) "New Loan" else null,
                        actionIcon = if (data.loans.isEmpty()) Icons.Rounded.Add else null,
                        actionTestTag = if (data.loans.isEmpty()) "empty_state_issue_loan_button" else null,
                        onAction = if (data.loans.isEmpty()) onCreateLoan else null,
                    )
                }
            } else {
                itemsIndexed(filteredLoans, key = { _, loan -> loan.id }) { index, loan ->
                    StaggeredReveal(
                        index = (index + 1).coerceAtMost(6),
                        modifier = Modifier.animateItem(),
                    ) {
                        LoanSummaryCard(
                            loan = loan,
                            today = today,
                            onClick = { onOpenLoan(loan.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedPortfolioCard(
    data: LedgerHomeData,
    selectedSourceKey: String?,
    onToggleSourceKey: (String) -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val summary = data.summary
    val nonZeroItems = remember(summary.sourceBreakdown) {
        summary.sourceBreakdown.filter { it.sourcePaybackCents > 0L }
    }

    SledgerCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        // Upper Band: Collectible Hero + Differentiated Source Payback vs My Net Income + Collected
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "COLLECTIBLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (summary.overdueLoanCount > 0) {
                    LedgerStatusStamp(
                        label = "${summary.overdueLoanCount} Overdue",
                        tone = StampTone.OVERDUE,
                    )
                } else if (summary.activeLoanCount > 0) {
                    LedgerStatusStamp(
                        label = "${summary.activeLoanCount} Active",
                        tone = StampTone.ACTIVE,
                    )
                }
            }

            val portfolioCollectedRatio = if (summary.totalAllLoansCents > 0L) {
                (summary.totalCollectedCents.toFloat() / summary.totalAllLoansCents.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val pctLabel = "${(portfolioCollectedRatio * 100f).roundToInt()}%"

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AnimatedPhpAmount(
                        amountCents = summary.totalCollectibleCents,
                        style = MonoFigureLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("dashboard_total_collectible"),
                    )
                    Text(
                        text = if (summary.totalAllLoansCents > 0L) "$pctLabel collected overall" else "No loans yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.totalAllLoansCents > 0L) {
                    Spacer(modifier = Modifier.width(12.dp))
                    AnimatedArcProgress(
                        progress = portfolioCollectedRatio,
                        size = 64.dp,
                        strokeWidth = 6.dp,
                        centerLabel = pctLabel,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PortfolioMetricTile(
                    label = "SOURCE PAYBACK",
                    amountCents = summary.activeSourcePaybackCents,
                    dotColor = ledgerColors.activeInk,
                    valueColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_source_payback"),
                )
                PortfolioMetricTile(
                    label = "MY NET INCOME",
                    amountCents = summary.activeMyIncomeCents,
                    dotColor = ledgerColors.sealedInk,
                    valueColor = ledgerColors.sealedInk,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_my_income"),
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, ledgerColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "COLLECTED TO DATE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AnimatedPhpAmount(
                        amountCents = summary.totalCollectedCents,
                        style = MonoFigureSmall,
                        color = if (summary.totalCollectedCents > 0L) ledgerColors.sealedInk
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = ledgerColors.hairline)
        Spacer(modifier = Modifier.height(14.dp))

        // Lower Band: Integrated Money Sources Breakdown (without "Principal - " prefix)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_source_breakdown"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "MONEY SOURCES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnimatedPhpAmount(
                    amountCents = summary.totalAllSourcePaybackCents,
                    style = MonoFigureSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Animated multi-segment proportional bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (nonZeroItems.isNotEmpty()) {
                    nonZeroItems.forEach { item ->
                        val weightValue by animateFloatAsState(
                            targetValue = item.fraction.coerceAtLeast(0.03f),
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "segment_${item.source.name}_${item.label}",
                        )
                        Box(
                            modifier = Modifier
                                .weight(weightValue)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(fundingSourceColor(item.source)),
                        )
                    }
                } else {
                    FundingSource.entries.forEach { source ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(fundingSourceColor(source).copy(alpha = 0.28f)),
                        )
                    }
                }
            }

            // Clean <Source> rows (Payback = Principal + Native Interest; My Income separated)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                summary.sourceBreakdown.forEach { item ->
                    val itemKey = "${item.source.name}|${item.label}"
                    val isSelected = selectedSourceKey == itemKey
                    val tint = fundingSourceColor(item.source)
                    val hasLoans = item.loanCount > 0
                    val rowBg by animateColorAsState(
                        targetValue = if (isSelected) tint.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(180),
                        label = "breakdownRowBg_$itemKey",
                    )
                    val pct = (item.fraction * 100f).roundToInt()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(rowBg)
                            .clickable(enabled = hasLoans) { onToggleSourceKey(itemKey) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("source_breakdown_row_${item.source.name.lowercase()}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (hasLoans) tint else tint.copy(alpha = 0.55f)),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = when {
                                        isSelected -> tint
                                        hasLoans -> MaterialTheme.colorScheme.onBackground
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (hasLoans) {
                                    val detailMeta = buildString {
                                        append("${item.loanCount} ${if (item.loanCount == 1) "loan" else "loans"}")
                                        if (item.nativeInterestCents > 0L) {
                                            append(" · +${CurrencyFormatter.formatPhp(item.nativeInterestCents)} native")
                                        } else {
                                            append(" · $pct%")
                                        }
                                        if (item.myInterestCents > 0L) {
                                            append(" · My +${CurrencyFormatter.formatPhp(item.myInterestCents)}")
                                        }
                                    }
                                    Text(
                                        text = detailMeta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = CurrencyFormatter.formatPhp(item.sourcePaybackCents),
                            style = MonoFigureSmall,
                            color = if (hasLoans) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioMetricTile(
    label: String,
    amountCents: Long,
    dotColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, ledgerColors.hairline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedPhpAmount(
                amountCents = amountCents,
                style = MonoFigureMedium,
                color = valueColor,
            )
        }
    }
}

@Composable
private fun AlertRowItem(
    alert: PaymentAlertItem,
    onClick: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val toneColor = ledgerColors.overdueInk
    val stampTone = StampTone.OVERDUE

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("payment_alert_card_${alert.installmentId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            PulsingStatusDot(color = toneColor, size = 7.dp)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${alert.borrowerName} · #${alert.sequenceNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LedgerStatusStamp(
                        label = alert.badgeText,
                        tone = stampTone,
                        showDot = false,
                    )
                    Text(
                        text = "${alert.fundingSourceLabel} · ${CurrencyFormatter.formatPhp(alert.sourcePaybackShareCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fundingSourceColor(alert.fundingSource),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = CurrencyFormatter.formatPhp(alert.remainingCents),
            style = MonoFigureMedium,
            color = toneColor,
        )
    }
}

@Composable
private fun LoanSummaryCard(
    loan: Loan,
    today: LedgerDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val isOverdue = loan.isOverdueOn(today)
    val dueDate = LedgerDate.parseOrNull(loan.nextDueDateIso)
    val daysToNext = dueDate?.let { today.daysUntil(it) }
    val isDueSoon = !loan.locked && !loan.parsedStatus.isClosed && !isOverdue && daysToNext != null && daysToNext in 0L..7L

    val nextDueFormatted = dueDate?.toShortDisplayString()

    val (badgeLabel, badgeTone, progressColor) = when {
        loan.locked || loan.parsedStatus.isClosed -> Triple(loan.parsedStatus.displayLabel, StampTone.SEALED, ledgerColors.sealedInk)
        loan.parsedStatus == LoanStatus.PENDING_VERIFICATION -> Triple("Pending Seal", StampTone.PENDING, ledgerColors.pendingInk)
        isOverdue -> Triple("Overdue", StampTone.OVERDUE, ledgerColors.overdueInk)
        isDueSoon -> Triple(if (daysToNext == 0L) "Due Today" else "Due in ${daysToNext}d", StampTone.OVERDUE, ledgerColors.overdueInk)
        else -> Triple("Active", StampTone.ACTIVE, ledgerColors.activeInk)
    }

    val subtitle = if (loan.isShortTerm) {
        val disb = LedgerDate.parseOrNull(loan.disbursementDateIso)
        if (disb != null && dueDate != null) {
            val days = disb.daysUntil(dueDate)
            "${days}d · ${disb.toShortDisplayString()}–${dueDate.toShortDisplayString()}"
        } else {
            buildString {
                append("<1m · ${loan.paidInstallmentCount}/${loan.installmentCount}")
                if (!loan.locked && !loan.parsedStatus.isClosed && nextDueFormatted != null) {
                    append(" · Due $nextDueFormatted")
                }
            }
        }
    } else {
        val freqText = if (loan.parsedFrequency == RepaymentFrequency.MONTHLY) "Monthly" else "Bi-Monthly"
        buildString {
            append("${loan.durationMonths}m $freqText · ${loan.paidInstallmentCount}/${loan.installmentCount}")
            if (!loan.locked && !loan.parsedStatus.isClosed && nextDueFormatted != null) {
                append(" · Due $nextDueFormatted")
            }
        }
    }

    SledgerCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        accentBarColor = fundingSourceColor(loan.parsedFundingSource),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.testTag("loan_card_${loan.id}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = loan.borrowerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = CurrencyFormatter.formatPhp(
                        if (loan.locked) (loan.finalSettlementCents ?: loan.totalPaidCents)
                        else loan.remainingBalanceCents
                    ),
                    style = MonoFigureMedium,
                    color = if (loan.locked) ledgerColors.sealedInk else MaterialTheme.colorScheme.onBackground,
                )
            }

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
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                LedgerStatusStamp(label = badgeLabel, tone = badgeTone)
            }

            if (loan.effectiveMyInterestCents > 0L || loan.nativeInterestCents > 0L || loan.isSplitFunded) {
                val termCount = loan.installmentCount.coerceAtLeast(1)
                val isMultiTerm = termCount > 1 && !loan.isShortTerm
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
                    com.example.domain.ScheduleGenerator.splitForInstallment(
                        principalCents = loan.principalCents,
                        nativeInterestCents = loan.nativeInterestCents,
                        myInterestCents = loan.effectiveMyInterestCents,
                        installmentCount = termCount,
                        sequenceNumber = 1,
                        topUpPrincipalCents = loan.topUpPrincipalCents,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (loan.effectiveMyInterestCents > 0L) {
                        Text(
                            text = "Net +${CurrencyFormatter.formatPhp(perTerm.myInterestCents)}$termSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = ledgerColors.sealedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (perTerm.isSplitFunded) {
                        val topUpTint = loan.parsedTopUpSource?.let { fundingSourceColor(it) } ?: ledgerColors.activeInk
                        Text(
                            text = "Recoup ${CurrencyFormatter.formatPhp(perTerm.topUpPrincipalCents)}$termSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = topUpTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (loan.nativeInterestCents > 0L) {
                        Text(
                            text = "Nat ${CurrencyFormatter.formatPhp(perTerm.nativeInterestCents)}$termSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = fundingSourceColor(loan.parsedFundingSource),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            AnimatedProgressTrack(
                progress = loan.progressFraction,
                color = progressColor,
                height = 5.dp,
            )
        }
    }
}
