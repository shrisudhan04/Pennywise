package com.smartexpensetracker.automation

import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartexpensetracker.data.ExpenseDatabase
import com.smartexpensetracker.data.ExpenseEntity
import com.smartexpensetracker.data.buildSplitSummaries
import com.smartexpensetracker.data.suggestSplitPayments
import com.smartexpensetracker.util.money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Work the app does on its own: adding due recurring payments, reminders, budget alerts, the
 * monthly summary and split suggestions. Runs when the app opens, after transactions are added,
 * and once a day in the background ([DailyWorker]).
 */
internal object Automation {
    private const val PREFS = "automation"
    private const val SENT_BUDGET_ALERTS = "sent_budget_alerts"
    private const val SENT_REMINDERS = "sent_recurring_reminders"
    private const val SUMMARY_SENT_FOR = "summary_sent_for"
    private const val DISMISSED_SUGGESTIONS = "dismissed_split_suggestions"
    private const val NOTIFIED_SUGGESTIONS = "notified_split_suggestions"
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Everything, in order. Safe to call often: each step remembers what it already did. */
    suspend fun runAll(context: Context, db: ExpenseDatabase, now: Long = System.currentTimeMillis()) {
        val added = postDueRecurring(context, db, now)
        remindUpcomingRecurring(context, db, now)
        checkBudgets(context, db, now)
        sendMonthlySummary(context, db, now)
        if (added.isNotEmpty()) notifySplitSuggestions(context, db)
    }

    /** After the user or an SMS adds transactions. */
    suspend fun afterTransactionsAdded(context: Context, db: ExpenseDatabase) {
        checkBudgets(context, db, System.currentTimeMillis())
        notifySplitSuggestions(context, db)
    }

    /** Transactions that count in totals: everything except money linked to a split as a repayment. */
    suspend fun counted(db: ExpenseDatabase, start: Long, end: Long): List<ExpenseEntity> {
        val linked = db.splitDao().getPayments().mapNotNull { it.transactionId }.toSet()
        return db.expenseDao().range(start, end).filter { it.id !in linked }
    }

    // ---- Recurring ----------------------------------------------------------------------------

    suspend fun postDueRecurring(context: Context, db: ExpenseDatabase, now: Long): List<ExpenseEntity> {
        val added = mutableListOf<ExpenseEntity>()
        db.recurringDao().getAll().forEach { item ->
            val (due, next) = dueRecurringTransactions(item, now)
            due.forEach { if (db.expenseDao().insert(it) != -1L) added += it }
            if (next != item.nextDate) db.recurringDao().update(item.copy(nextDate = next))
        }
        if (added.isNotEmpty()) {
            val names = added.map { it.merchant }.distinct().joinToString(", ")
            notify(
                context, Channel.Recurring, "recurring-added-$now".hashCode(),
                "Recurring payments added",
                "${added.size} payment(s) added: $names · ₹${money(added.sumOf { it.amount })}",
                page = "Transactions"
            )
        }
        return added
    }

    /** "Netflix ₹199 is due tomorrow": once per payment and due date, within 36 hours of it. */
    suspend fun remindUpcomingRecurring(context: Context, db: ExpenseDatabase, now: Long) {
        val sent = prefs(context).getStringSet(SENT_REMINDERS, emptySet()).orEmpty()
        val due = db.recurringDao().getAll().filter {
            it.reminderEnabled && it.nextDate > now && it.nextDate - now <= REMINDER_WINDOW_MS &&
                    "${it.id}-${it.nextDate}" !in sent
        }
        due.forEach { item ->
            val day = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(item.nextDate))
            val action = if (item.autoAdd) "It will be added automatically." else "Remember to pay it."
            notify(
                context, Channel.Recurring, "reminder-${item.id}-${item.nextDate}".hashCode(),
                "${item.title} ₹${money(item.amount)} due $day", action, page = "Recurring"
            )
        }
        if (due.isNotEmpty()) {
            // Forget reminders for dates already past.
            val kept = (sent + due.map { "${it.id}-${it.nextDate}" })
                .filter { it.substringAfterLast("-").toLongOrNull()?.let { d -> d > now } ?: false }.toSet()
            prefs(context).edit { putStringSet(SENT_REMINDERS, kept) }
        }
    }

    // ---- Budgets ------------------------------------------------------------------------------

    suspend fun checkBudgets(context: Context, db: ExpenseDatabase, now: Long) {
        val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(now))
        val budgets = db.budgetDao().getAll().filter { it.monthKey == monthKey }
        if (budgets.isEmpty()) return
        val (start, end) = monthRange(now, 0)
        val sent = prefs(context).getStringSet(SENT_BUDGET_ALERTS, emptySet()).orEmpty()
        val due = budgetAlertsDue(budgets, counted(db, start, end), sent)
        due.forEach { alert ->
            val title = if (alert.threshold >= 100) "${alert.budget.category} budget used up" else "${alert.budget.category} budget at ${alert.percent}%"
            notify(
                context, Channel.Budgets, alert.key.hashCode(), title,
                "₹${money(alert.spent)} spent of ₹${money(alert.budget.amount)} this month.",
                page = "Budgets"
            )
        }
        if (due.isNotEmpty()) {
            // Keep only this month's keys so the set does not grow forever.
            val kept = (sent + due.map { it.key }).filter { it.startsWith("$monthKey|") }.toSet()
            prefs(context).edit { putStringSet(SENT_BUDGET_ALERTS, kept) }
        }
    }

    // ---- Monthly summary ----------------------------------------------------------------------

    /** Once per month, the first time the app or the daily job runs in a new month. */
    suspend fun sendMonthlySummary(context: Context, db: ExpenseDatabase, now: Long) {
        val (lastStart, lastEnd) = monthRange(now, 1)
        val forMonth = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(lastStart))
        val prefs = prefs(context)
        if (prefs.getString(SUMMARY_SENT_FOR, null) == forMonth) return
        prefs.edit { putString(SUMMARY_SENT_FOR, forMonth) }
        val (prevStart, _) = monthRange(now, 2)
        val rows = counted(db, prevStart, lastEnd)
        if (rows.none { it.transactionDate >= lastStart }) return
        val summary = summarizeMonth(rows, now, 1)
        notify(context, Channel.Summary, "summary-$forMonth".hashCode(), "Your ${summary.label}", summaryText(summary), page = "Analytics")
    }

    fun summaryText(summary: MonthSummary): String = buildString {
        append("Spent ₹${money(summary.spent)}")
        summary.changePercent?.let { change ->
            append(if (change >= 0) " (▲$change%" else " (▼${-change}%")
            append(" vs ${summary.previousLabel.substringBefore(' ')})")
        }
        if (summary.income > 0) append(" · received ₹${money(summary.income)}")
        if (summary.topCategories.isNotEmpty()) {
            append(". Top: ")
            append(summary.topCategories.joinToString(", ") { "${it.first} ₹${money(it.second)}" })
        }
        append('.')
    }

    // ---- Split suggestions --------------------------------------------------------------------

    fun dismissedSuggestions(context: Context): Set<Long> =
        prefs(context).getStringSet(DISMISSED_SUGGESTIONS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun dismissSuggestion(context: Context, transactionId: Long) {
        val current = prefs(context).getStringSet(DISMISSED_SUGGESTIONS, emptySet()).orEmpty()
        prefs(context).edit { putStringSet(DISMISSED_SUGGESTIONS, current + transactionId.toString()) }
    }

    /** Notifies once per income that matches an unpaid share; the app shows it under Splits. */
    suspend fun notifySplitSuggestions(context: Context, db: ExpenseDatabase) {
        val splitDao = db.splitDao()
        val splits = splitDao.getSplits()
        if (splits.isEmpty()) return
        val payments = splitDao.getPayments()
        val recent = db.expenseDao().range(System.currentTimeMillis() - 60 * DAY_MS, Long.MAX_VALUE)
        val sources = splits.mapNotNull { db.expenseDao().getById(it.transactionId) }
        val summaries = buildSplitSummaries(splits, payments, (recent + sources).distinctBy { it.id }, splitDao.getMembers())
        val notified = prefs(context).getStringSet(NOTIFIED_SUGGESTIONS, emptySet()).orEmpty()
        val fresh = suggestSplitPayments(
            summaries, recent, payments.mapNotNull { it.transactionId }.toSet(), dismissedSuggestions(context)
        ).filter { it.transaction.id.toString() !in notified }
        fresh.forEach { s ->
            val who = s.member?.name ?: s.transaction.receiver.ifBlank { s.transaction.merchant }
            notify(
                context, Channel.Splits, "split-suggest-${s.transaction.id}".hashCode(),
                "Payment for ${s.split.split.name}?",
                "₹${money(s.transaction.amount)} from $who matches a share of ${s.split.split.name}. Open Analytics → Splits to add it.",
                page = "Analytics"
            )
        }
        if (fresh.isNotEmpty()) {
            prefs(context).edit { putStringSet(NOTIFIED_SUGGESTIONS, notified + fresh.map { it.transaction.id.toString() }) }
        }
    }

    /** Queues [DailyWorker] once a day; keeps an existing schedule. */
    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DailyWorker.NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build()
        )
    }

    private const val REMINDER_WINDOW_MS = 36L * 60 * 60 * 1000
}

/** The once-a-day background run of [Automation.runAll]. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            Automation.runAll(applicationContext, ExpenseDatabase.get(applicationContext))
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object { const val NAME = "pennywise-daily" }
}
