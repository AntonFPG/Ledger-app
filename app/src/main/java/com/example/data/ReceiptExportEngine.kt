package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.domain.CurrencyFormatter
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates high-resolution, official downloadable & shareable Sledger Payment Receipt PNGs
 * and structured plain-text summaries containing every critical loan, balance, source, note,
 * and Proof of Payment detail.
 */
object ReceiptExportEngine {

    private const val WIDTH = 1080
    private const val MARGIN = 56f
    private const val INNER_PAD = 44f

    fun formatReceiptTimestamp(millis: Long): String {
        val fmt = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
        return fmt.format(Date(millis))
    }

    fun formatReceiptText(receipt: PaymentReceipt): String = buildString {
        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━")
        appendLine("SLEDGER · OFFICIAL PAYMENT RECEIPT")
        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━")
        appendLine("Receipt No: ${receipt.receiptNumber}")
        appendLine("Date: ${formatReceiptTimestamp(receipt.createdAtMillis)}")
        appendLine("Status: ${receipt.paymentMode}")
        appendLine()
        appendLine("Borrower: ${receipt.borrowerName}")
        if (receipt.borrowerPhone.isNotBlank()) {
            appendLine("Contact: ${receipt.borrowerPhone}")
        }
        appendLine("Money Source: ${receipt.fundingSourceLabel}")
        appendLine()
        appendLine("AMOUNT PAID: ${CurrencyFormatter.formatPhp(receipt.amountPaidCents)}")
        if (receipt.coveredInstallmentsSummary.isNotBlank()) {
            appendLine("Applied To: ${receipt.coveredInstallmentsSummary}")
        }
        appendLine()
        appendLine("LOAN SUMMARY")
        appendLine("• Remaining Balance: ${CurrencyFormatter.formatPhp(receipt.remainingBalanceAfterCents)}")
        appendLine("• Total Paid / Due: ${CurrencyFormatter.formatPhp(receipt.totalPaidAfterCents)} / ${CurrencyFormatter.formatPhp(receipt.totalDueWithFeesCents)}")
        appendLine("• Progress: ${receipt.paidInstallmentsAfter} of ${receipt.totalInstallments} installments cleared")
        appendLine("• Principal: ${CurrencyFormatter.formatPhp(receipt.principalCents)}")
        appendLine("• Source Payback: ${CurrencyFormatter.formatPhp(receipt.sourcePaybackCents)}")
        if (receipt.myInterestCents > 0L) {
            appendLine("• Lender Interest: ${CurrencyFormatter.formatPhp(receipt.myInterestCents)}")
        }
        if (receipt.lateFeeSnapshotCents > 0L) {
            appendLine("• Late Fees: ${CurrencyFormatter.formatPhp(receipt.lateFeeSnapshotCents)}")
        }
        if (receipt.note.isNotBlank()) {
            appendLine()
            appendLine("Note: ${receipt.note}")
        }
        if (receipt.proofImagePath.isNotBlank()) {
            appendLine("Proof of Payment: Attached & verified in Sledger")
        }
        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━")
        append("Verified Local Ledger · Sledger")
    }

    fun renderReceiptBitmap(context: Context, receipt: PaymentReceipt): Bitmap {
        val proofBitmap = loadProofThumbnail(receipt.proofImagePath, maxWidth = 860, maxHeight = 520)

        val contentWidth = WIDTH - (MARGIN * 2) - (INNER_PAD * 2)
        val noteLines = if (receipt.note.isNotBlank()) wrapText(receipt.note, 42) else emptyList()
        val coveredLines = if (receipt.coveredInstallmentsSummary.isNotBlank()) {
            wrapText(receipt.coveredInstallmentsSummary, 40)
        } else {
            emptyList()
        }

        val proofSectionHeight = if (proofBitmap != null) {
            val aspect = proofBitmap.height.toFloat() / proofBitmap.width.toFloat().coerceAtLeast(1f)
            val drawnH = (contentWidth * aspect).coerceIn(220f, 480f)
            drawnH + 92f
        } else {
            0f
        }

        val rowsCount = 6 + (if (receipt.lateFeeSnapshotCents > 0L) 1 else 0) + (if (receipt.borrowerPhone.isNotBlank()) 1 else 0)
        val estimatedHeight = (
            600f +
                (rowsCount * 58f) +
                (coveredLines.size * 38f) +
                (if (noteLines.isNotEmpty()) 110f + noteLines.size * 36f else 0f) +
                proofSectionHeight +
                160f
            ).toInt().coerceAtLeast(1260)

        val bitmap = Bitmap.createBitmap(WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Outer canvas — Deep Obsidian
        canvas.drawColor(Color.parseColor("#0B0D11"))

        val cardRect = RectF(MARGIN, MARGIN, WIDTH - MARGIN, estimatedHeight - MARGIN)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#151921") }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#252C38")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cardRect, 40f, 40f, cardPaint)
        canvas.drawRoundRect(cardRect, 40f, 40f, cardStroke)

        // Top Deep Teal Header Band
        val headerHeight = 200f
        val headerRect = RectF(cardRect.left, cardRect.top, cardRect.right, cardRect.top + headerHeight)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#056C69") }
        canvas.save()
        canvas.clipRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + headerHeight)
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top, cardRect.right, cardRect.top + headerHeight + 40f),
            40f,
            40f,
            headerPaint,
        )
        canvas.restore()

        val leftX = cardRect.left + INNER_PAD
        val rightX = cardRect.right - INNER_PAD

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FCFBE6")
            textSize = 48f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFC557")
            textSize = 24f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8F3F0")
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        canvas.drawText("Sledger", leftX, cardRect.top + 78f, brandPaint)
        canvas.drawText("OFFICIAL PAYMENT RECEIPT", leftX, cardRect.top + 118f, subtitlePaint)
        canvas.drawText(
            "${receipt.receiptNumber}  ·  ${formatReceiptTimestamp(receipt.createdAtMillis)}",
            leftX,
            cardRect.top + 162f,
            headerMetaPaint,
        )

        var y = cardRect.top + headerHeight + 52f

        // Status Pill + Funding Source Pill
        val sourceColorInt = fundingSourceHexColor(receipt.parsedFundingSource)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34D399")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#112A22") }
        val modeWidth = badgeTextPaint.measureText(receipt.paymentMode) + 40f
        canvas.drawRoundRect(RectF(leftX, y - 34f, leftX + modeWidth, y + 14f), 24f, 24f, badgeBgPaint)
        canvas.drawText(receipt.paymentMode, leftX + 20f, y - 2f, badgeTextPaint)

        val srcTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sourceColorInt
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val srcWidth = srcTextPaint.measureText(receipt.fundingSourceLabel) + 40f
        val srcBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, Color.red(sourceColorInt), Color.green(sourceColorInt), Color.blue(sourceColorInt))
        }
        canvas.drawRoundRect(RectF(rightX - srcWidth, y - 34f, rightX, y + 14f), 24f, 24f, srcBgPaint)
        canvas.drawText(receipt.fundingSourceLabel, rightX - srcWidth + 20f, y - 2f, srcTextPaint)

        y += 42f

        // Hero Paid Amount
        val labelMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#98A3B5")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val heroAmountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F3F5F9")
            textSize = 72f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("AMOUNT PAID", leftX, y + 18f, labelMutedPaint)
        y += 96f
        canvas.drawText(CurrencyFormatter.formatPhp(receipt.amountPaidCents), leftX, y, heroAmountPaint)
        y += 38f

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#252C38")
            strokeWidth = 2f
        }
        canvas.drawLine(leftX, y, rightX, y, dividerPaint)
        y += 46f

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F3F5F9")
            textSize = 27f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val valueGreenPaint = Paint(valuePaint).apply { color = Color.parseColor("#34D399") }
        val valueSourcePaint = Paint(valuePaint).apply { color = sourceColorInt }
        val valueOverduePaint = Paint(valuePaint).apply { color = Color.parseColor("#FB7185") }

        fun drawPair(label: String, value: String, paint: Paint = valuePaint) {
            canvas.drawText(label, leftX, y, labelMutedPaint)
            canvas.drawText(value, rightX, y, paint)
            y += 54f
        }

        drawPair("Borrower", receipt.borrowerName)
        if (receipt.borrowerPhone.isNotBlank()) {
            drawPair("Contact", receipt.borrowerPhone)
        }
        drawPair(
            "Remaining Balance",
            CurrencyFormatter.formatPhp(receipt.remainingBalanceAfterCents),
            if (receipt.remainingBalanceAfterCents == 0L) valueGreenPaint else valuePaint,
        )
        drawPair(
            "Paid / Total Due",
            "${CurrencyFormatter.formatPhp(receipt.totalPaidAfterCents)} / ${CurrencyFormatter.formatPhp(receipt.totalDueWithFeesCents)}",
            valueGreenPaint,
        )
        drawPair("Progress", "${receipt.paidInstallmentsAfter} of ${receipt.totalInstallments} installments")
        drawPair("Principal", CurrencyFormatter.formatPhp(receipt.principalCents))
        drawPair("Due to ${receipt.fundingSourceLabel}", CurrencyFormatter.formatPhp(receipt.sourcePaybackCents), valueSourcePaint)
        if (receipt.lateFeeSnapshotCents > 0L) {
            drawPair("Late Fees", CurrencyFormatter.formatPhp(receipt.lateFeeSnapshotCents), valueOverduePaint)
        }

        if (coveredLines.isNotEmpty()) {
            y += 4f
            canvas.drawLine(leftX, y, rightX, y, dividerPaint)
            y += 40f
            val sectionHeader = Paint(labelMutedPaint).apply {
                textSize = 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText("APPLIED INSTALLMENTS", leftX, y, sectionHeader)
            y += 38f
            coveredLines.forEach { line ->
                canvas.drawText(line, leftX, y, bodyLeftPaint)
                y += 36f
            }
        }

        if (noteLines.isNotEmpty()) {
            y += 14f
            val noteBoxHeight = 68f + noteLines.size * 36f
            val noteBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D232E") }
            canvas.drawRoundRect(RectF(leftX, y, rightX, y + noteBoxHeight), 20f, 20f, noteBoxPaint)
            val noteHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFC557")
                textSize = 21f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val noteBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F3F5F9")
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText("PAYMENT NOTE", leftX + 24f, y + 36f, noteHeaderPaint)
            var ny = y + 74f
            noteLines.forEach { line ->
                canvas.drawText(line, leftX + 24f, ny, noteBodyPaint)
                ny += 36f
            }
            y += noteBoxHeight + 24f
        }

        if (proofBitmap != null) {
            y += 8f
            val proofLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#98A3B5")
                textSize = 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("PROOF OF PAYMENT", leftX, y + 20f, proofLabelPaint)
            y += 42f

            val aspect = proofBitmap.height.toFloat() / proofBitmap.width.toFloat().coerceAtLeast(1f)
            val boxW = rightX - leftX
            val boxH = (boxW * aspect).coerceIn(220f, 460f)
            val dstRect = RectF(leftX, y, leftX + boxW, y + boxH)

            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0D11") }
            canvas.drawRoundRect(dstRect, 20f, 20f, framePaint)

            // Fit center inside frame
            val scale = minOf(boxW / proofBitmap.width.toFloat(), boxH / proofBitmap.height.toFloat())
            val drawW = proofBitmap.width * scale
            val drawH = proofBitmap.height * scale
            val cx = dstRect.centerX()
            val cy = dstRect.centerY()
            val imgRect = RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
            canvas.drawBitmap(proofBitmap, Rect(0, 0, proofBitmap.width, proofBitmap.height), imgRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRoundRect(dstRect, 20f, 20f, cardStroke)

            proofBitmap.recycle()
            y += boxH + 28f
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7587")
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(
            "Verified Local Ledger · Sledger",
            WIDTH / 2f,
            cardRect.bottom - 34f,
            footerPaint,
        )

        return bitmap
    }

    /**
     * Saves the rendered high-resolution receipt PNG to Pictures/Sledger Receipts using MediaStore
     * (zero storage permission required on Android 10+) with app-specific Pictures fallback on API 24-28.
     */
    fun downloadReceiptPng(context: Context, receipt: PaymentReceipt): Result<String> = runCatching {
        val bitmap = renderReceiptBitmap(context, receipt)
        val safeName = "Sledger_Receipt_${receipt.receiptNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")}.png"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Sledger Receipts")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry for receipt.")
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("Failed to encode receipt PNG.")
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not write receipt PNG stream.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved to Pictures/Sledger Receipts/$safeName"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Sledger Receipts")
                    .apply { mkdirs() }
                val file = File(dir, safeName)
                FileOutputStream(file).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("Failed to encode receipt PNG.")
                    }
                    out.flush()
                }
                "Saved receipt PNG ($safeName)"
            }
        } finally {
            bitmap.recycle()
        }
    }

    fun createShareableReceiptPngUri(context: Context, receipt: PaymentReceipt): Result<Uri> = runCatching {
        val bitmap = renderReceiptBitmap(context, receipt)
        try {
            val dir = ProofImageStorage.sharedReceiptsDir(context)
            val safeName = "Sledger_Receipt_${receipt.receiptNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")}.png"
            val file = File(dir, safeName)
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("Failed to encode shareable receipt PNG.")
                }
                out.flush()
            }
            ProofImageStorage.shareableUriForFile(context, file)
        } finally {
            bitmap.recycle()
        }
    }

    private fun loadProofThumbnail(path: String, maxWidth: Int, maxHeight: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxWidth * 2 || bounds.outHeight / sample > maxHeight * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun fundingSourceHexColor(source: FundingSource): Int = when (source) {
        FundingSource.SHOPEE_SPAYLATER -> Color.parseColor("#FF6E4A")
        FundingSource.BILLEASE -> Color.parseColor("#5B9CF6")
        FundingSource.SHOPEE_SLOAN -> Color.parseColor("#FFB366")
        FundingSource.MY_WALLET -> Color.parseColor("#189E94")
        FundingSource.MY_SAVINGS -> Color.parseColor("#95AB87")
        FundingSource.OTHERS -> Color.parseColor("#94A3B8")
    }

    private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
        val result = mutableListOf<String>()
        text.trim().split("\n").forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return@forEach
            val current = StringBuilder()
            words.forEach { word ->
                if (current.isNotEmpty() && current.length + 1 + word.length > maxCharsPerLine) {
                    result.add(current.toString())
                    current.clear()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result
    }
}
