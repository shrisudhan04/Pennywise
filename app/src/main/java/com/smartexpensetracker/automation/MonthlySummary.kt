package com.smartexpensetracker.automation

import com.smartexpensetracker.data.ExpenseEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class MonthSummary(
    val label: String,
    val spent: Double,
    val income: Double,
    val topCategories: List<Pair<String, Double>>,
    val previousLabel: String,
    val previousSpent: Double,
    val transactionCount: Int
) {
    /** Change in spending against the month before, or null when there is nothing to compare. */
    val changePercent: Int? get() = if (previousSpent > 0) ((spent - previousSpent) / previousSpent * 100).toInt() else null
}

/** [start, end) of the month [monthsBack] before the one containing [now]. */
internal fun monthRange(now: Long, monthsBack: Int): Pair<Long, Long> {
    val start = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, -monthsBack)
    }
    val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
    return start.timeInMillis to end.timeInMillis
}

internal fun monthLabel(start: Long): String = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(start))

/**
 * Summary of the month [monthsBack] before [now] (0 = this month so far, 1 = last month),
 * compared with the month before it. [counted] must already leave out split repayments.
 */
internal fun summarizeMonth(counted: List<ExpenseEntity>, now: Long, monthsBack: Int): MonthSummary {
    val (start, end) = monthRange(now, monthsBack)
    val (prevStart, prevEnd) = monthRange(now, monthsBack + 1)
    val inMonth = counted.filter { it.transactionDate in start until end }
    val expenses = inMonth.filter { it.transactionType == "EXPENSE" }
    return MonthSummary(
        label = monthLabel(start),
        spent = expenses.sumOf { it.amount },
        income = inMonth.filter { it.transactionType == "INCOME" }.sumOf { it.amount },
        topCategories = expenses.groupBy { it.category }
            .map { (category, rows) -> category to rows.sumOf { it.amount } }
            .sortedByDescending { it.second }
            .take(3),
        previousLabel = monthLabel(prevStart),
        previousSpent = counted.filter {
            it.transactionType == "EXPENSE" && it.transactionDate in prevStart until prevEnd
        }.sumOf { it.amount },
        transactionCount = inMonth.size
    )
}
