package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.FundingSource
import com.example.data.Installment
import com.example.data.Loan
import com.example.domain.CurrencyFormatter
import com.example.domain.LedgerDate
import java.util.Calendar

data class SmartAlertPreferences(
    val dueRemindersEnabled: Boolean = true,
    val overdueAlertsEnabled: Boolean = true,
    val sourcePaybackEnabled: Boolean = true,
)

data class PaymentAlertItem(
    val installmentId: String,
    val loanId: String,
    val borrowerName: String,
    val sequenceNumber: Int,
    val dueDateIso: String,
    val alertDateIso: String,
    val remainingCents: Long,
    val daysUntilDue: Long,
    val fundingSource: FundingSource = FundingSource.MY_WALLET,
    val fundingSourceLabel: String = FundingSource.MY_WALLET.displayLabel,
    val sourcePaybackShareCents: Long = remainingCents,
    val lateFeeCents: Long = 0L,
) {
    val isOverdue: Boolean get() = daysUntilDue < 0L
    val isDueToday: Boolean get() = daysUntilDue == 0L
    val isWithinSevenDays: Boolean get() = daysUntilDue in 0L..7L

    val badgeText: String
        get() = when {
            daysUntilDue < 0L -> "${-daysUntilDue}d Overdue"
            daysUntilDue == 0L -> "Due Today"
            daysUntilDue == 1L -> "Due Tomorrow"
            else -> "In ${daysUntilDue}d"
        }
}

/**
 * Smart multi-tier local notification scheduler for Sledger:
 * 1. Tiered Due-Date Reminders: 7d, 3d, 1d before, and Due Day (9:00 AM).
 * 2. Overdue & Late-Fee Follow-Ups: +1d, +3d, and +7d past due (9:00 AM) until cleared.
 * 3. Money-Source Payback Reminders: 3d before & Due Day (10:00 AM) showing source & principal+native share.
 * Uses non-exact battery-friendly AlarmManager windows compliant with Google Play policies.
 */
object PaymentAlertScheduler {

    private const val PREFS_NAME = "sledger_alert_registry"
    private const val KEY_SCHEDULED_IDS = "scheduled_installment_ids"
    private const val KEY_PREF_DUE = "pref_due_reminders"
    private const val KEY_PREF_OVERDUE = "pref_overdue_alerts"
    private const val KEY_PREF_SOURCE = "pref_source_payback"

    private const val ALERT_LEAD_DAYS = 7
    private const val DUE_REMINDER_HOUR = 9
    private const val SOURCE_REMINDER_HOUR = 10

    val DUE_TIER_OFFSETS = listOf(-7, -3, -1, 0)
    val OVERDUE_TIER_OFFSETS = listOf(1, 3, 7)
    val SOURCE_PAYBACK_OFFSETS = listOf(-3, 0)

    private data class SlotSpec(
        val tag: String,
        val category: SmartAlertCategory,
        val offsetDays: Int,
        val hourOfDay: Int,
    )

    private val ALL_SLOTS: List<SlotSpec> = buildList {
        DUE_TIER_OFFSETS.forEach { offset ->
            add(SlotSpec("due_$offset", SmartAlertCategory.DUE_REMINDER, offset, DUE_REMINDER_HOUR))
        }
        OVERDUE_TIER_OFFSETS.forEach { offset ->
            add(SlotSpec("ovd_$offset", SmartAlertCategory.OVERDUE_LATE_FEE, offset, DUE_REMINDER_HOUR))
        }
        SOURCE_PAYBACK_OFFSETS.forEach { offset ->
            add(SlotSpec("src_$offset", SmartAlertCategory.SOURCE_PAYBACK, offset, SOURCE_REMINDER_HOUR))
        }
    }

    fun loadPreferences(context: Context): SmartAlertPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SmartAlertPreferences(
            dueRemindersEnabled = prefs.getBoolean(KEY_PREF_DUE, true),
            overdueAlertsEnabled = prefs.getBoolean(KEY_PREF_OVERDUE, true),
            sourcePaybackEnabled = prefs.getBoolean(KEY_PREF_SOURCE, true),
        )
    }

    fun savePreferences(context: Context, prefsValue: SmartAlertPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PREF_DUE, prefsValue.dueRemindersEnabled)
            .putBoolean(KEY_PREF_OVERDUE, prefsValue.overdueAlertsEnabled)
            .putBoolean(KEY_PREF_SOURCE, prefsValue.sourcePaybackEnabled)
            .apply()
    }

    fun buildAlertItems(
        loans: List<Loan>,
        openInstallments: List<Installment>,
        today: LedgerDate = LedgerDate.today(),
    ): List<PaymentAlertItem> {
        val loansById = loans.associateBy { it.id }
        return openInstallments.mapNotNull { inst ->
            val loan = loansById[inst.loanId] ?: return@mapNotNull null
            if (loan.locked || loan.parsedStatus.isClosed) return@mapNotNull null
            val dueDate = LedgerDate.parseOrNull(inst.dueDateIso) ?: return@mapNotNull null
            val alertDate = dueDate.plusDays(-ALERT_LEAD_DAYS)
            val perInstallmentSourceShare = computeInstallmentSourcePaybackShare(loan, inst)
            PaymentAlertItem(
                installmentId = inst.id,
                loanId = loan.id,
                borrowerName = loan.borrowerName,
                sequenceNumber = inst.sequenceNumber,
                dueDateIso = inst.dueDateIso,
                alertDateIso = alertDate.toIsoString(),
                remainingCents = inst.remainingCents,
                daysUntilDue = today.daysUntil(dueDate),
                fundingSource = loan.parsedFundingSource,
                fundingSourceLabel = loan.fundingSourceLabel,
                sourcePaybackShareCents = perInstallmentSourceShare,
                lateFeeCents = inst.lateFeeCents,
            )
        }.sortedWith(compareBy<PaymentAlertItem> { it.dueDateIso }.thenBy { it.sequenceNumber })
    }

    /**
     * Estimates the proportional share of this installment's remaining balance that belongs
     * to the funding source (Principal + Native Interest) vs. lender's personal interest income.
     */
    fun computeInstallmentSourcePaybackShare(loan: Loan, installment: Installment): Long {
        if (installment.remainingCents <= 0L) return 0L
        val totalContract = loan.totalPayableCents
        if (totalContract <= 0L) return installment.remainingCents
        val sourceTotal = loan.sourcePaybackCents.coerceIn(0L, totalContract)
        val remainingPrincipalPortion = (installment.remainingCents - installment.lateFeeCents).coerceAtLeast(0L)
        return ((remainingPrincipalPortion * sourceTotal) + (totalContract / 2L)) / totalContract
    }

    /**
     * Synchronizes all 3 smart notification tiers with the current open installments and user toggles.
     * Automatically cancels alarms for paid, waived, sealed, or deleted installments.
     */
    fun syncAlerts(
        context: Context,
        loans: List<Loan>,
        openInstallments: List<Installment>,
        preferences: SmartAlertPreferences = loadPreferences(context),
    ): Int {
        PaymentAlertReceiver.ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previouslyScheduled = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()

        val allItems = buildAlertItems(loans, openInstallments)
        val activeIds = allItems.map { it.installmentId }.toSet()

        // Cancel all notification slots for cleared/deleted installments
        (previouslyScheduled - activeIds).forEach { removedId ->
            cancelAllSlotsForInstallment(context, alarmManager, removedId)
        }

        val nowMillis = System.currentTimeMillis()
        var scheduledCount = 0

        allItems.forEach { item ->
            val dueDate = LedgerDate.parseOrNull(item.dueDateIso) ?: return@forEach
            val dueDateDisplay = dueDate.toDisplayString()

            ALL_SLOTS.forEach { slot ->
                val enabled = when (slot.category) {
                    SmartAlertCategory.DUE_REMINDER -> preferences.dueRemindersEnabled
                    SmartAlertCategory.OVERDUE_LATE_FEE -> preferences.overdueAlertsEnabled
                    SmartAlertCategory.SOURCE_PAYBACK -> preferences.sourcePaybackEnabled
                }
                val reqCode = requestCodeFor(item.installmentId, slot.tag)
                if (!enabled) {
                    cancelSingle(context, alarmManager, reqCode)
                    return@forEach
                }

                val triggerDate = dueDate.plusDays(slot.offsetDays)
                val triggerMillis = dateAtHourMillis(triggerDate, slot.hourOfDay)
                if (triggerMillis > nowMillis) {
                    scheduleSingle(
                        context = context,
                        alarmManager = alarmManager,
                        requestCode = reqCode,
                        triggerAtMillis = triggerMillis,
                        item = item,
                        dueDateDisplay = dueDateDisplay,
                        slot = slot,
                    )
                    scheduledCount++
                } else {
                    cancelSingle(context, alarmManager, reqCode)
                }
            }
        }

        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, activeIds).apply()
        return scheduledCount
    }

    fun sendTestAlert(
        context: Context,
        urgentAlerts: List<PaymentAlertItem>,
        preferences: SmartAlertPreferences = loadPreferences(context),
    ): Boolean {
        val next = urgentAlerts.firstOrNull()
        val category = when {
            next?.isOverdue == true && preferences.overdueAlertsEnabled -> SmartAlertCategory.OVERDUE_LATE_FEE
            preferences.sourcePaybackEnabled && next != null -> SmartAlertCategory.SOURCE_PAYBACK
            else -> SmartAlertCategory.DUE_REMINDER
        }
        val title = when {
            next != null && next.isOverdue ->
                "Overdue (${next.badgeText}) · ${next.borrowerName}"
            next != null ->
                "${next.fundingSourceLabel} · ${next.borrowerName} (${next.badgeText})"
            else ->
                "Sledger Smart Alerts Active"
        }
        val body = if (next != null) {
            val due = LedgerDate.parseOrNull(next.dueDateIso)?.toDisplayString() ?: next.dueDateIso
            "Installment #${next.sequenceNumber.toString().padStart(2, '0')} · ${CurrencyFormatter.formatPhp(next.remainingCents)} due $due (Source payback ${CurrencyFormatter.formatPhp(next.sourcePaybackShareCents)})."
        } else {
            "Tiered due alerts (7d/3d/1d/due day), overdue & late-fee alerts, and money-source payback reminders are active."
        }
        return PaymentAlertReceiver.postNotification(
            context = context,
            notificationId = 900_001,
            title = title,
            body = body,
            category = category,
        )
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        item: PaymentAlertItem,
        dueDateDisplay: String,
        slot: SlotSpec,
    ) {
        val intent = Intent(context, PaymentAlertReceiver::class.java).apply {
            putExtra(PaymentAlertReceiver.EXTRA_CATEGORY, slot.category.name)
            putExtra(PaymentAlertReceiver.EXTRA_BORROWER_NAME, item.borrowerName)
            putExtra(PaymentAlertReceiver.EXTRA_SEQUENCE_NUMBER, item.sequenceNumber)
            putExtra(PaymentAlertReceiver.EXTRA_AMOUNT_DISPLAY, CurrencyFormatter.formatPhp(item.remainingCents))
            putExtra(PaymentAlertReceiver.EXTRA_DUE_DATE_DISPLAY, dueDateDisplay)
            putExtra(PaymentAlertReceiver.EXTRA_OFFSET_DAYS, slot.offsetDays)
            putExtra(PaymentAlertReceiver.EXTRA_SOURCE_LABEL, item.fundingSourceLabel)
            putExtra(
                PaymentAlertReceiver.EXTRA_SOURCE_PAYBACK_DISPLAY,
                CurrencyFormatter.formatPhp(item.sourcePaybackShareCents),
            )
            putExtra(
                PaymentAlertReceiver.EXTRA_LATE_FEE_DISPLAY,
                if (item.lateFeeCents > 0L) CurrencyFormatter.formatPhp(item.lateFeeCents) else "",
            )
            putExtra(PaymentAlertReceiver.EXTRA_NOTIFICATION_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }

    private fun cancelAllSlotsForInstallment(
        context: Context,
        alarmManager: AlarmManager,
        installmentId: String,
    ) {
        ALL_SLOTS.forEach { slot ->
            cancelSingle(context, alarmManager, requestCodeFor(installmentId, slot.tag))
        }
        // Also cancel legacy v1 alarm suffixes cleanly
        cancelSingle(context, alarmManager, requestCodeFor(installmentId, "_7d"))
        cancelSingle(context, alarmManager, requestCodeFor(installmentId, "_due"))
    }

    private fun cancelSingle(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, PaymentAlertReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun requestCodeFor(installmentId: String, tag: String): Int {
        return "${installmentId}_$tag".hashCode() and 0x7FFFFFFF
    }

    private fun dateAtHourMillis(date: LedgerDate, hourOfDay: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, date.year)
            set(Calendar.MONTH, date.month - 1)
            set(Calendar.DAY_OF_MONTH, date.day)
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
