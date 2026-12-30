package com.example.domain

import java.util.Calendar
import java.util.Locale

/**
 * Pure-Kotlin Gregorian calendar date (YYYY-MM-DD) safe across Android API 24-37+
 * without requiring core library desugaring. Provides deterministic leap-year math
 * and short-month clamping for monthly and bi-monthly loan schedules.
 */
data class LedgerDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<LedgerDate> {

    init {
        require(month in 1..12) { "Month must be 1..12, got $month" }
        val maxDay = daysInMonth(year, month)
        require(day in 1..maxDay) { "Day must be 1..$maxDay for $year-$month, got $day" }
    }

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toDisplayString(): String {
        val monthName = MONTH_SHORT_NAMES[month - 1]
        return "$monthName $day, $year"
    }

    fun toShortDisplayString(): String {
        val monthName = MONTH_SHORT_NAMES[month - 1]
        return "$monthName $day"
    }

    fun endOfMonth(): LedgerDate = LedgerDate(year, month, daysInMonth(year, month))

    fun addMonthsClamped(monthsToAdd: Int): LedgerDate {
        val totalMonths = (year * 12 + (month - 1)) + monthsToAdd
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        val clampedDay = day.coerceAtMost(daysInMonth(targetYear, targetMonth))
        return LedgerDate(targetYear, targetMonth, clampedDay)
    }

    fun plusDays(days: Int): LedgerDate {
        var epoch = toEpochDay() + days
        return fromEpochDay(epoch)
    }

    fun daysUntil(other: LedgerDate): Long = other.toEpochDay() - this.toEpochDay()

    fun toEpochDay(): Long {
        // Howard Hinnant civil-from-days algorithm (exact Gregorian)
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun toUtcMillis(): Long = toEpochDay() * MILLIS_PER_DAY

    override fun compareTo(other: LedgerDate): Int {
        val yCmp = year.compareTo(other.year)
        if (yCmp != 0) return yCmp
        val mCmp = month.compareTo(other.month)
        if (mCmp != 0) return mCmp
        return day.compareTo(other.day)
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L

        private val MONTH_SHORT_NAMES = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )

        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> throw IllegalArgumentException("Invalid month: $month")
        }

        fun today(): LedgerDate {
            val cal = Calendar.getInstance()
            return LedgerDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH),
            )
        }

        fun parseOrNull(iso: String?): LedgerDate? {
            if (iso.isNullOrBlank() || iso.length != 10) return null
            val parts = iso.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            return try {
                LedgerDate(y, m, d)
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        fun fromUtcMillis(utcMillis: Long): LedgerDate =
            fromEpochDay(Math.floorDiv(utcMillis, MILLIS_PER_DAY))

        fun fromEpochDay(epochDay: Long): LedgerDate {
            val z = epochDay + 719468
            val era = (if (z >= 0) z else z - 146096) / 146097
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = mp + if (mp < 10) 3 else -9
            val finalYear = y + if (m <= 2) 1 else 0
            return LedgerDate(finalYear.toInt(), m.toInt(), d.toInt())
        }
    }
}
