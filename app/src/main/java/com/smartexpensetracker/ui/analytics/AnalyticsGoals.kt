package com.smartexpensetracker.ui.analytics

import com.smartexpensetracker.data.GoalEntity

/** A spending goal; stored in the database (table "goals") since version 6. */
internal typealias AnalyticsGoal = GoalEntity

internal fun analyticsGoalRange(cadence: String, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val start = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
        when (cadence) {
            "Daily" -> Unit
            "Weekly" -> {
                val day = get(java.util.Calendar.DAY_OF_WEEK)
                val diff = (day - java.util.Calendar.MONDAY + 7) % 7
                add(java.util.Calendar.DAY_OF_MONTH, -diff)
            }
            else -> set(java.util.Calendar.DAY_OF_MONTH, 1)
        }
    }
    val end = (start.clone() as java.util.Calendar).apply {
        when (cadence) {
            "Daily" -> add(java.util.Calendar.DAY_OF_MONTH, 1)
            "Weekly" -> add(java.util.Calendar.DAY_OF_MONTH, 7)
            else -> add(java.util.Calendar.MONTH, 1)
        }
    }
    return start.timeInMillis to end.timeInMillis
}

