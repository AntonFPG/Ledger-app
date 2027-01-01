package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Borrower
import com.example.data.FundingSource
import com.example.domain.BiMonthlyRule
import com.example.domain.CurrencyFormatter
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.LedgerDate
import com.example.domain.RepaymentFrequency
import com.example.domain.ScheduleGenerator
import com.example.ui.components.AnimatedPhpAmount
import com.example.ui.components.SledgerAnimatedSwitch
import com.example.ui.components.SledgerCard
import com.example.ui.components.SledgerSectionLabel
import com.example.ui.components.SledgerTonalIconButton
import com.example.ui.components.fundingSourceColor
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall

private enum class CreateLoanDatePickerTarget { START, DUE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateLoanScreen(
    borrowers: List<Borrower>,
    isBusy: Boolean,
    onNavigateBack: () -> Unit,
    onSubmitLoan: (
        existingBorrower: Borrower?,
        newBorrowerName: String,
        newBorrowerPhone: String,
        newBorrowerNotes: String,
        principalCents: Long,
        interestType: InterestType,
        interestRateBps: Int,
        durationMonths: Int,
        frequency: RepaymentFrequency,
        biMonthlyRule: BiMonthlyRule,
        disbursementDate: LedgerDate,
        lateFeeType: LateFeeType,
        lateFeeValue: Long,
        fundingSource: FundingSource,
        fundingSourceCustom: String,
        nativeInterestType: InterestType,
        nativeInterestRateBps: Int,
        customDueDate: LedgerDate?,
        topUpSource: FundingSource?,
        topUpSourceCustom: String,
        topUpPrincipalCents: Long,
    ) -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val activeBorrowers = remember(borrowers) { borrowers.filter { !it.archived } }
    var useNewBorrower by rememberSaveable { mutableStateOf(activeBorrowers.isEmpty()) }
    var selectedBorrowerId by rememberSaveable { mutableStateOf(activeBorrowers.firstOrNull()?.id ?: "") }

    var newBorrowerName by rememberSaveable { mutableStateOf("") }
    var newBorrowerPhone by rememberSaveable { mutableStateOf("") }
    var newBorrowerNotes by rememberSaveable { mutableStateOf("") }

    var principalInput by rememberSaveable { mutableStateOf("10000") }
    var nativeInterestType by rememberSaveable { mutableStateOf(InterestType.ZERO_INTEREST) }
    var nativeInterestRateInput by rememberSaveable { mutableStateOf("") }
    var interestType by rememberSaveable { mutableStateOf(InterestType.FLAT_MONTHLY) }
    var interestRateInput by rememberSaveable { mutableStateOf("5") }
    var durationMonths by rememberSaveable { mutableIntStateOf(3) }
    var isShortTerm by rememberSaveable { mutableStateOf(false) }
    var frequency by rememberSaveable { mutableStateOf(RepaymentFrequency.BI_MONTHLY) }
    var biMonthlyRule by rememberSaveable { mutableStateOf(BiMonthlyRule.FIXED_15_END) }
    var disbursementDateIso by rememberSaveable { mutableStateOf(LedgerDate.today().toIsoString()) }
    var customDueDateIso by rememberSaveable { mutableStateOf(LedgerDate.today().plusDays(14).toIsoString()) }
    var activeDatePickerTarget by remember { mutableStateOf<CreateLoanDatePickerTarget?>(null) }
    var lateFeeType by rememberSaveable { mutableStateOf(LateFeeType.NONE) }
    var lateFeeInput by rememberSaveable { mutableStateOf("") }
    var fundingSource by rememberSaveable { mutableStateOf(FundingSource.SHOPEE_SPAYLATER) }
    var customSourceInput by rememberSaveable { mutableStateOf("") }
    var enableSplitFunding by rememberSaveable { mutableStateOf(false) }
    var topUpSource by rememberSaveable { mutableStateOf(FundingSource.MY_SAVINGS) }
    var topUpCustomSourceInput by rememberSaveable { mutableStateOf("") }
    var topUpPrincipalInput by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val disbursementDate = remember(disbursementDateIso) {
        LedgerDate.parseOrNull(disbursementDateIso) ?: LedgerDate.today()
    }
    val customDueDate = remember(customDueDateIso, disbursementDate) {
        LedgerDate.parseOrNull(customDueDateIso) ?: disbursementDate.plusDays(14)
    }
    val shortTermDays = remember(disbursementDate, customDueDate) {
        disbursementDate.daysUntil(customDueDate)
    }
    val isShortTermRangeValid = shortTermDays in ScheduleGenerator.MIN_SHORT_TERM_DAYS..ScheduleGenerator.MAX_SHORT_TERM_DAYS
    val principalCents = remember(principalInput) {
        CurrencyFormatter.parsePesosToCentsOrNull(principalInput) ?: 0L
    }
    val rawTopUpCents = remember(topUpPrincipalInput, enableSplitFunding) {
        if (!enableSplitFunding) 0L
        else CurrencyFormatter.parsePesosToCentsOrNull(topUpPrincipalInput) ?: 0L
    }
    val isTopUpAmountValid = !enableSplitFunding || (rawTopUpCents > 0L && rawTopUpCents < principalCents)
    val effectiveTopUpCents = if (enableSplitFunding && isTopUpAmountValid) rawTopUpCents else 0L
    val nativeInterestRateBps = remember(nativeInterestRateInput, nativeInterestType) {
        if (nativeInterestType == InterestType.ZERO_INTEREST) 0
        else CurrencyFormatter.parsePercentToBpsOrNull(nativeInterestRateInput) ?: 0
    }
    val interestRateBps = remember(interestRateInput, interestType) {
        if (interestType == InterestType.ZERO_INTEREST) 0
        else CurrencyFormatter.parsePercentToBpsOrNull(interestRateInput) ?: 0
    }
    val lateFeeValue = remember(lateFeeType, lateFeeInput) {
        when (lateFeeType) {
            LateFeeType.NONE -> 0L
            LateFeeType.FLAT_CENTS -> CurrencyFormatter.parsePesosToCentsOrNull(lateFeeInput) ?: 0L
            LateFeeType.PERCENT_BPS -> (CurrencyFormatter.parsePercentToBpsOrNull(lateFeeInput) ?: 0).toLong()
        }
    }

    val effectiveSourceDisplayName = remember(fundingSource, customSourceInput) {
        if (fundingSource == FundingSource.OTHERS) {
            customSourceInput.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH).ifEmpty { fundingSource.displayLabel }
        } else {
            fundingSource.displayLabel
        }
    }
    val effectiveTopUpDisplayName = remember(topUpSource, topUpCustomSourceInput) {
        if (topUpSource == FundingSource.OTHERS) {
            topUpCustomSourceInput.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH).ifEmpty { topUpSource.displayLabel }
        } else {
            topUpSource.displayLabel
        }
    }

    val liveSchedule = remember(
        principalCents, interestType, interestRateBps,
        nativeInterestType, nativeInterestRateBps,
        isShortTerm, durationMonths, frequency, biMonthlyRule,
        disbursementDate, customDueDate, isShortTermRangeValid,
        effectiveTopUpCents,
    ) {
        if (principalCents <= 0L) {
            null
        } else if (isShortTerm) {
            if (!isShortTermRangeValid) null
            else ScheduleGenerator.generate(
                principalCents = principalCents,
                interestType = interestType,
                interestRateBps = interestRateBps,
                durationMonths = 0,
                frequency = RepaymentFrequency.ONE_TIME,
                biMonthlyRule = BiMonthlyRule.NONE,
                disbursementDate = disbursementDate,
                nativeInterestType = nativeInterestType,
                nativeInterestRateBps = nativeInterestRateBps,
                customDueDate = customDueDate,
                topUpPrincipalCents = effectiveTopUpCents,
            )
        } else {
            ScheduleGenerator.generate(
                principalCents = principalCents,
                interestType = interestType,
                interestRateBps = interestRateBps,
                durationMonths = durationMonths,
                frequency = frequency,
                biMonthlyRule = if (frequency == RepaymentFrequency.BI_MONTHLY) biMonthlyRule else BiMonthlyRule.NONE,
                disbursementDate = disbursementDate,
                nativeInterestType = nativeInterestType,
                nativeInterestRateBps = nativeInterestRateBps,
                topUpPrincipalCents = effectiveTopUpCents,
            )
        }
    }

    val blendedNativeRateBps = remember(liveSchedule, nativeInterestType, isShortTerm, durationMonths, shortTermDays) {
        if (liveSchedule == null || !liveSchedule.isSplitFunded || liveSchedule.nativeInterestCents <= 0L) {
            0
        } else {
            ScheduleGenerator.effectiveNativeRateBps(
                totalPrincipalCents = liveSchedule.principalCents,
                nativeInterestCents = liveSchedule.nativeInterestCents,
                nativeInterestType = nativeInterestType,
                durationMonths = if (isShortTerm) 0 else durationMonths,
                termDays = if (isShortTerm) shortTermDays.toInt().takeIf { it > 0 } else null,
            )
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.primary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
    )
    val chipShape = RoundedCornerShape(12.dp)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("New Loan", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    SledgerTonalIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .testTag("create_loan_back_button"),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 660.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Borrower Card
                item(key = "section_borrower") {
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SledgerSectionLabel(
                                text = "BORROWER",
                                icon = Icons.Rounded.Person,
                                iconTint = MaterialTheme.colorScheme.primary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (activeBorrowers.isNotEmpty()) {
                                    FilterChip(
                                        selected = !useNewBorrower,
                                        onClick = { useNewBorrower = false },
                                        label = { Text("Existing (${activeBorrowers.size})") },
                                        shape = chipShape,
                                        colors = chipColors,
                                        modifier = Modifier.testTag("borrower_mode_existing"),
                                    )
                                }
                                FilterChip(
                                    selected = useNewBorrower,
                                    onClick = { useNewBorrower = true },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("New") },
                                    shape = chipShape,
                                    colors = chipColors,
                                    modifier = Modifier.testTag("borrower_mode_new"),
                                )
                            }

                            if (!useNewBorrower && activeBorrowers.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(activeBorrowers, key = { it.id }) { borrower ->
                                        FilterChip(
                                            selected = selectedBorrowerId == borrower.id,
                                            onClick = { selectedBorrowerId = borrower.id },
                                            label = { Text(borrower.fullName) },
                                            shape = chipShape,
                                            colors = chipColors,
                                            modifier = Modifier.testTag("select_borrower_${borrower.id}"),
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = newBorrowerName,
                                    onValueChange = { newBorrowerName = it; validationError = null },
                                    label = { Text("Full name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_borrower_name_input"),
                                )
                                OutlinedTextField(
                                    value = newBorrowerPhone,
                                    onValueChange = { newBorrowerPhone = it },
                                    label = { Text("Phone (optional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_borrower_phone_input"),
                                )
                                OutlinedTextField(
                                    value = newBorrowerNotes,
                                    onValueChange = { newBorrowerNotes = it },
                                    label = { Text("Notes (optional)") },
                                    maxLines = 2,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_borrower_notes_input"),
                                )
                            }
                        }
                    }
                }

                // 2. Funding Source Card
                item(key = "section_funding_source") {
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SledgerSectionLabel(
                                text = "FUNDING SOURCE",
                                icon = Icons.Rounded.AccountBalanceWallet,
                                iconTint = fundingSourceColor(fundingSource),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FundingSource.entries.forEach { source ->
                                    val selected = fundingSource == source
                                    val sourceTint = fundingSourceColor(source)
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            fundingSource = source
                                            validationError = null
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(sourceTint),
                                            )
                                        },
                                        label = { Text(source.displayLabel) },
                                        shape = chipShape,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = sourceTint.copy(alpha = 0.20f),
                                            selectedLabelColor = sourceTint,
                                        ),
                                        modifier = Modifier.testTag("funding_source_${source.name.lowercase()}"),
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = fundingSource == FundingSource.OTHERS,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                            ) {
                                OutlinedTextField(
                                    value = customSourceInput,
                                    onValueChange = { incoming ->
                                        customSourceInput = incoming.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)
                                        validationError = null
                                    },
                                    label = { Text("Specify source") },
                                    placeholder = { Text("e.g. GCash, Maya, Bank") },
                                    supportingText = {
                                        Text("${customSourceInput.length}/${FundingSource.MAX_CUSTOM_LABEL_LENGTH} characters")
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("funding_source_custom_input"),
                                )
                            }
                        }
                    }
                }

                // 3. Amount, Native Interest & My Actual Interest Card
                item(key = "section_terms") {
                    val sourceTint = fundingSourceColor(fundingSource)
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SledgerSectionLabel(
                                text = "AMOUNT & INTEREST",
                                icon = Icons.Rounded.Payments,
                                iconTint = ledgerColors.sealedInk,
                            )
                            OutlinedTextField(
                                value = principalInput,
                                onValueChange = { principalInput = it; validationError = null },
                                label = { Text("Principal (PHP)") },
                                prefix = { Text("₱ ", style = MonoFigureSmall) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("loan_principal_input"),
                            )

                            // Optional 2-Source Split Funding Toggle & Top-Up Controls
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        enableSplitFunding = !enableSplitFunding
                                        validationError = null
                                    }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Split from 2nd source",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = "Add top-up cash & recoup separately",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                SledgerAnimatedSwitch(
                                    checked = enableSplitFunding,
                                    onCheckedChange = { checked ->
                                        enableSplitFunding = checked
                                        validationError = null
                                    },
                                    modifier = Modifier.testTag("toggle_split_funding"),
                                )
                            }

                            AnimatedVisibility(
                                visible = enableSplitFunding,
                                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                val topUpTint = fundingSourceColor(topUpSource)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, topUpTint.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = "TOP-UP SOURCE (RECOUPED TO YOU)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = topUpTint,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            FundingSource.entries.forEach { src ->
                                                val srcTint = fundingSourceColor(src)
                                                FilterChip(
                                                    selected = topUpSource == src,
                                                    onClick = {
                                                        topUpSource = src
                                                        validationError = null
                                                    },
                                                    leadingIcon = {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(srcTint),
                                                        )
                                                    },
                                                    label = { Text(src.shortLabel) },
                                                    shape = chipShape,
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = srcTint.copy(alpha = 0.20f),
                                                        selectedLabelColor = srcTint,
                                                    ),
                                                    modifier = Modifier.testTag("topup_source_${src.name.lowercase()}"),
                                                )
                                            }
                                        }
                                        AnimatedVisibility(
                                            visible = topUpSource == FundingSource.OTHERS,
                                            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                                            exit = shrinkVertically(tween(140)) + fadeOut(tween(120)),
                                        ) {
                                            OutlinedTextField(
                                                value = topUpCustomSourceInput,
                                                onValueChange = { incoming ->
                                                    topUpCustomSourceInput = incoming.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)
                                                    validationError = null
                                                },
                                                label = { Text("Specify top-up source") },
                                                placeholder = { Text("e.g. Emergency Fund") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("topup_source_custom_input"),
                                            )
                                        }
                                        OutlinedTextField(
                                            value = topUpPrincipalInput,
                                            onValueChange = { topUpPrincipalInput = it; validationError = null },
                                            label = { Text("Top-up amount (PHP)") },
                                            placeholder = { Text("e.g. 1000") },
                                            prefix = { Text("₱ ", style = MonoFigureSmall) },
                                            isError = topUpPrincipalInput.isNotBlank() && !isTopUpAmountValid,
                                            supportingText = {
                                                if (topUpPrincipalInput.isNotBlank() && !isTopUpAmountValid) {
                                                    Text("Must be more than ₱0 and less than principal")
                                                } else if (effectiveTopUpCents > 0L) {
                                                    val primaryShare = principalCents - effectiveTopUpCents
                                                    Text(
                                                        "Primary ($effectiveSourceDisplayName): ${CurrencyFormatter.formatPhp(primaryShare)} · Top-up ($effectiveTopUpDisplayName): ${CurrencyFormatter.formatPhp(effectiveTopUpCents)}"
                                                    )
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("topup_amount_input"),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = ledgerColors.hairline)

                            // Money Source Native Interest (Percentage rate only)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "SOURCE NATIVE INTEREST (%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sourceTint,
                                    )
                                    if (liveSchedule != null && liveSchedule.nativeInterestCents > 0L) {
                                        Text(
                                            text = "+${CurrencyFormatter.formatPhp(liveSchedule.nativeInterestCents)}",
                                            style = MonoFigureSmall,
                                            color = sourceTint,
                                        )
                                    }
                                }
                                val nativeOrder = listOf(
                                    InterestType.ZERO_INTEREST,
                                    InterestType.FLAT_MONTHLY,
                                    InterestType.FLAT_BI_MONTHLY,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    nativeOrder.forEach { type ->
                                        val chipLabel = when (type) {
                                            InterestType.ZERO_INTEREST -> "No Native"
                                            InterestType.FLAT_MONTHLY -> "Monthly"
                                            InterestType.FLAT_BI_MONTHLY -> "Bi-Monthly"
                                            else -> type.label
                                        }
                                        FilterChip(
                                            selected = nativeInterestType == type,
                                            onClick = { nativeInterestType = type },
                                            label = { Text(chipLabel, maxLines = 1) },
                                            shape = chipShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = sourceTint.copy(alpha = 0.20f),
                                                selectedLabelColor = sourceTint,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("native_interest_type_${type.name.lowercase()}"),
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = nativeInterestType != InterestType.ZERO_INTEREST,
                                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                                ) {
                                    OutlinedTextField(
                                        value = nativeInterestRateInput,
                                        onValueChange = { nativeInterestRateInput = it },
                                        label = {
                                            Text(
                                                if (nativeInterestType == InterestType.FLAT_BI_MONTHLY) {
                                                    "Bi-monthly native rate (%)"
                                                } else {
                                                    "Monthly native rate (%)"
                                                }
                                            )
                                        },
                                        placeholder = { Text("e.g. 4.22") },
                                        supportingText = if (liveSchedule != null && liveSchedule.isSplitFunded) {
                                            {
                                                val periodUnit = when (nativeInterestType) {
                                                    InterestType.FLAT_BI_MONTHLY -> "/bi-mo"
                                                    InterestType.FLAT_MONTHLY -> "/mo"
                                                    else -> " total"
                                                }
                                                val helper = buildString {
                                                    append("On ${CurrencyFormatter.formatPhp(liveSchedule.primaryPrincipalCents)} $effectiveSourceDisplayName only")
                                                    if (blendedNativeRateBps > 0) {
                                                        append(" · Effective ${CurrencyFormatter.formatRateBps(blendedNativeRateBps)}$periodUnit on ${CurrencyFormatter.formatPhp(liveSchedule.principalCents)}")
                                                    }
                                                }
                                                Text(helper)
                                            }
                                        } else null,
                                        suffix = { Text("%", style = MonoFigureSmall) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("native_interest_rate_input"),
                                    )
                                }
                            }

                            HorizontalDivider(color = ledgerColors.hairline)

                            // My Actual Interest (Income)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "MY ACTUAL INTEREST (INCOME)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.sealedInk,
                                    )
                                    if (liveSchedule != null && liveSchedule.myInterestCents > 0L) {
                                        Text(
                                            text = "+${CurrencyFormatter.formatPhp(liveSchedule.myInterestCents)}",
                                            style = MonoFigureSmall,
                                            color = ledgerColors.sealedInk,
                                        )
                                    }
                                }

                                val myInterestOrder = listOf(
                                    InterestType.FLAT_MONTHLY,
                                    InterestType.FLAT_TOTAL,
                                    InterestType.ZERO_INTEREST,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(myInterestOrder) { type ->
                                        FilterChip(
                                            selected = interestType == type,
                                            onClick = { interestType = type },
                                            label = { Text(type.label) },
                                            shape = chipShape,
                                            colors = chipColors,
                                            modifier = Modifier.testTag("interest_type_${type.name.lowercase()}"),
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = interestType != InterestType.ZERO_INTEREST,
                                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                                ) {
                                    OutlinedTextField(
                                        value = interestRateInput,
                                        onValueChange = { interestRateInput = it },
                                        label = {
                                            Text(
                                                if (interestType == InterestType.FLAT_MONTHLY) "My monthly rate (%)"
                                                else "My total rate (%)"
                                            )
                                        },
                                        supportingText = if (isShortTerm && isShortTermRangeValid && interestType == InterestType.FLAT_MONTHLY) {
                                            { Text("Prorated for ${shortTermDays}d (÷30)") }
                                        } else null,
                                        suffix = { Text("%", style = MonoFigureSmall) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("loan_interest_rate_input"),
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Schedule & Late Fee Card
                item(key = "section_schedule_rules") {
                    SledgerCard(shape = RoundedCornerShape(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SledgerSectionLabel(
                                text = "SCHEDULE",
                                icon = Icons.Rounded.CalendarMonth,
                                iconTint = ledgerColors.activeInk,
                            )

                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item(key = "short_term") {
                                    FilterChip(
                                        selected = isShortTerm,
                                        onClick = {
                                            isShortTerm = true
                                            if (shortTermDays !in ScheduleGenerator.MIN_SHORT_TERM_DAYS..ScheduleGenerator.MAX_SHORT_TERM_DAYS) {
                                                customDueDateIso = disbursementDate.plusDays(14).toIsoString()
                                            }
                                            validationError = null
                                        },
                                        label = { Text("< 1m") },
                                        shape = chipShape,
                                        colors = chipColors,
                                        modifier = Modifier.testTag("duration_short_term"),
                                    )
                                }
                                items((1..6).toList(), key = { it }) { months ->
                                    FilterChip(
                                        selected = !isShortTerm && durationMonths == months,
                                        onClick = {
                                            isShortTerm = false
                                            durationMonths = months
                                            if (frequency == RepaymentFrequency.ONE_TIME) {
                                                frequency = RepaymentFrequency.MONTHLY
                                            }
                                            validationError = null
                                        },
                                        label = { Text("${months}m") },
                                        shape = chipShape,
                                        colors = chipColors,
                                        modifier = Modifier.testTag("duration_months_$months"),
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isShortTerm,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(
                                            onClick = { activeDatePickerTarget = CreateLoanDatePickerTarget.START },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, ledgerColors.hairline),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 56.dp)
                                                .testTag("disbursement_date_picker_button"),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "START DATE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = disbursementDate.toShortDisplayString(),
                                                    style = MonoFigureSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { activeDatePickerTarget = CreateLoanDatePickerTarget.DUE },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isShortTermRangeValid) ledgerColors.hairline else ledgerColors.overdueInk.copy(alpha = 0.7f),
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 56.dp)
                                                .testTag("custom_due_date_picker_button"),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "DUE DATE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = customDueDate.toShortDisplayString(),
                                                    style = MonoFigureSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isShortTermRangeValid) MaterialTheme.colorScheme.primary else ledgerColors.overdueInk,
                                                )
                                            }
                                        }
                                    }

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        items(listOf(7, 14, 21, 29), key = { it }) { days ->
                                            val selectedPreset = shortTermDays == days.toLong()
                                            FilterChip(
                                                selected = selectedPreset,
                                                onClick = {
                                                    customDueDateIso = disbursementDate.plusDays(days).toIsoString()
                                                    validationError = null
                                                },
                                                label = { Text("+${days}d") },
                                                shape = chipShape,
                                                colors = chipColors,
                                                modifier = Modifier.testTag("short_term_preset_${days}d"),
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isShortTermRangeValid) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                        } else {
                                            ledgerColors.overdueInk.copy(alpha = 0.14f)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = if (isShortTermRangeValid) {
                                                val unit = if (shortTermDays == 1L) "day" else "days"
                                                "${disbursementDate.toShortDisplayString()} → ${customDueDate.toShortDisplayString()} · $shortTermDays $unit · Single payment"
                                            } else {
                                                "Pick a due date 1 to 30 days after ${disbursementDate.toShortDisplayString()}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isShortTermRangeValid) MaterialTheme.colorScheme.primary else ledgerColors.overdueInk,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = !isShortTerm,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(RepaymentFrequency.MONTHLY, RepaymentFrequency.BI_MONTHLY).forEach { freq ->
                                            FilterChip(
                                                selected = frequency == freq,
                                                onClick = { frequency = freq },
                                                label = { Text(freq.label) },
                                                shape = chipShape,
                                                colors = chipColors,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("frequency_${freq.name.lowercase()}"),
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = frequency == RepaymentFrequency.BI_MONTHLY,
                                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(BiMonthlyRule.FIXED_15_END, BiMonthlyRule.DISBURSEMENT_PLUS_15).forEach { rule ->
                                                val selected = biMonthlyRule == rule
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 52.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                        )
                                                        .clickable { biMonthlyRule = rule }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                                        .testTag("bimonthly_rule_${rule.name.lowercase()}"),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(3.dp)
                                                            .height(28.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (selected) MaterialTheme.colorScheme.primary
                                                                else ledgerColors.hairline
                                                            )
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column {
                                                        Text(
                                                            text = rule.label,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (selected) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.onBackground,
                                                        )
                                                        Text(
                                                            text = rule.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Direct Calendar Date Picker (Past or Future)
                                    Surface(
                                        onClick = { activeDatePickerTarget = CreateLoanDatePickerTarget.START },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, ledgerColors.hairline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("disbursement_date_picker_button"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.EditCalendar,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Column {
                                                    Text(
                                                        text = "Disbursement Date",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = "Tap to pick past or future date",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = disbursementDate.toDisplayString(),
                                                style = MonoFigureSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Late fee (optional)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(LateFeeType.entries) { feeType ->
                                        FilterChip(
                                            selected = lateFeeType == feeType,
                                            onClick = { lateFeeType = feeType },
                                            label = { Text(feeType.label) },
                                            shape = chipShape,
                                            colors = chipColors,
                                            modifier = Modifier.testTag("late_fee_type_${feeType.name.lowercase()}"),
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = lateFeeType != LateFeeType.NONE,
                                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                                ) {
                                    OutlinedTextField(
                                        value = lateFeeInput,
                                        onValueChange = { lateFeeInput = it },
                                        label = {
                                            Text(
                                                if (lateFeeType == LateFeeType.FLAT_CENTS) "Flat fee per overdue (₱)"
                                                else "Late fee (%)"
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("late_fee_value_input"),
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Live Schedule Preview Card
                if (liveSchedule != null) {
                    item(key = "section_live_preview") {
                        SledgerCard(shape = RoundedCornerShape(20.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SledgerSectionLabel(
                                    text = "LIVE SCHEDULE PREVIEW",
                                    icon = Icons.Rounded.Schedule,
                                    iconTint = ledgerColors.sealedInk,
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, ledgerColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            Column {
                                                Text(
                                                    text = "BORROWER TOTAL",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                AnimatedPhpAmount(
                                                    amountCents = liveSchedule.totalPayableCents,
                                                    style = MonoFigureMedium,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                )
                                            }
                                            Text(
                                                text = "${liveSchedule.installmentCount}× installments",
                                                style = MonoFigureSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        HorizontalDivider(color = ledgerColors.hairline)

                                        val sourceTint = fundingSourceColor(fundingSource)
                                        val topUpTint = fundingSourceColor(topUpSource)
                                        val previewCount = liveSchedule.installmentCount.coerceAtLeast(1)
                                        val isMultiTerm = previewCount > 1 && !isShortTerm
                                        val isBiMonthly = isMultiTerm && frequency == RepaymentFrequency.BI_MONTHLY && durationMonths > 0
                                        val termSuffix = when {
                                            !isMultiTerm -> ""
                                            frequency == RepaymentFrequency.MONTHLY -> "/mo"
                                            else -> "/term"
                                        }
                                        val perTermSplit = ScheduleGenerator.splitForInstallment(
                                            principalCents = liveSchedule.principalCents,
                                            nativeInterestCents = liveSchedule.nativeInterestCents,
                                            myInterestCents = liveSchedule.myInterestCents,
                                            installmentCount = previewCount,
                                            sequenceNumber = 1,
                                            topUpPrincipalCents = liveSchedule.topUpPrincipalCents,
                                        )
                                        val perMonthSplit = if (isBiMonthly) {
                                            ScheduleGenerator.splitForInstallment(
                                                principalCents = liveSchedule.principalCents,
                                                nativeInterestCents = liveSchedule.nativeInterestCents,
                                                myInterestCents = liveSchedule.myInterestCents,
                                                installmentCount = durationMonths,
                                                sequenceNumber = 1,
                                                topUpPrincipalCents = liveSchedule.topUpPrincipalCents,
                                            )
                                        } else {
                                            null
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "DUE TO $effectiveSourceDisplayName".uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sourceTint,
                                                    maxLines = 1,
                                                )
                                                AnimatedPhpAmount(
                                                    amountCents = liveSchedule.sourcePaybackCents,
                                                    style = MonoFigureSmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                )
                                                if (isMultiTerm) {
                                                    Text(
                                                        text = buildString {
                                                            append("${CurrencyFormatter.formatPhp(perTermSplit.sourcePaybackCents)}$termSuffix")
                                                            if (perMonthSplit != null) {
                                                                append(" · ${CurrencyFormatter.formatPhp(perMonthSplit.sourcePaybackCents)}/mo")
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = sourceTint.copy(alpha = 0.85f),
                                                    )
                                                }
                                                if (liveSchedule.nativeInterestCents > 0L) {
                                                    Text(
                                                        text = if (isMultiTerm) {
                                                            "Native ${CurrencyFormatter.formatPhp(liveSchedule.nativeInterestCents)} (${CurrencyFormatter.formatPhp(perTermSplit.nativeInterestCents)}$termSuffix)"
                                                        } else {
                                                            "Incl. ${CurrencyFormatter.formatPhp(liveSchedule.nativeInterestCents)} native"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                if (blendedNativeRateBps > 0) {
                                                    val unit = if (nativeInterestType == InterestType.FLAT_BI_MONTHLY) "/bi-mo" else "/mo"
                                                    Text(
                                                        text = "Eff. ${CurrencyFormatter.formatRateBps(blendedNativeRateBps)}$unit on total",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = sourceTint.copy(alpha = 0.78f),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "MY NET INCOME",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ledgerColors.sealedInk,
                                                    maxLines = 1,
                                                )
                                                AnimatedPhpAmount(
                                                    amountCents = liveSchedule.myInterestCents,
                                                    style = MonoFigureSmall,
                                                    color = ledgerColors.sealedInk,
                                                )
                                                Text(
                                                    text = if (isMultiTerm && liveSchedule.myInterestCents > 0L) {
                                                        buildString {
                                                            append("${CurrencyFormatter.formatPhp(perTermSplit.myInterestCents)}$termSuffix")
                                                            if (perMonthSplit != null) {
                                                                append(" · ${CurrencyFormatter.formatPhp(perMonthSplit.myInterestCents)}/mo")
                                                            }
                                                        }
                                                    } else {
                                                        "My actual interest"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }

                                        if (liveSchedule.isSplitFunded) {
                                            HorizontalDivider(color = ledgerColors.hairline)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = "RECOUP · $effectiveTopUpDisplayName".uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = topUpTint,
                                                        maxLines = 1,
                                                    )
                                                    AnimatedPhpAmount(
                                                        amountCents = liveSchedule.topUpPrincipalCents,
                                                        style = MonoFigureSmall,
                                                        color = topUpTint,
                                                    )
                                                    if (isMultiTerm) {
                                                        Text(
                                                            text = buildString {
                                                                append("${CurrencyFormatter.formatPhp(perTermSplit.topUpPrincipalCents)}$termSuffix")
                                                                if (perMonthSplit != null) {
                                                                    append(" · ${CurrencyFormatter.formatPhp(perMonthSplit.topUpPrincipalCents)}/mo")
                                                                }
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = topUpTint.copy(alpha = 0.85f),
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = "TOTAL BACK TO ME",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ledgerColors.sealedInk,
                                                        maxLines = 1,
                                                    )
                                                    AnimatedPhpAmount(
                                                        amountCents = liveSchedule.totalReturnToMeCents,
                                                        style = MonoFigureSmall,
                                                        color = ledgerColors.sealedInk,
                                                    )
                                                    if (isMultiTerm) {
                                                        Text(
                                                            text = buildString {
                                                                append("${CurrencyFormatter.formatPhp(perTermSplit.totalReturnToMeCents)}$termSuffix")
                                                                if (perMonthSplit != null) {
                                                                    append(" · ${CurrencyFormatter.formatPhp(perMonthSplit.totalReturnToMeCents)}/mo")
                                                                }
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ledgerColors.sealedInk.copy(alpha = 0.85f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val sourceTintPreview = fundingSourceColor(fundingSource)
                                val topUpTintPreview = fundingSourceColor(topUpSource)
                                liveSchedule.installments.forEachIndexed { idx, draft ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = ledgerColors.hairline)
                                    }
                                    val draftSplit = ScheduleGenerator.splitForInstallment(
                                        principalCents = liveSchedule.principalCents,
                                        nativeInterestCents = liveSchedule.nativeInterestCents,
                                        myInterestCents = liveSchedule.myInterestCents,
                                        installmentCount = liveSchedule.installmentCount,
                                        sequenceNumber = draft.sequenceNumber,
                                        topUpPrincipalCents = liveSchedule.topUpPrincipalCents,
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${draft.sequenceNumber.toString().padStart(2, '0')}  ${draft.dueDate.toDisplayString()}",
                                                style = MonoFigureSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = CurrencyFormatter.formatPhp(draft.expectedAmountCents),
                                                style = MonoFigureSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        if (draftSplit.nativeInterestCents > 0L || draftSplit.myInterestCents > 0L || draftSplit.isSplitFunded) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                if (draftSplit.nativeInterestCents > 0L) {
                                                    Text(
                                                        text = "Nat ${CurrencyFormatter.formatPhp(draftSplit.nativeInterestCents)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = sourceTintPreview.copy(alpha = 0.9f),
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Prin ${CurrencyFormatter.formatPhp(draftSplit.primaryPrincipalCents)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                                    )
                                                }
                                                if (draftSplit.isSplitFunded) {
                                                    Text(
                                                        text = "Recoup ${CurrencyFormatter.formatPhp(draftSplit.topUpPrincipalCents)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = topUpTintPreview,
                                                    )
                                                }
                                                if (draftSplit.myInterestCents > 0L) {
                                                    Text(
                                                        text = "Net +${CurrencyFormatter.formatPhp(draftSplit.myInterestCents)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ledgerColors.sealedInk,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = ledgerColors.activeInk,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "7-day alerts scheduled for all ${liveSchedule.installmentCount} due dates",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.activeInk,
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Submit Action
                item(key = "submit_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!validationError.isNullOrBlank()) {
                            Text(
                                text = validationError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = ledgerColors.overdueInk,
                            )
                        }
                        Button(
                            onClick = {
                                val chosenBorrower = if (!useNewBorrower) {
                                    activeBorrowers.firstOrNull { it.id == selectedBorrowerId }
                                } else {
                                    null
                                }
                                when {
                                    useNewBorrower && newBorrowerName.trim().isEmpty() ->
                                        validationError = "Enter the borrower's name."
                                    !useNewBorrower && chosenBorrower == null ->
                                        validationError = "Select or add a borrower."
                                    fundingSource == FundingSource.OTHERS && customSourceInput.trim().isEmpty() ->
                                        validationError = "Specify the funding source (max 20 characters)."
                                    enableSplitFunding && topUpSource == FundingSource.OTHERS && topUpCustomSourceInput.trim().isEmpty() ->
                                        validationError = "Specify the top-up funding source (max 20 characters)."
                                    principalCents <= 0L ->
                                        validationError = "Enter a valid principal amount."
                                    enableSplitFunding && !isTopUpAmountValid ->
                                        validationError = "Top-up amount must be greater than ₱0 and less than total principal."
                                    isShortTerm && !isShortTermRangeValid ->
                                        validationError = "Due date must be 1 to 30 days after the start date."
                                    else -> {
                                        validationError = null
                                        onSubmitLoan(
                                            chosenBorrower,
                                            newBorrowerName,
                                            newBorrowerPhone,
                                            newBorrowerNotes,
                                            principalCents,
                                            interestType,
                                            interestRateBps,
                                            if (isShortTerm) 0 else durationMonths,
                                            if (isShortTerm) RepaymentFrequency.ONE_TIME else frequency,
                                            if (!isShortTerm && frequency == RepaymentFrequency.BI_MONTHLY) biMonthlyRule else BiMonthlyRule.NONE,
                                            disbursementDate,
                                            lateFeeType,
                                            lateFeeValue,
                                            fundingSource,
                                            customSourceInput.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH),
                                            nativeInterestType,
                                            nativeInterestRateBps,
                                            if (isShortTerm) customDueDate else null,
                                            if (enableSplitFunding) topUpSource else null,
                                            if (enableSplitFunding) topUpCustomSourceInput.trim().take(FundingSource.MAX_CUSTOM_LABEL_LENGTH) else "",
                                            if (enableSplitFunding) effectiveTopUpCents else 0L,
                                        )
                                    }
                                }
                            },
                            enabled = !isBusy && liveSchedule != null && (!enableSplitFunding || isTopUpAmountValid),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("create_loan_submit_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text("Create Loan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    val pickerTarget = activeDatePickerTarget
    if (pickerTarget != null) {
        val initialMillis = if (pickerTarget == CreateLoanDatePickerTarget.START) {
            disbursementDate.toUtcMillis()
        } else {
            customDueDate.toUtcMillis()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
        )
        DatePickerDialog(
            onDismissRequest = { activeDatePickerTarget = null },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            if (pickerTarget == CreateLoanDatePickerTarget.START) {
                                val today = LedgerDate.today()
                                disbursementDateIso = today.toIsoString()
                                if (isShortTerm) {
                                    val span = today.daysUntil(customDueDate)
                                    if (span !in ScheduleGenerator.MIN_SHORT_TERM_DAYS..ScheduleGenerator.MAX_SHORT_TERM_DAYS) {
                                        customDueDateIso = today.plusDays(14).toIsoString()
                                    }
                                }
                            } else {
                                customDueDateIso = disbursementDate.plusDays(14).toIsoString()
                            }
                            validationError = null
                            activeDatePickerTarget = null
                        },
                        modifier = Modifier.testTag("date_picker_today_button"),
                    ) {
                        Text(if (pickerTarget == CreateLoanDatePickerTarget.START) "Today" else "+14d")
                    }
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                val picked = LedgerDate.fromUtcMillis(millis)
                                if (pickerTarget == CreateLoanDatePickerTarget.START) {
                                    disbursementDateIso = picked.toIsoString()
                                    if (isShortTerm) {
                                        val span = picked.daysUntil(customDueDate)
                                        if (span !in ScheduleGenerator.MIN_SHORT_TERM_DAYS..ScheduleGenerator.MAX_SHORT_TERM_DAYS) {
                                            customDueDateIso = picked.plusDays(14).toIsoString()
                                        }
                                    }
                                } else {
                                    customDueDateIso = picked.toIsoString()
                                }
                                validationError = null
                            }
                            activeDatePickerTarget = null
                        },
                        modifier = Modifier.testTag("date_picker_confirm_button"),
                    ) {
                        Text("Select")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePickerTarget = null }) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
