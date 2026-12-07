package com.smartexpensetracker.automation

import com.smartexpensetracker.data.ExpenseEntity
import com.smartexpensetracker.data.PartyKind
import com.smartexpensetracker.data.RecurringEntity
import java.util.Calendar

internal val recurringFrequencies = listOf("Weekly", "Monthly", "Yearly")

/** The due date after [date] for a payment repeating at [frequency] (Weekly, Monthly or Yearly). */
internal fun nextDueDate(date: Long, frequency: String): Long = Calendar.getInstance().apply {
    timeInMillis = date
    when (frequency.lowercase()) {
        "weekly" -> add(Calendar.WEEK_OF_YEAR, 1)
        "yearly" -> add(Calendar.YEAR, 1)
        else -> add(Calendar.MONTH, 1)
    }
}.timeInMillis

/**
 * The transactions a recurring payment should have added by [now], and its next due date after
 * them. At most [maxCatchUp] are added at once, so a long-unopened app does not flood the list.
 */
internal fun dueRecurringTransactions(
    item: RecurringEntity,
    now: Long,
    maxCatchUp: Int = 12
): Pair<List<ExpenseEntity>, Long> {
    if (!item.autoAdd) return emptyList<ExpenseEntity>() to item.nextDate
    val added = mutableListOf<ExpenseEntity>()
    var due = item.nextDate
    while (due <= now && added.size < maxCatchUp) {
        added += ExpenseEntity(
            amount = item.amount,
            merchant = item.title,
            receiver = item.title,
            category = item.category,
            transactionType = "EXPENSE",
            paymentMethod = "Recurring",
            transactionDate = due,
            // Unique per payment and due date: running twice never adds it twice.
            smsHash = "recurring-${item.id}-$due",
            notes = "Added automatically from Recurring payments",
            manuallyAdded = true,
            isMerchant = !PartyKind.looksLikePerson(item.title)
        )
        due = nextDueDate(due, item.frequency)
    }
    while (due <= now) due = nextDueDate(due, item.frequency)
    return added to due
}
