package com.example.ui.components

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val vndSymbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val vndFormat = DecimalFormat("#,##0", vndSymbols)

    /**
     * Standard Vietnamese accounting number formatting:
     * positive -> "120.000.000", negative -> "(120.000.000)", zero -> "0"
     */
    fun formatAccountingVnd(amount: Long, showCurrency: Boolean = false): String {
        val formatted = vndFormat.format(abs(amount))
        val suffix = if (showCurrency) " ₫" else ""
        return when {
            amount < 0L -> "($formatted)$suffix"
            else -> "$formatted$suffix"
        }
    }

    fun formatCompactVnd(amount: Long): String {
        val absVal = abs(amount)
        val sign = if (amount < 0L) "-" else ""
        return when {
            absVal >= 1_000_000_000L -> {
                val billions = absVal / 1_000_000_000.0
                "%s%.2f tỷ".format(Locale("vi", "VN"), sign, billions)
            }
            absVal >= 1_000_000L -> {
                val millions = absVal / 1_000_000.0
                "%s%.1f tr".format(Locale("vi", "VN"), sign, millions)
            }
            else -> "$sign${vndFormat.format(absVal)} ₫"
        }
    }

    /**
     * Converts YYYY-MM-DD to dd/MM/yyyy for Vietnamese accounting display.
     */
    fun formatDisplayDate(isoDate: String): String {
        val parts = isoDate.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
    }

    fun parseVndInput(raw: String): Long {
        val digits = raw.filter { it.isDigit() }
        return digits.toLongOrNull() ?: 0L
    }
}
