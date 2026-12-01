package com.example.domain

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val indonesiaLocale: Locale = Locale.forLanguageTag("id-ID")

fun formatRupiah(amount: Long, showPlusSign: Boolean = false): String {
    val nf = NumberFormat.getNumberInstance(indonesiaLocale)
    val absFormatted = nf.format(kotlin.math.abs(amount))
    return when {
        amount < 0L -> "-Rp $absFormatted"
        showPlusSign && amount > 0L -> "+Rp $absFormatted"
        else -> "Rp $absFormatted"
    }
}

fun formatCompactRupiah(amount: Long): String {
    val abs = kotlin.math.abs(amount)
    val prefix = if (amount < 0L) "-Rp " else "Rp "
    return when {
        abs >= 1_000_000_000L -> String.format(indonesiaLocale, "%s%.1f M", prefix, abs / 1_000_000_000.0)
        abs >= 1_000_000L -> String.format(indonesiaLocale, "%s%.1f Jt", prefix, abs / 1_000_000.0)
        abs >= 1_000L -> String.format(indonesiaLocale, "%s%.0f Rb", prefix, abs / 1_000.0)
        else -> formatRupiah(amount)
    }
}

fun formatDateShort(millis: Long): String {
    if (millis <= 0L) return "-"
    val sdf = SimpleDateFormat("dd MMM yyyy", indonesiaLocale)
    return sdf.format(Date(millis))
}

fun formatDateTime(millis: Long): String {
    if (millis <= 0L) return "-"
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", indonesiaLocale)
    return sdf.format(Date(millis))
}

fun formatMonthYear(year: Int, month: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val sdf = SimpleDateFormat("MMMM yyyy", indonesiaLocale)
    return sdf.format(cal.time).replaceFirstChar { it.titlecase(indonesiaLocale) }
}

fun daysUntil(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
    val calNow = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val calTarget = Calendar.getInstance().apply {
        timeInMillis = targetMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diff = calTarget.timeInMillis - calNow.timeInMillis
    return kotlin.math.round(diff.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt()
}

fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun endOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

fun dayKey(millis: Long): String {
    if (millis <= 0L) return "0000-00-00"
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date(millis))
}

fun formatDateGroupLabel(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    if (millis <= 0L) return "Tanpa Tanggal"
    return when (daysUntil(millis, nowMillis)) {
        0 -> "Hari Ini"
        -1 -> "Kemarin"
        else -> {
            val sdf = SimpleDateFormat("EEE, dd MMM yyyy", indonesiaLocale)
            sdf.format(Date(millis)).replaceFirstChar { it.titlecase(indonesiaLocale) }
        }
    }
}

