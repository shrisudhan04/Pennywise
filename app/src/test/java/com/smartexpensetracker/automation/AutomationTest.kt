package com.smartexpensetracker.automation

import com.smartexpensetracker.data.BudgetEntity
import com.smartexpensetracker.data.ExpenseEntity
import com.smartexpensetracker.data.RecurringEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AutomationTest {
    private fun date(y: Int, m: Int, d: Int, h: Int = 9): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0, 0) }.timeInMillis

    @Test fun `monthly payments catch up and move to the next due date`() {
        val item = RecurringEntity(id = 7, title = "Netflix", amount = 199.0, category = "Entertainment",
            frequency = "Monthly", nextDate = date(2026, 10, 5))
        val (added, next) = dueRecurringTransactions(item, now = date(2026, 12, 7))
        assertEquals(listOf(date(2026, 10, 5), date(2026, 11, 5), date(2026, 12, 5)), added.map { it.transactionDate })
        assertEquals(date(2027, 1, 5), next)
        assertEquals("recurring-7-${date(2026, 10, 5)}", added.first().smsHash)
    }

    @Test fun `nothing is added before the due date or when auto-add is off`() {
        val item = RecurringEntity(id = 1, title = "Gym", amount = 1000.0, category = "Health", nextDate = date(2026, 12, 20))
        assertTrue(dueRecurringTransactions(item, date(2026, 12, 7)).first.isEmpty())
        val off = item.copy(nextDate = date(2026, 12, 1), autoAdd = false)
        assertTrue(dueRecurringTransactions(off, date(2026, 12, 7)).first.isEmpty())
    }

    @Test fun `weekly and yearly steps`() {
        assertEquals(date(2026, 12, 14), nextDueDate(date(2026, 12, 7), "Weekly"))
        assertEquals(date(2027, 12, 7), nextDueDate(date(2026, 12, 7), "Yearly"))
    }

    private val food = BudgetEntity(id = 1, category = "Food & Dining", amount = 1000.0, monthKey = "2026-12")
    private fun spend(amount: Double, category: String = "Food & Dining") =
        ExpenseEntity(amount = amount, merchant = "x", category = category, transactionType = "EXPENSE")

    @Test fun `budget alerts at 80 and 100 percent, highest only, once`() {
        assertTrue(budgetAlertsDue(listOf(food), listOf(spend(500.0)), emptySet()).isEmpty())
        assertEquals(80, budgetAlertsDue(listOf(food), listOf(spend(850.0)), emptySet()).single().threshold)
        val over = budgetAlertsDue(listOf(food), listOf(spend(600.0), spend(500.0)), emptySet()).single()
        assertEquals(100, over.threshold)
        assertTrue(budgetAlertsDue(listOf(food), listOf(spend(1100.0)), setOf(over.key)).isEmpty())
    }

    @Test fun `overall budget counts every expense`() {
        val overall = food.copy(category = "Overall")
        assertEquals(100, budgetAlertsDue(listOf(overall), listOf(spend(600.0), spend(500.0, "Shopping")), emptySet()).single().threshold)
    }

    @Test fun `monthly summary compares with the month before`() {
        val now = date(2026, 12, 7)
        val rows = listOf(
            spend(300.0).copy(transactionDate = date(2026, 11, 3)),
            spend(700.0, "Shopping").copy(transactionDate = date(2026, 11, 20)),
            spend(500.0).copy(transactionDate = date(2026, 10, 15)),
            ExpenseEntity(amount = 5000.0, merchant = "Salary", transactionType = "INCOME", transactionDate = date(2026, 11, 1))
        )
        val last = summarizeMonth(rows, now, 1)
        assertEquals(1000.0, last.spent, 0.0)
        assertEquals(5000.0, last.income, 0.0)
        assertEquals(100, last.changePercent)
        assertEquals("Shopping", last.topCategories.first().first)
        assertNull(summarizeMonth(rows, now, 2).changePercent)
    }
}
