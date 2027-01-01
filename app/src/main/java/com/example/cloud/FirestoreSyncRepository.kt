package com.example.cloud

import android.content.Context
import com.example.R
import com.example.data.AuditActionType
import com.example.data.AuditLog
import com.example.data.Borrower
import com.example.data.FundingSource
import com.example.data.Installment
import com.example.data.InstallmentStatus
import com.example.data.LedgerBackupCodec
import com.example.data.LedgerBackupSnapshot
import com.example.data.Loan
import com.example.data.LoanStatus
import com.example.data.PaymentReceipt
import com.example.domain.BiMonthlyRule
import com.example.domain.InterestType
import com.example.domain.LateFeeType
import com.example.domain.RepaymentFrequency
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

private sealed interface BatchOp {
    data class Create(val col: CollectionReference, val id: String, val data: Map<String, Any?>) : BatchOp
    data class Update(val col: CollectionReference, val id: String, val data: Map<String, Any>) : BatchOp
    data class Delete(val col: CollectionReference, val id: String) : BatchOp
}

class FirestoreSyncRepository(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google to use cloud backup.")

    private fun userRootPath(uid: String) = "users/$uid"
    private fun metaCollection(uid: String) = db.collection("users").document(uid).collection("meta")
    private fun borrowersCollection(uid: String) = db.collection("users").document(uid).collection("borrowers")
    private fun loansCollection(uid: String) = db.collection("users").document(uid).collection("loans")
    private fun installmentsCollection(uid: String) = db.collection("users").document(uid).collection("installments")
    private fun auditLogsCollection(uid: String) = db.collection("users").document(uid).collection("auditLogs")
    private fun receiptsCollection(uid: String) = db.collection("users").document(uid).collection("receipts")

    suspend fun uploadBackupSnapshot(snapshot: LedgerBackupSnapshot): Result<CloudBackupMeta> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val nowMillis = System.currentTimeMillis()
        val meta = CloudBackupMeta(
            schemaVersion = LedgerBackupCodec.SCHEMA_VERSION,
            borrowerCount = snapshot.borrowers.size,
            loanCount = snapshot.loans.size,
            installmentCount = snapshot.installments.size,
            auditLogCount = snapshot.auditLogs.size,
            receiptCount = snapshot.receipts.size,
            currencyCode = "PHP",
            lastBackupAtMillis = nowMillis,
        )

        val rootPath = userRootPath(uid)
        return try {
            val ops = mutableListOf<BatchOp>()

            // Borrowers
            val borrowersCol = borrowersCollection(uid)
            val existingBorrowerIds = fetchExistingIds(borrowersCol, "$rootPath/borrowers")
            val localBorrowerIds = snapshot.borrowers.map { sanitizeDocId(it.id) }.toSet()
            snapshot.borrowers.forEach { b ->
                val id = sanitizeDocId(b.id)
                val base = b.toFirestoreBaseMap()
                if (id in existingBorrowerIds) {
                    ops.add(BatchOp.Update(borrowersCol, id, base.toUpdateMap()))
                } else {
                    ops.add(BatchOp.Create(borrowersCol, id, base.toCreateMap()))
                }
            }
            existingBorrowerIds.filterNot { it in localBorrowerIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(borrowersCol, staleId))
            }

            // Loans (includes optional 2-source split funding fields)
            val loansCol = loansCollection(uid)
            val existingLoanIds = fetchExistingIds(loansCol, "$rootPath/loans")
            val localLoanIds = snapshot.loans.map { sanitizeDocId(it.id) }.toSet()
            snapshot.loans.forEach { l ->
                val id = sanitizeDocId(l.id)
                val base = l.toFirestoreBaseMap()
                if (id in existingLoanIds) {
                    ops.add(BatchOp.Update(loansCol, id, base.toUpdateMap()))
                } else {
                    ops.add(BatchOp.Create(loansCol, id, base.toCreateMap()))
                }
            }
            existingLoanIds.filterNot { it in localLoanIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(loansCol, staleId))
            }

            // Installments
            val instCol = installmentsCollection(uid)
            val existingInstIds = fetchExistingIds(instCol, "$rootPath/installments")
            val localInstIds = snapshot.installments.map { sanitizeDocId(it.id) }.toSet()
            snapshot.installments.forEach { i ->
                val id = sanitizeDocId(i.id)
                val base = i.toFirestoreBaseMap()
                if (id in existingInstIds) {
                    ops.add(BatchOp.Update(instCol, id, base.toUpdateMap()))
                } else {
                    ops.add(BatchOp.Create(instCol, id, base.toCreateMap()))
                }
            }
            existingInstIds.filterNot { it in localInstIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(instCol, staleId))
            }

            // Audit Logs
            val logsCol = auditLogsCollection(uid)
            val existingLogIds = fetchExistingIds(logsCol, "$rootPath/auditLogs")
            val localLogIds = snapshot.auditLogs.map { sanitizeDocId(it.id) }.toSet()
            snapshot.auditLogs.forEach { a ->
                val id = sanitizeDocId(a.id)
                val base = a.toFirestoreBaseMap()
                if (id in existingLogIds) {
                    ops.add(BatchOp.Update(logsCol, id, base.toUpdateMap()))
                } else {
                    ops.add(BatchOp.Create(logsCol, id, base.toCreateMap()))
                }
            }
            existingLogIds.filterNot { it in localLogIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(logsCol, staleId))
            }

            // Receipts metadata (proof photos remain strictly local on device)
            val receiptsCol = receiptsCollection(uid)
            val existingReceiptIds = fetchExistingIds(receiptsCol, "$rootPath/receipts")
            val localReceiptIds = snapshot.receipts.map { sanitizeDocId(it.id) }.toSet()
            snapshot.receipts.forEach { r ->
                val id = sanitizeDocId(r.id)
                val base = r.toFirestoreBaseMap()
                if (id in existingReceiptIds) {
                    ops.add(BatchOp.Update(receiptsCol, id, base.toUpdateMap()))
                } else {
                    ops.add(BatchOp.Create(receiptsCol, id, base.toCreateMap()))
                }
            }
            existingReceiptIds.filterNot { it in localReceiptIds }.forEach { staleId ->
                ops.add(BatchOp.Delete(receiptsCol, staleId))
            }

            // Meta summary written last so cloud backup timestamp only updates on full success
            val metaCol = metaCollection(uid)
            val existingMeta = try {
                metaCol.document(META_DOC_ID).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw handleFirestoreError(e, OperationType.GET, "$rootPath/meta/$META_DOC_ID")
            }
            val metaBase = meta.toFirestoreBaseMap()
            if (existingMeta.exists()) {
                ops.add(BatchOp.Update(metaCol, META_DOC_ID, metaBase.toUpdateMap()))
            } else {
                ops.add(BatchOp.Create(metaCol, META_DOC_ID, metaBase.toCreateMap()))
            }

            // Commit in safe chunks well under Firestore's 500-op batch ceiling
            ops.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op ->
                    when (op) {
                        is BatchOp.Create -> batch.set(op.col.document(op.id), op.data)
                        is BatchOp.Update -> batch.set(op.col.document(op.id), op.data, SetOptions.merge())
                        is BatchOp.Delete -> batch.delete(op.col.document(op.id))
                    }
                }
                batch.commit().await()
            }

            Result.success(meta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, rootPath))
        }
    }

    suspend fun fetchCloudMeta(): Result<CloudBackupMeta?> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "${userRootPath(uid)}/meta/$META_DOC_ID"
        return try {
            val doc = metaCollection(uid).document(META_DOC_ID).get().await()
            if (!doc.exists()) {
                Result.success(null)
            } else {
                Result.success(doc.toCloudBackupMeta())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.GET, path))
        }
    }

    suspend fun downloadBackupSnapshot(): Result<Pair<CloudBackupMeta, LedgerBackupSnapshot>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val rootPath = userRootPath(uid)
        return try {
            val metaDoc = metaCollection(uid).document(META_DOC_ID).get().await()
            if (!metaDoc.exists()) {
                return Result.failure(IllegalStateException("No cloud backup found for this Google account yet."))
            }
            val meta = metaDoc.toCloudBackupMeta()
            val borrowers = borrowersCollection(uid).get().await().documents.map { it.toBorrower() }
            val loans = loansCollection(uid).get().await().documents.map { it.toLoan() }
            val installments = installmentsCollection(uid).get().await().documents.map { it.toInstallment() }
            val auditLogs = auditLogsCollection(uid).get().await().documents.map { it.toAuditLog() }
            val receipts = receiptsCollection(uid).get().await().documents.map { it.toPaymentReceipt() }

            val snapshot = LedgerBackupSnapshot(
                schemaVersion = meta.schemaVersion.coerceIn(1, LedgerBackupCodec.SCHEMA_VERSION),
                exportedAtMillis = meta.lastBackupAtMillis,
                borrowers = borrowers,
                loans = loans,
                installments = installments,
                auditLogs = auditLogs,
                receipts = receipts,
            )
            Result.success(meta to snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.LIST, rootPath))
        }
    }

    private suspend fun fetchExistingIds(col: CollectionReference, path: String): Set<String> {
        return try {
            col.get().await().documents.map { it.id }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw handleFirestoreError(e, OperationType.LIST, path)
        }
    }

    private fun Map<String, Any?>.toCreateMap(): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        forEach { (k, v) ->
            if (v != null) out[k] = v
        }
        out["createdAt"] = FieldValue.serverTimestamp()
        out["updatedAt"] = FieldValue.serverTimestamp()
        return out
    }

    private fun Map<String, Any?>.toUpdateMap(): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        forEach { (k, v) ->
            // Explicitly delete cleared optional fields while keeping createdAt immutable
            out[k] = v ?: FieldValue.delete()
        }
        out["updatedAt"] = FieldValue.serverTimestamp()
        return out
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        require(cleaned.isNotEmpty()) { "Invalid record ID for cloud sync." }
        return cleaned
    }

    private fun CloudBackupMeta.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to schemaVersion,
        "borrowerCount" to borrowerCount,
        "loanCount" to loanCount,
        "installmentCount" to installmentCount,
        "auditLogCount" to auditLogCount,
        "receiptCount" to receiptCount,
        "currencyCode" to currencyCode.take(10),
        "lastBackupAtMillis" to lastBackupAtMillis.coerceAtLeast(0L),
    )

    private fun Borrower.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "fullName" to fullName.ifBlank { "Unnamed" }.take(120),
        "phoneNumber" to phoneNumber.take(40),
        "notes" to notes.take(1000),
        "archived" to archived,
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
        "updatedAtMillis" to updatedAtMillis.coerceAtLeast(0L),
    )

    private fun Loan.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "borrowerId" to borrowerId.ifBlank { "unknown" }.take(128),
        "borrowerName" to borrowerName.ifBlank { "Unnamed" }.take(120),
        "principalCents" to principalCents.coerceAtLeast(1L),
        "interestType" to interestType.ifBlank { InterestType.FLAT_MONTHLY.name }.take(40),
        "interestRateBps" to interestRateBps.coerceAtLeast(0),
        "durationMonths" to durationMonths.coerceIn(0, 120),
        "frequency" to frequency.ifBlank { RepaymentFrequency.MONTHLY.name }.take(40),
        "biMonthlyRule" to biMonthlyRule.ifBlank { BiMonthlyRule.NONE.name }.take(40),
        "disbursementDateIso" to disbursementDateIso.ifBlank { "1970-01-01" }.take(20),
        "lateFeeType" to lateFeeType.ifBlank { LateFeeType.NONE.name }.take(40),
        "lateFeeValue" to lateFeeValue.coerceAtLeast(0L),
        "totalInterestCents" to totalInterestCents.coerceAtLeast(0L),
        "totalPayableCents" to totalPayableCents.coerceAtLeast(0L),
        "totalLateFeesCents" to totalLateFeesCents.coerceAtLeast(0L),
        "totalPaidCents" to totalPaidCents.coerceAtLeast(0L),
        "remainingBalanceCents" to remainingBalanceCents.coerceAtLeast(0L),
        "installmentCount" to installmentCount.coerceIn(1, 500),
        "paidInstallmentCount" to paidInstallmentCount.coerceIn(0, 500),
        "nextDueDateIso" to nextDueDateIso?.takeIf { it.isNotBlank() }?.take(20),
        "nextDueAmountCents" to nextDueAmountCents?.coerceAtLeast(0L),
        "status" to status.ifBlank { LoanStatus.ACTIVE.name }.take(40),
        "locked" to locked,
        "verdictType" to verdictType?.takeIf { it.isNotBlank() }?.take(40),
        "finalSettlementCents" to finalSettlementCents?.coerceAtLeast(0L),
        "signatureHash" to signatureHash?.take(200),
        "verifiedAtMillis" to verifiedAtMillis?.coerceAtLeast(0L),
        "verdictNote" to verdictNote?.take(1000),
        "fundingSource" to fundingSource.ifBlank { FundingSource.MY_WALLET.name }.take(40),
        "fundingSourceCustom" to fundingSourceCustom?.take(40),
        "nativeInterestType" to nativeInterestType.ifBlank { InterestType.ZERO_INTEREST.name }.take(40),
        "nativeInterestRateBps" to nativeInterestRateBps.coerceAtLeast(0),
        "nativeInterestCents" to nativeInterestCents.coerceAtLeast(0L),
        "myInterestCents" to effectiveMyInterestCents.coerceAtLeast(0L),
        "topUpSource" to topUpSource?.takeIf { it.isNotBlank() }?.take(40),
        "topUpSourceCustom" to topUpSourceCustom?.takeIf { it.isNotBlank() }?.take(40),
        "topUpPrincipalCents" to topUpPrincipalCents.coerceIn(0L, (principalCents - 1L).coerceAtLeast(0L)),
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
        "updatedAtMillis" to updatedAtMillis.coerceAtLeast(0L),
    )

    private fun Installment.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "loanId" to loanId.ifBlank { "unknown" }.take(128),
        "sequenceNumber" to sequenceNumber.coerceIn(1, 500),
        "dueDateIso" to dueDateIso.ifBlank { "1970-01-01" }.take(20),
        "expectedAmountCents" to expectedAmountCents.coerceAtLeast(0L),
        "lateFeeCents" to lateFeeCents.coerceAtLeast(0L),
        "paidAmountCents" to paidAmountCents.coerceAtLeast(0L),
        "status" to status.ifBlank { InstallmentStatus.PENDING.name }.take(40),
        "paidAtMillis" to paidAtMillis?.coerceAtLeast(0L),
        "lastPaymentNote" to lastPaymentNote?.take(1000),
        "locked" to locked,
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
        "updatedAtMillis" to updatedAtMillis.coerceAtLeast(0L),
    )

    private fun AuditLog.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "loanId" to loanId?.take(128),
        "borrowerName" to borrowerName?.take(120),
        "installmentSequence" to installmentSequence?.coerceAtLeast(0),
        "actionType" to actionType.ifBlank { AuditActionType.LOAN_CREATED.name }.take(60),
        "amountCents" to amountCents,
        "summary" to summary.take(1000),
        "signatureHash" to signatureHash?.take(200),
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
    )

    private fun PaymentReceipt.toFirestoreBaseMap(): Map<String, Any?> = linkedMapOf(
        "receiptNumber" to receiptNumber.ifBlank { id.ifBlank { "SLG-RECEIPT" } }.take(60),
        "loanId" to loanId.ifBlank { "unknown" }.take(128),
        "borrowerName" to borrowerName.ifBlank { "Unnamed" }.take(120),
        "borrowerPhone" to borrowerPhone.take(40),
        "fundingSource" to fundingSource.ifBlank { FundingSource.MY_WALLET.name }.take(40),
        "fundingSourceLabel" to fundingSourceLabel.ifBlank { "My Wallet" }.take(60),
        "paymentMode" to paymentMode.ifBlank { "PAYMENT" }.take(40),
        "amountPaidCents" to amountPaidCents.coerceAtLeast(0L),
        "remainingBalanceAfterCents" to remainingBalanceAfterCents.coerceAtLeast(0L),
        "totalDueWithFeesCents" to totalDueWithFeesCents.coerceAtLeast(0L),
        "totalPaidAfterCents" to totalPaidAfterCents.coerceAtLeast(0L),
        "principalCents" to principalCents.coerceAtLeast(0L),
        "sourcePaybackCents" to sourcePaybackCents.coerceAtLeast(0L),
        "myInterestCents" to myInterestCents.coerceAtLeast(0L),
        "lateFeeSnapshotCents" to lateFeeSnapshotCents.coerceAtLeast(0L),
        "coveredInstallmentsSummary" to coveredInstallmentsSummary.take(500),
        "paidInstallmentsAfter" to paidInstallmentsAfter.coerceAtLeast(0),
        "totalInstallments" to totalInstallments.coerceAtLeast(1),
        "note" to note.take(1000),
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
    )

    private fun DocumentSnapshot.toCloudBackupMeta(): CloudBackupMeta = CloudBackupMeta(
        schemaVersion = (getLong("schemaVersion") ?: LedgerBackupCodec.SCHEMA_VERSION.toLong()).toInt(),
        borrowerCount = (getLong("borrowerCount") ?: 0L).toInt(),
        loanCount = (getLong("loanCount") ?: 0L).toInt(),
        installmentCount = (getLong("installmentCount") ?: 0L).toInt(),
        auditLogCount = (getLong("auditLogCount") ?: 0L).toInt(),
        receiptCount = (getLong("receiptCount") ?: 0L).toInt(),
        currencyCode = getString("currencyCode") ?: "PHP",
        lastBackupAtMillis = getLong("lastBackupAtMillis") ?: 0L,
    )

    private fun DocumentSnapshot.toBorrower(): Borrower = Borrower(
        id = id,
        fullName = getString("fullName") ?: "Unnamed",
        phoneNumber = getString("phoneNumber") ?: "",
        notes = getString("notes") ?: "",
        archived = getBoolean("archived") ?: false,
        createdAtMillis = getLong("createdAtMillis") ?: System.currentTimeMillis(),
        updatedAtMillis = getLong("updatedAtMillis") ?: System.currentTimeMillis(),
    )

    private fun DocumentSnapshot.toLoan(): Loan = Loan(
        id = id,
        borrowerId = getString("borrowerId") ?: "",
        borrowerName = getString("borrowerName") ?: "Unnamed",
        principalCents = getLong("principalCents") ?: 0L,
        interestType = getString("interestType") ?: "FLAT_MONTHLY",
        interestRateBps = (getLong("interestRateBps") ?: 0L).toInt(),
        durationMonths = (getLong("durationMonths") ?: 1L).toInt(),
        frequency = getString("frequency") ?: "MONTHLY",
        biMonthlyRule = getString("biMonthlyRule") ?: "NONE",
        disbursementDateIso = getString("disbursementDateIso") ?: "",
        lateFeeType = getString("lateFeeType") ?: "NONE",
        lateFeeValue = getLong("lateFeeValue") ?: 0L,
        totalInterestCents = getLong("totalInterestCents") ?: 0L,
        totalPayableCents = getLong("totalPayableCents") ?: 0L,
        totalLateFeesCents = getLong("totalLateFeesCents") ?: 0L,
        totalPaidCents = getLong("totalPaidCents") ?: 0L,
        remainingBalanceCents = getLong("remainingBalanceCents") ?: 0L,
        installmentCount = (getLong("installmentCount") ?: 1L).toInt(),
        paidInstallmentCount = (getLong("paidInstallmentCount") ?: 0L).toInt(),
        nextDueDateIso = getString("nextDueDateIso"),
        nextDueAmountCents = getLong("nextDueAmountCents"),
        status = getString("status") ?: "ACTIVE",
        locked = getBoolean("locked") ?: false,
        verdictType = getString("verdictType"),
        finalSettlementCents = getLong("finalSettlementCents"),
        signatureHash = getString("signatureHash"),
        verifiedAtMillis = getLong("verifiedAtMillis"),
        verdictNote = getString("verdictNote"),
        fundingSource = getString("fundingSource") ?: FundingSource.MY_WALLET.name,
        fundingSourceCustom = getString("fundingSourceCustom"),
        nativeInterestType = getString("nativeInterestType") ?: "ZERO_INTEREST",
        nativeInterestRateBps = (getLong("nativeInterestRateBps") ?: 0L).toInt(),
        nativeInterestCents = getLong("nativeInterestCents") ?: 0L,
        myInterestCents = getLong("myInterestCents") ?: 0L,
        topUpSource = getString("topUpSource"),
        topUpSourceCustom = getString("topUpSourceCustom"),
        topUpPrincipalCents = getLong("topUpPrincipalCents") ?: 0L,
        createdAtMillis = getLong("createdAtMillis") ?: System.currentTimeMillis(),
        updatedAtMillis = getLong("updatedAtMillis") ?: System.currentTimeMillis(),
    )

    private fun DocumentSnapshot.toInstallment(): Installment = Installment(
        id = id,
        loanId = getString("loanId") ?: "",
        sequenceNumber = (getLong("sequenceNumber") ?: 1L).toInt(),
        dueDateIso = getString("dueDateIso") ?: "",
        expectedAmountCents = getLong("expectedAmountCents") ?: 0L,
        lateFeeCents = getLong("lateFeeCents") ?: 0L,
        paidAmountCents = getLong("paidAmountCents") ?: 0L,
        status = getString("status") ?: "PENDING",
        paidAtMillis = getLong("paidAtMillis"),
        lastPaymentNote = getString("lastPaymentNote"),
        locked = getBoolean("locked") ?: false,
        createdAtMillis = getLong("createdAtMillis") ?: System.currentTimeMillis(),
        updatedAtMillis = getLong("updatedAtMillis") ?: System.currentTimeMillis(),
    )

    private fun DocumentSnapshot.toAuditLog(): AuditLog = AuditLog(
        id = id,
        loanId = getString("loanId"),
        borrowerName = getString("borrowerName"),
        installmentSequence = getLong("installmentSequence")?.toInt(),
        actionType = getString("actionType") ?: "LOAN_CREATED",
        amountCents = getLong("amountCents") ?: 0L,
        summary = getString("summary") ?: "",
        signatureHash = getString("signatureHash"),
        createdAtMillis = getLong("createdAtMillis") ?: System.currentTimeMillis(),
    )

    private fun DocumentSnapshot.toPaymentReceipt(): PaymentReceipt = PaymentReceipt(
        id = id,
        receiptNumber = getString("receiptNumber") ?: "",
        loanId = getString("loanId") ?: "",
        borrowerName = getString("borrowerName") ?: "Unnamed",
        borrowerPhone = getString("borrowerPhone") ?: "",
        fundingSource = getString("fundingSource") ?: FundingSource.MY_WALLET.name,
        fundingSourceLabel = getString("fundingSourceLabel") ?: FundingSource.MY_WALLET.displayLabel,
        paymentMode = getString("paymentMode") ?: "PAYMENT",
        amountPaidCents = getLong("amountPaidCents") ?: 0L,
        remainingBalanceAfterCents = getLong("remainingBalanceAfterCents") ?: 0L,
        totalDueWithFeesCents = getLong("totalDueWithFeesCents") ?: 0L,
        totalPaidAfterCents = getLong("totalPaidAfterCents") ?: 0L,
        principalCents = getLong("principalCents") ?: 0L,
        sourcePaybackCents = getLong("sourcePaybackCents") ?: 0L,
        myInterestCents = getLong("myInterestCents") ?: 0L,
        lateFeeSnapshotCents = getLong("lateFeeSnapshotCents") ?: 0L,
        coveredInstallmentsSummary = getString("coveredInstallmentsSummary") ?: "",
        paidInstallmentsAfter = (getLong("paidInstallmentsAfter") ?: 0L).toInt(),
        totalInstallments = (getLong("totalInstallments") ?: 1L).toInt(),
        note = getString("note") ?: "",
        proofImagePath = "", // Proof photos stay strictly local on device
        createdAtMillis = getLong("createdAtMillis") ?: System.currentTimeMillis(),
    )

    companion object {
        const val META_DOC_ID = "latest"
        private const val BATCH_CHUNK_SIZE = 400
    }
}
