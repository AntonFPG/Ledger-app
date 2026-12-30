package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Borrower
import com.example.data.Loan
import com.example.domain.CurrencyFormatter
import com.example.ui.components.SledgerCard
import com.example.ui.components.SledgerEmptyStateCard
import com.example.ui.components.SledgerScreenHeader
import com.example.ui.components.SledgerTonalIconButton
import com.example.ui.components.StaggeredReveal
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall

@Composable
fun BorrowersScreen(
    borrowers: List<Borrower>,
    loans: List<Loan>,
    isBusy: Boolean,
    onSaveBorrower: (existingId: String?, name: String, phone: String, notes: String, archived: Boolean) -> Unit,
    onDeleteBorrower: (borrowerId: String) -> Unit,
    onOpenLoan: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingBorrower by remember { mutableStateOf<Borrower?>(null) }
    var deletingBorrower by remember { mutableStateOf<Borrower?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val activeBorrowersCount = remember(borrowers) { borrowers.count { !it.archived } }
    val visibleBorrowers = remember(borrowers, searchQuery) {
        val q = searchQuery.trim()
        borrowers.filter { b ->
            !b.archived && (
                q.isEmpty() ||
                    b.fullName.contains(q, ignoreCase = true) ||
                    b.phoneNumber.contains(q, ignoreCase = true)
                )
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
            item(key = "borrowers_header") {
                SledgerScreenHeader(
                    title = "Borrowers",
                    subtitle = when (activeBorrowersCount) {
                        0 -> "Directory of contacts"
                        1 -> "1 contact"
                        else -> "$activeBorrowersCount contacts"
                    },
                    actions = {
                        SledgerTonalIconButton(
                            icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchVisible) "Close search" else "Search borrowers",
                            active = searchVisible,
                            onClick = {
                                searchVisible = !searchVisible
                                if (!searchVisible) searchQuery = ""
                            },
                            modifier = Modifier.testTag("borrowers_toggle_search"),
                        )
                        SledgerTonalIconButton(
                            icon = Icons.Rounded.PersonAdd,
                            contentDescription = "Add borrower",
                            active = true,
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("add_borrower_button"),
                        )
                    },
                )
            }

            item(key = "borrowers_search") {
                AnimatedVisibility(
                    visible = searchVisible,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name or phone") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("borrowers_search_input"),
                    )
                }
            }

            if (visibleBorrowers.isEmpty()) {
                item(key = "borrowers_empty") {
                    SledgerEmptyStateCard(
                        icon = Icons.Rounded.People,
                        title = if (activeBorrowersCount == 0) "No borrowers yet" else "No matching borrowers",
                        subtitle = if (activeBorrowersCount == 0) {
                            "Add a borrower here or create one automatically while issuing a loan."
                        } else {
                            "Try searching by a different name or phone number."
                        },
                        actionLabel = if (activeBorrowersCount == 0) "Add Borrower" else null,
                        actionIcon = if (activeBorrowersCount == 0) Icons.Rounded.PersonAdd else null,
                        onAction = if (activeBorrowersCount == 0) { { showAddDialog = true } } else null,
                    )
                }
            } else {
                itemsIndexed(visibleBorrowers, key = { _, borrower -> borrower.id }) { index, borrower ->
                    val borrowerLoans = remember(loans, borrower.id) {
                        loans.filter { it.borrowerId == borrower.id }
                    }
                    val outstanding = borrowerLoans.filter { !it.locked }.sumOf { it.remainingBalanceCents }
                    val activeCount = borrowerLoans.count { !it.locked }
                    val latestLoan = borrowerLoans.firstOrNull()
                    val initials = remember(borrower.fullName) {
                        borrower.fullName.trim()
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercase() }
                            .ifEmpty { "?" }
                    }
                    val accentTint = if (activeCount > 0) ledgerColors.activeInk else ledgerColors.sealedInk

                    StaggeredReveal(
                        index = index.coerceAtMost(6),
                        modifier = Modifier.animateItem(),
                    ) {
                        SledgerCard(
                            onClick = if (latestLoan != null) { { onOpenLoan(latestLoan.id) } } else null,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            modifier = Modifier.testTag("borrower_card_${borrower.id}"),
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accentTint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentTint,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = borrower.fullName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildString {
                                        if (borrower.phoneNumber.isNotBlank()) {
                                            append(borrower.phoneNumber)
                                            append(" · ")
                                        }
                                        append("$activeCount open")
                                        if (borrowerLoans.size > activeCount) {
                                            append(" · ${borrowerLoans.size} total")
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        style = MonoFigureSmall,
                                        color = accentTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = CurrencyFormatter.formatPhp(outstanding),
                                    style = MonoFigureMedium,
                                    color = if (outstanding > 0L) MaterialTheme.colorScheme.onBackground
                                    else ledgerColors.sealedInk,
                                )
                                IconButton(
                                    onClick = { editingBorrower = borrower },
                                    modifier = Modifier.testTag("edit_borrower_${borrower.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit ${borrower.fullName}",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { deletingBorrower = borrower },
                                    modifier = Modifier.testTag("delete_borrower_${borrower.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${borrower.fullName}",
                                        modifier = Modifier.size(18.dp),
                                        tint = ledgerColors.overdueInk,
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

    if (showAddDialog) {
        BorrowerEditorDialog(
            initial = null,
            isBusy = isBusy,
            onDismiss = { showAddDialog = false },
            onSave = { name, phone, notes, archived ->
                onSaveBorrower(null, name, phone, notes, archived)
                showAddDialog = false
            },
            onRequestDelete = null,
        )
    }

    val editTarget = editingBorrower
    if (editTarget != null) {
        BorrowerEditorDialog(
            initial = editTarget,
            isBusy = isBusy,
            onDismiss = { editingBorrower = null },
            onSave = { name, phone, notes, archived ->
                onSaveBorrower(editTarget.id, name, phone, notes, archived)
                editingBorrower = null
            },
            onRequestDelete = {
                editingBorrower = null
                deletingBorrower = editTarget
            },
        )
    }

    val deleteTarget = deletingBorrower
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) deletingBorrower = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            title = {
                Text(
                    text = "Delete Borrower?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            },
            text = {
                Text(
                    text = "Remove ${deleteTarget.fullName} from your borrowers directory? All existing loans and payment history will be kept intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBorrower(deleteTarget.id)
                        deletingBorrower = null
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ledgerColors.overdueInk,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.testTag("confirm_delete_borrower_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingBorrower = null },
                    enabled = !isBusy,
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun BorrowerEditorDialog(
    initial: Borrower?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, notes: String, archived: Boolean) -> Unit,
    onRequestDelete: (() -> Unit)?,
) {
    val ledgerColors = LocalLedgerColors.current
    var name by remember { mutableStateOf(initial?.fullName ?: "") }
    var phone by remember { mutableStateOf(initial?.phoneNumber ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedTextColor = MaterialTheme.colorScheme.onBackground,
        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
    )

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to ledgerColors.rimHighlight,
                        0.38f to ledgerColors.hairline,
                        1.0f to ledgerColors.rimShadow,
                    ),
                ),
            ),
            tonalElevation = 0.dp,
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to ledgerColors.surfaceTopSheen,
                                0.40f to Color.Transparent,
                                1.0f to ledgerColors.surfaceBottomShade,
                            ),
                        ),
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (initial == null) Icons.Rounded.PersonAdd else Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = if (initial == null) "Add Borrower" else "Edit Borrower",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (initial == null) "Save contact details to your ledger" else "Update borrower information",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = ledgerColors.hairline)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; errorText = null },
                        label = { Text("Full name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_borrower_name"),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_borrower_phone"),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_borrower_notes"),
                    )
                    if (!errorText.isNullOrBlank()) {
                        Text(
                            text = errorText ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = ledgerColors.overdueInk,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onRequestDelete != null) {
                        TextButton(
                            onClick = onRequestDelete,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("dialog_borrower_delete_button"),
                        ) {
                            Text("Delete", color = ledgerColors.overdueInk)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isBusy,
                        ) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (name.trim().isEmpty()) {
                                    errorText = "Name is required."
                                } else {
                                    onSave(name, phone, notes, initial?.archived ?: false)
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dialog_borrower_save_button"),
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}
