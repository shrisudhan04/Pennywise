package com.smartexpensetracker.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Material3's DatePicker returns the chosen day as UTC-midnight millis. Transactions are stored
 * in device-local time, so a picked day must be converted before it is compared or displayed.
 */

/** Formats a DatePicker value as the calendar day the user picked. */
internal fun formatPickerDate(dateMillis: Long, pattern: String = "dd MMM yyyy"): String {
    return SimpleDateFormat(pattern, Locale.getDefault()).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }.format(Date(dateMillis))
}

/** Local-time midnight at the start of the picked day. */
internal fun pickerDateStartLocalMillis(dateMillis: Long): Long {
    val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = dateMillis
    }
    return java.util.Calendar.getInstance().apply {
        clear()
        set(
            utc.get(java.util.Calendar.YEAR),
            utc.get(java.util.Calendar.MONTH),
            utc.get(java.util.Calendar.DAY_OF_MONTH),
            0, 0, 0
        )
    }.timeInMillis
}

/** Local-time midnight at the start of the day after the picked day (exclusive range end). */
internal fun pickerDateEndExclusiveLocalMillis(dateMillis: Long): Long {
    return java.util.Calendar.getInstance().apply {
        timeInMillis = pickerDateStartLocalMillis(dateMillis)
        add(java.util.Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
}

/** Today's date as the DatePicker represents it (UTC midnight of the local calendar day). */
internal fun todayAsPickerMillis(): Long {
    val local = java.util.Calendar.getInstance()
    return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(java.util.Calendar.YEAR), local.get(java.util.Calendar.MONTH), local.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

/** Start of the current local calendar month, and of the next one (exclusive end). */
internal fun currentMonthRangeLocalMillis(now: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val start = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.DAY_OF_MONTH, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    val end = (start.clone() as java.util.Calendar).apply { add(java.util.Calendar.MONTH, 1) }
    return start.timeInMillis to end.timeInMillis
}
