package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

enum class SmartAlertCategory(
    val channelId: String,
    val channelName: String,
    val channelDesc: String,
) {
    DUE_REMINDER(
        channelId = "sledger_due_reminders",
        channelName = "Tiered Due-Date Reminders",
        channelDesc = "Advance reminders 7 days, 3 days, 1 day before, and on each installment due date.",
    ),
    OVERDUE_LATE_FEE(
        channelId = "sledger_overdue_alerts",
        channelName = "Overdue & Late-Fee Alerts",
        channelDesc = "Follow-up alerts when an installment is overdue, including late fee and balance details.",
    ),
    SOURCE_PAYBACK(
        channelId = "sledger_source_payback",
        channelName = "Money-Source Payback Reminders",
        channelDesc = "Reminders showing principal + native interest owed back to your funding source.",
    );

    companion object {
        fun fromRaw(raw: String?): SmartAlertCategory =
            entries.firstOrNull { it.name == raw } ?: DUE_REMINDER
    }
}

class PaymentAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val category = SmartAlertCategory.fromRaw(intent.getStringExtra(EXTRA_CATEGORY))
        val borrowerName = intent.getStringExtra(EXTRA_BORROWER_NAME) ?: "Borrower"
        val sequenceNumber = intent.getIntExtra(EXTRA_SEQUENCE_NUMBER, 1)
        val amountDisplay = intent.getStringExtra(EXTRA_AMOUNT_DISPLAY) ?: ""
        val dueDateDisplay = intent.getStringExtra(EXTRA_DUE_DATE_DISPLAY) ?: ""
        val offsetDays = intent.getIntExtra(EXTRA_OFFSET_DAYS, 0)
        val sourceLabel = intent.getStringExtra(EXTRA_SOURCE_LABEL) ?: "Money Source"
        val sourcePaybackDisplay = intent.getStringExtra(EXTRA_SOURCE_PAYBACK_DISPLAY) ?: amountDisplay
        val lateFeeDisplay = intent.getStringExtra(EXTRA_LATE_FEE_DISPLAY) ?: ""
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 1001)
        val seqText = "#${sequenceNumber.toString().padStart(2, '0')}"

        val (title, body) = when (category) {
            SmartAlertCategory.DUE_REMINDER -> {
                val leadText = when (offsetDays) {
                    0 -> "Payment due today · $borrowerName"
                    -1 -> "Payment due tomorrow · $borrowerName"
                    else -> "Payment due in ${-offsetDays} days · $borrowerName"
                }
                val detail = "Installment $seqText · $amountDisplay due $dueDateDisplay (Source: $sourceLabel)."
                leadText to detail
            }
            SmartAlertCategory.OVERDUE_LATE_FEE -> {
                val overdueDays = offsetDays.coerceAtLeast(1)
                val headline = "Overdue (${overdueDays}d) · $borrowerName"
                val feePart = if (lateFeeDisplay.isNotBlank()) " Includes $lateFeeDisplay late fee." else " Check if a late fee applies."
                val detail = "Installment $seqText ($amountDisplay) was due $dueDateDisplay.$feePart"
                headline to detail
            }
            SmartAlertCategory.SOURCE_PAYBACK -> {
                val timing = if (offsetDays == 0) "today" else "in ${-offsetDays} days"
                val headline = "$sourceLabel payback $timing"
                val detail = "$borrowerName ($seqText) due $dueDateDisplay · Reserve $sourcePaybackDisplay for $sourceLabel (principal + native interest)."
                headline to detail
            }
        }

        postNotification(
            context = context,
            notificationId = notificationId,
            title = title,
            body = body,
            category = category,
        )
    }

    companion object {
        const val EXTRA_CATEGORY = "extra_alert_category"
        const val EXTRA_BORROWER_NAME = "extra_borrower_name"
        const val EXTRA_SEQUENCE_NUMBER = "extra_sequence_number"
        const val EXTRA_AMOUNT_DISPLAY = "extra_amount_display"
        const val EXTRA_DUE_DATE_DISPLAY = "extra_due_date_display"
        const val EXTRA_OFFSET_DAYS = "extra_offset_days"
        const val EXTRA_SOURCE_LABEL = "extra_source_label"
        const val EXTRA_SOURCE_PAYBACK_DISPLAY = "extra_source_payback_display"
        const val EXTRA_LATE_FEE_DISPLAY = "extra_late_fee_display"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                SmartAlertCategory.entries.forEach { cat ->
                    val channel = NotificationChannel(
                        cat.channelId,
                        cat.channelName,
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = cat.channelDesc
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun postNotification(
            context: Context,
            notificationId: Int,
            title: String,
            body: String,
            category: SmartAlertCategory = SmartAlertCategory.DUE_REMINDER,
        ): Boolean {
            ensureChannels(context)
            if (!hasNotificationPermission(context)) return false

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, category.channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()

            return try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
