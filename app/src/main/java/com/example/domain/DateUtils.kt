package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Date and time formatting utilities compatible across Android API 24+ without core library desugaring.
 */
object DateUtils {
    private const val ISO_PATTERN = "yyyy-MM-dd"

    fun todayIsoDate(nowMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(Date(nowMs))
    }

    fun parseIsoDate(isoDate: String): Calendar {
        val cal = Calendar.getInstance()
        val parsed = runCatching {
            SimpleDateFormat(ISO_PATTERN, Locale.US).parse(isoDate)
        }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    fun formatFullHeaderDate(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatHistoryDayTitle(isoDate: String, todayIso: String = todayIsoDate()): String {
        if (isoDate == todayIso) return "Today"
        val yesterdayIso = offsetDays(todayIso, -1)
        if (isoDate == yesterdayIso) return "Yesterday"
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(cal.time)
    }

    fun formatShortDayLabel(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("EEE", Locale.getDefault()).format(cal.time)
    }

    fun formatDayOfMonth(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("d", Locale.getDefault()).format(cal.time)
    }

    fun formatMonthShort(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time)
    }

    fun formatMonthDay(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(cal.time)
    }

    fun offsetDays(isoDate: String, deltaDays: Int): String {
        val cal = parseIsoDate(isoDate)
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
    }

    fun lastNDates(count: Int, endDateIso: String = todayIsoDate()): List<String> {
        val endCal = parseIsoDate(endDateIso)
        return (count - 1 downTo 0).map { offset ->
            val cal = endCal.clone() as Calendar
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
        }
    }

    /**
     * Returns the Monday ISO date for the week containing [isoDate], used as a stable grouping key.
     */
    fun weekStartIso(isoDate: String): String {
        val cal = parseIsoDate(isoDate)
        cal.firstDayOfWeek = Calendar.MONDAY
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysFromMonday = when (dayOfWeek) {
            Calendar.SUNDAY -> 6
            else -> dayOfWeek - Calendar.MONDAY
        }
        cal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
    }

    fun formatWeekRangeLabel(weekStartIso: String): String {
        val startCal = parseIsoDate(weekStartIso)
        val endCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 6) }
        val sameMonth = startCal.get(Calendar.MONTH) == endCal.get(Calendar.MONTH)
        val startFmt = SimpleDateFormat("MMM d", Locale.getDefault()).format(startCal.time)
        val endFmt = if (sameMonth) {
            SimpleDateFormat("d, yyyy", Locale.getDefault()).format(endCal.time)
        } else {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(endCal.time)
        }
        return "$startFmt – $endFmt"
    }

    fun monthKey(isoDate: String): String {
        return if (isoDate.length >= 7) isoDate.substring(0, 7) else isoDate
    }

    fun formatMonthLabel(monthKey: String): String {
        val cal = parseIsoDate("$monthKey-01")
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun formatMonthShortLabel(monthKey: String): String {
        val cal = parseIsoDate("$monthKey-01")
        return SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time)
    }

    fun lastNMonthKeys(count: Int, endDateIso: String = todayIsoDate()): List<String> {
        val cal = parseIsoDate(endDateIso)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        return (count - 1 downTo 0).map { offset ->
            val c = cal.clone() as Calendar
            c.add(Calendar.MONTH, -offset)
            fmt.format(c.time)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0m"
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    fun formatDurationDetailed(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0m 0s"
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
