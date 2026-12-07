package com.smartexpensetracker.automation

import com.smartexpensetracker.data.BudgetEntity
import com.smartexpensetracker.data.ExpenseEntity

internal data class BudgetAlert(val budget: BudgetEntity, val threshold: Int, val spent: Double) {
    /** Remembered once sent, so each threshold is notified once per budget per month. */
    val key: String get() = "${budget.monthKey}|${budget.category}|$threshold"
    val percent: Int get() = if (budget.amount > 0) (spent / budget.amount * 100).toInt() else 0
}

internal val budgetThresholds = listOf(80, 100)

/** Spending this month per budget: its category, or every expense for "Overall". */
internal fun budgetSpending(budget: BudgetEntity, monthExpenses: List<ExpenseEntity>): Double =
    monthExpenses.filter {
        it.transactionType == "EXPENSE" &&
                (budget.category == "Overall" || it.category.equals(budget.category, ignoreCase = true))
    }.sumOf { it.amount }

/**
 * The highest threshold each budget has crossed and not yet been told about. Only the highest:
 * going from 50% to 110% in one go sends "100%", not both.
 */
internal fun budgetAlertsDue(
    budgets: List<BudgetEntity>,
    monthExpenses: List<ExpenseEntity>,
    alreadySent: Set<String>
): List<BudgetAlert> = budgets.mapNotNull { budget ->
    if (budget.amount <= 0) return@mapNotNull null
    val spent = budgetSpending(budget, monthExpenses)
    budgetThresholds.filter { spent >= budget.amount * it / 100.0 }
        .maxOrNull()
        ?.let { BudgetAlert(budget, it, spent) }
        ?.takeIf { it.key !in alreadySent }
}
