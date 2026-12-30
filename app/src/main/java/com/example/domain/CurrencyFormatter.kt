package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Exact Philippine Peso (PHP) centavo formatting and parsing utilities.
 * Uses integer centavos (100 centavos = ₱1.00) to guarantee zero floating-point drift.
 */
object CurrencyFormatter {

    private val numberFormat = ThreadLocal.withInitial {
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }
        DecimalFormat("#,##0.00", symbols)
    }

    fun formatPhp(cents: Long): String {
        val isNegative = cents < 0L
        val absCents = abs(cents)
        val whole = absCents / 100L
        val frac = absCents % 100L
        val formattedWhole = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US)).format(whole)
        val fracStr = frac.toString().padStart(2, '0')
        val prefix = if (isNegative) "-₱" else "₱"
        return "$prefix$formattedWhole.$fracStr"
    }

    fun formatSignedPhp(cents: Long): String {
        return when {
            cents > 0L -> "+${formatPhp(cents)}"
            cents < 0L -> formatPhp(cents)
            else -> "₱0.00"
        }
    }

    fun formatPlainPesos(cents: Long): String {
        val absCents = abs(cents)
        val value = absCents.toDouble() / 100.0
        val raw = numberFormat.get()?.format(value) ?: "0.00"
        return if (cents < 0L) "-$raw" else raw
    }

    /**
     * Parses a user-entered peso amount (e.g., "10000", "10,000.5", "500.25") strictly into
     * Long centavos without binary floating-point rounding drift.
     */
    fun parsePesosToCentsOrNull(input: String): Long? {
        val cleaned = input.trim()
            .replace("₱", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val isNegative = cleaned.startsWith("-")
        val unsigned = if (isNegative) cleaned.substring(1) else cleaned
        if (unsigned.isEmpty()) return null
        val parts = unsigned.split(".")
        if (parts.size > 2) return null
        val wholeStr = parts[0].ifEmpty { "0" }
        if (!wholeStr.all { it.isDigit() }) return null
        val fracStr = if (parts.size == 2) parts[1] else ""
        if (!fracStr.all { it.isDigit() } || fracStr.length > 2) return null

        val whole = wholeStr.toLongOrNull() ?: return null
        if (whole > 1_000_000_000L) return null
        val centsPart = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: return null) * 10L
            2 -> fracStr.toLongOrNull() ?: return null
            else -> return null
        }
        val total = whole * 100L + centsPart
        return if (isNegative) -total else total
    }

    /**
     * Parses percentage string (e.g. "5", "2.5", "3.75") into integer basis points (100 bps = 1%).
     */
    fun parsePercentToBpsOrNull(input: String): Int? {
        val cleaned = input.trim().replace("%", "").replace(" ", "")
        if (cleaned.isEmpty()) return 0
        val parts = cleaned.split(".")
        if (parts.size > 2) return null
        val wholeStr = parts[0].ifEmpty { "0" }
        val fracStr = if (parts.size == 2) parts[1] else ""
        if (!wholeStr.all { it.isDigit() } || !fracStr.all { it.isDigit() } || fracStr.length > 2) {
            return null
        }
        val whole = wholeStr.toIntOrNull() ?: return null
        if (whole > 1000) return null
        val fracBps = when (fracStr.length) {
            0 -> 0
            1 -> (fracStr.toIntOrNull() ?: return null) * 10
            2 -> fracStr.toIntOrNull() ?: return null
            else -> return null
        }
        return whole * 100 + fracBps
    }

    fun formatRateBps(bps: Int): String {
        val whole = bps / 100
        val frac = bps % 100
        return if (frac == 0) {
            "$whole%"
        } else {
            val trimmedFrac = frac.toString().padStart(2, '0').trimEnd('0')
            "$whole.$trimmedFrac%"
        }
    }
}
