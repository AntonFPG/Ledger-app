package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class LedgerBackupSnapshot(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val borrowers: List<Borrower>,
    val loans: List<Loan>,
    val installments: List<Installment>,
    val auditLogs: List<AuditLog>,
    val receipts: List<PaymentReceipt> = emptyList(),
)

data class RestoreSummary(
    val borrowerCount: Int,
    val loanCount: Int,
    val installmentCount: Int,
    val auditLogCount: Int,
    val receiptCount: Int = 0,
)

/**
 * Portable, versioned UTF-8 JSON serializer/deserializer for Sledger backups.
 * Uses Android's built-in org.json package (zero external dependencies) and excludes
 * owner passcode hash/salt so restoring never weakens local passcode integrity.
 */
object LedgerBackupCodec {

    const val FORMAT_ID = "sledger_backup"
    const val SCHEMA_VERSION = 5

    fun encode(
        borrowers: List<Borrower>,
        loans: List<Loan>,
        installments: List<Installment>,
        auditLogs: List<AuditLog>,
        receipts: List<PaymentReceipt> = emptyList(),
        exportedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMillis", exportedAtMillis)
            put("currency", "PHP")
            put("borrowers", JSONArray().apply {
                borrowers.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("fullName", b.fullName)
                        put("phoneNumber", b.phoneNumber)
                        put("notes", b.notes)
                        put("archived", b.archived)
                        put("createdAtMillis", b.createdAtMillis)
                        put("updatedAtMillis", b.updatedAtMillis)
                    })
                }
            })
            put("loans", JSONArray().apply {
                loans.forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id)
                        put("borrowerId", l.borrowerId)
                        put("borrowerName", l.borrowerName)
                        put("principalCents", l.principalCents)
                        put("interestType", l.interestType)
                        put("interestRateBps", l.interestRateBps)
                        put("durationMonths", l.durationMonths)
                        put("frequency", l.frequency)
                        put("biMonthlyRule", l.biMonthlyRule)
                        put("disbursementDateIso", l.disbursementDateIso)
                        put("lateFeeType", l.lateFeeType)
                        put("lateFeeValue", l.lateFeeValue)
                        put("totalInterestCents", l.totalInterestCents)
                        put("totalPayableCents", l.totalPayableCents)
                        put("totalLateFeesCents", l.totalLateFeesCents)
                        put("totalPaidCents", l.totalPaidCents)
                        put("remainingBalanceCents", l.remainingBalanceCents)
                        put("installmentCount", l.installmentCount)
                        put("paidInstallmentCount", l.paidInstallmentCount)
                        put("nextDueDateIso", l.nextDueDateIso ?: JSONObject.NULL)
                        put("nextDueAmountCents", l.nextDueAmountCents ?: JSONObject.NULL)
                        put("status", l.status)
                        put("locked", l.locked)
                        put("verdictType", l.verdictType ?: JSONObject.NULL)
                        put("finalSettlementCents", l.finalSettlementCents ?: JSONObject.NULL)
                        put("signatureHash", l.signatureHash ?: JSONObject.NULL)
                        put("verifiedAtMillis", l.verifiedAtMillis ?: JSONObject.NULL)
                        put("verdictNote", l.verdictNote ?: JSONObject.NULL)
                        put("fundingSource", l.fundingSource)
                        put("fundingSourceCustom", l.fundingSourceCustom ?: JSONObject.NULL)
                        put("nativeInterestType", l.nativeInterestType)
                        put("nativeInterestRateBps", l.nativeInterestRateBps)
                        put("nativeInterestCents", l.nativeInterestCents)
                        put("myInterestCents", l.effectiveMyInterestCents)
                        put("topUpSource", l.topUpSource ?: JSONObject.NULL)
                        put("topUpSourceCustom", l.topUpSourceCustom ?: JSONObject.NULL)
                        put("topUpPrincipalCents", l.topUpPrincipalCents)
                        put("createdAtMillis", l.createdAtMillis)
                        put("updatedAtMillis", l.updatedAtMillis)
                    })
                }
            })
            put("installments", JSONArray().apply {
                installments.forEach { i ->
                    put(JSONObject().apply {
                        put("id", i.id)
                        put("loanId", i.loanId)
                        put("sequenceNumber", i.sequenceNumber)
                        put("dueDateIso", i.dueDateIso)
                        put("expectedAmountCents", i.expectedAmountCents)
                        put("lateFeeCents", i.lateFeeCents)
                        put("paidAmountCents", i.paidAmountCents)
                        put("status", i.status)
                        put("paidAtMillis", i.paidAtMillis ?: JSONObject.NULL)
                        put("lastPaymentNote", i.lastPaymentNote ?: JSONObject.NULL)
                        put("locked", i.locked)
                        put("createdAtMillis", i.createdAtMillis)
                        put("updatedAtMillis", i.updatedAtMillis)
                    })
                }
            })
            put("auditLogs", JSONArray().apply {
                auditLogs.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("loanId", a.loanId ?: JSONObject.NULL)
                        put("borrowerName", a.borrowerName ?: JSONObject.NULL)
                        put("installmentSequence", a.installmentSequence ?: JSONObject.NULL)
                        put("actionType", a.actionType)
                        put("amountCents", a.amountCents)
                        put("summary", a.summary)
                        put("signatureHash", a.signatureHash ?: JSONObject.NULL)
                        put("createdAtMillis", a.createdAtMillis)
                    })
                }
            })
            put("receipts", JSONArray().apply {
                receipts.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("receiptNumber", r.receiptNumber)
                        put("loanId", r.loanId)
                        put("borrowerName", r.borrowerName)
                        put("borrowerPhone", r.borrowerPhone)
                        put("fundingSource", r.fundingSource)
                        put("fundingSourceLabel", r.fundingSourceLabel)
                        put("paymentMode", r.paymentMode)
                        put("amountPaidCents", r.amountPaidCents)
                        put("remainingBalanceAfterCents", r.remainingBalanceAfterCents)
                        put("totalDueWithFeesCents", r.totalDueWithFeesCents)
                        put("totalPaidAfterCents", r.totalPaidAfterCents)
                        put("principalCents", r.principalCents)
                        put("sourcePaybackCents", r.sourcePaybackCents)
                        put("myInterestCents", r.myInterestCents)
                        put("lateFeeSnapshotCents", r.lateFeeSnapshotCents)
                        put("coveredInstallmentsSummary", r.coveredInstallmentsSummary)
                        put("paidInstallmentsAfter", r.paidInstallmentsAfter)
                        put("totalInstallments", r.totalInstallments)
                        put("note", r.note)
                        put("proofImagePath", r.proofImagePath)
                        put("createdAtMillis", r.createdAtMillis)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun decode(jsonText: String): Result<LedgerBackupSnapshot> = runCatching {
        val root = JSONObject(jsonText)
        val format = root.optString("format")
        require(format == FORMAT_ID) { "Invalid backup file: expected Sledger backup format." }
        val version = root.optInt("schemaVersion", -1)
        require(version in 1..SCHEMA_VERSION) { "Unsupported backup schema version ($version)." }

        val borrowersArr = root.getJSONArray("borrowers")
        val borrowers = List(borrowersArr.length()) { idx ->
            val o = borrowersArr.getJSONObject(idx)
            Borrower(
                id = o.getString("id"),
                fullName = o.getString("fullName"),
                phoneNumber = o.optString("phoneNumber", ""),
                notes = o.optString("notes", ""),
                archived = o.optBoolean("archived", false),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
            )
        }

        val loansArr = root.getJSONArray("loans")
        val loans = List(loansArr.length()) { idx ->
            val o = loansArr.getJSONObject(idx)
            val decodedPrincipalCents = o.getLong("principalCents").coerceAtLeast(1L)
            val decodedTopUpCents = o.optLong("topUpPrincipalCents", 0L)
                .coerceIn(0L, (decodedPrincipalCents - 1L).coerceAtLeast(0L))
            Loan(
                id = o.getString("id"),
                borrowerId = o.getString("borrowerId"),
                borrowerName = o.getString("borrowerName"),
                principalCents = decodedPrincipalCents,
                interestType = o.getString("interestType"),
                interestRateBps = o.getInt("interestRateBps"),
                durationMonths = o.getInt("durationMonths"),
                frequency = o.getString("frequency"),
                biMonthlyRule = o.optString("biMonthlyRule", "NONE"),
                disbursementDateIso = o.getString("disbursementDateIso"),
                lateFeeType = o.optString("lateFeeType", "NONE"),
                lateFeeValue = o.optLong("lateFeeValue", 0L),
                totalInterestCents = o.getLong("totalInterestCents"),
                totalPayableCents = o.getLong("totalPayableCents"),
                totalLateFeesCents = o.optLong("totalLateFeesCents", 0L),
                totalPaidCents = o.optLong("totalPaidCents", 0L),
                remainingBalanceCents = o.getLong("remainingBalanceCents"),
                installmentCount = o.getInt("installmentCount"),
                paidInstallmentCount = o.optInt("paidInstallmentCount", 0),
                nextDueDateIso = o.optNullableString("nextDueDateIso"),
                nextDueAmountCents = o.optNullableLong("nextDueAmountCents"),
                status = o.getString("status"),
                locked = o.optBoolean("locked", false),
                verdictType = o.optNullableString("verdictType"),
                finalSettlementCents = o.optNullableLong("finalSettlementCents"),
                signatureHash = o.optNullableString("signatureHash"),
                verifiedAtMillis = o.optNullableLong("verifiedAtMillis"),
                verdictNote = o.optNullableString("verdictNote"),
                fundingSource = o.optString("fundingSource", FundingSource.MY_WALLET.name)
                    .ifBlank { FundingSource.MY_WALLET.name },
                fundingSourceCustom = o.optNullableString("fundingSourceCustom")
                    ?.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH),
                nativeInterestType = o.optString("nativeInterestType", "ZERO_INTEREST")
                    .ifBlank { "ZERO_INTEREST" },
                nativeInterestRateBps = o.optInt("nativeInterestRateBps", 0),
                nativeInterestCents = o.optLong("nativeInterestCents", 0L),
                myInterestCents = if (o.has("myInterestCents") && !o.isNull("myInterestCents")) {
                    o.optLong("myInterestCents", 0L)
                } else {
                    o.getLong("totalInterestCents")
                },
                topUpSource = if (decodedTopUpCents > 0L) o.optNullableString("topUpSource") else null,
                topUpSourceCustom = if (decodedTopUpCents > 0L) {
                    o.optNullableString("topUpSourceCustom")?.take(FundingSource.MAX_CUSTOM_LABEL_LENGTH)
                } else null,
                topUpPrincipalCents = decodedTopUpCents,
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
            )
        }

        val instArr = root.getJSONArray("installments")
        val installments = List(instArr.length()) { idx ->
            val o = instArr.getJSONObject(idx)
            Installment(
                id = o.getString("id"),
                loanId = o.getString("loanId"),
                sequenceNumber = o.getInt("sequenceNumber"),
                dueDateIso = o.getString("dueDateIso"),
                expectedAmountCents = o.getLong("expectedAmountCents"),
                lateFeeCents = o.optLong("lateFeeCents", 0L),
                paidAmountCents = o.optLong("paidAmountCents", 0L),
                status = o.getString("status"),
                paidAtMillis = o.optNullableLong("paidAtMillis"),
                lastPaymentNote = o.optNullableString("lastPaymentNote"),
                locked = o.optBoolean("locked", false),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
            )
        }

        val logsArr = root.getJSONArray("auditLogs")
        val auditLogs = List(logsArr.length()) { idx ->
            val o = logsArr.getJSONObject(idx)
            AuditLog(
                id = o.getString("id"),
                loanId = o.optNullableString("loanId"),
                borrowerName = o.optNullableString("borrowerName"),
                installmentSequence = o.optNullableInt("installmentSequence"),
                actionType = o.getString("actionType"),
                amountCents = o.optLong("amountCents", 0L),
                summary = o.getString("summary"),
                signatureHash = o.optNullableString("signatureHash"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            )
        }

        val receiptsArr = root.optJSONArray("receipts")
        val receipts = if (receiptsArr != null) {
            List(receiptsArr.length()) { idx ->
                val o = receiptsArr.getJSONObject(idx)
                PaymentReceipt(
                    id = o.getString("id"),
                    receiptNumber = o.getString("receiptNumber"),
                    loanId = o.getString("loanId"),
                    borrowerName = o.getString("borrowerName"),
                    borrowerPhone = o.optString("borrowerPhone", ""),
                    fundingSource = o.optString("fundingSource", FundingSource.MY_WALLET.name),
                    fundingSourceLabel = o.optString("fundingSourceLabel", FundingSource.MY_WALLET.displayLabel),
                    paymentMode = o.optString("paymentMode", "PAYMENT"),
                    amountPaidCents = o.getLong("amountPaidCents"),
                    remainingBalanceAfterCents = o.getLong("remainingBalanceAfterCents"),
                    totalDueWithFeesCents = o.optLong("totalDueWithFeesCents", 0L),
                    totalPaidAfterCents = o.optLong("totalPaidAfterCents", 0L),
                    principalCents = o.optLong("principalCents", 0L),
                    sourcePaybackCents = o.optLong("sourcePaybackCents", 0L),
                    myInterestCents = o.optLong("myInterestCents", 0L),
                    lateFeeSnapshotCents = o.optLong("lateFeeSnapshotCents", 0L),
                    coveredInstallmentsSummary = o.optString("coveredInstallmentsSummary", ""),
                    paidInstallmentsAfter = o.optInt("paidInstallmentsAfter", 0),
                    totalInstallments = o.optInt("totalInstallments", 1),
                    note = o.optString("note", ""),
                    proofImagePath = o.optString("proofImagePath", ""),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                )
            }
        } else {
            emptyList()
        }

        LedgerBackupSnapshot(
            schemaVersion = version,
            exportedAtMillis = root.optLong("exportedAtMillis", 0L),
            borrowers = borrowers,
            loans = loans,
            installments = installments,
            auditLogs = auditLogs,
            receipts = receipts,
        )
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)
}
