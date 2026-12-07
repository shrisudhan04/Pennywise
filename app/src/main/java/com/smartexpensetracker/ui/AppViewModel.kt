package com.smartexpensetracker.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartexpensetracker.automation.Automation
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.editor.TransactionEditorState
import com.smartexpensetracker.ui.editor.save
import com.smartexpensetracker.ui.splits.addTransactionsToSplit
import com.smartexpensetracker.util.money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App state and every action that writes data. The screens only display what this holds and call
 * its functions; it survives rotation, and the database work no longer lives in the UI code.
 * Functions that report back return the message to show.
 */
internal class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    val db: ExpenseDatabase = ExpenseDatabase.get(application)
    private val dao = db.expenseDao()
    private val budgetDao = db.budgetDao()
    private val recurringDao = db.recurringDao()
    private val splitDao = db.splitDao()

    private fun <T> Flow<List<T>>.state(): StateFlow<List<T>> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transactions = dao.observeExpenses().state()
    val budgets = budgetDao.observeBudgets().state()
    val recurring = recurringDao.observeRecurring().state()
    val splits = splitDao.observeSplits().state()
    val splitPayments = splitDao.observePayments().state()
    val splitMembers = splitDao.observeMembers().state()
    val splitBills = splitDao.observeBills().state()

    var page by mutableStateOf("Home")
    val editor = TransactionEditorState()
    var dismissedSuggestions by mutableStateOf(Automation.dismissedSuggestions(application))
        private set

    /** The Transactions list for a date range and search, filtered by the database. */
    fun filteredTransactions(start: Long, end: Long, query: String): Flow<List<ExpenseEntity>> =
        dao.observeFiltered(start, end, query.trim())

    // ---- Editor -------------------------------------------------------------------------------

    fun openAdd(type: String = "EXPENSE") = editor.openAdd(type)

    fun openEdit(item: ExpenseEntity) {
        val bill = splitBills.value.firstOrNull { it.transactionId == item.id }
        val split = splits.value.firstOrNull { it.id == bill?.splitId } ?: splits.value.firstOrNull { it.transactionId == item.id }
        val members = split?.let { s -> splitMembers.value.filter { it.splitId == s.id } }.orEmpty()
        val linked = splitPayments.value.firstOrNull { it.transactionId == item.id }
        val spends = split?.let { s -> splitBills.value.count { it.splitId == s.id }.coerceAtLeast(1) } ?: 0
        editor.openEdit(item, split, members, linked, spends, bill?.fullAmount ?: split?.totalAmount)
    }

    /** Takes a spend out of its split; it gets its full amount back. */
    suspend fun removeSpendFromSplit(transactionId: Long): String {
        splitDao.removeSpend(transactionId, restoreAmount = true)
        editor.visible = false
        return "Removed from the split; the spend shows its full amount again"
    }

    /** Null when saved; otherwise the message to show (the pop-up stays open on an error). */
    suspend fun saveEditor(): List<String> {
        val result = editor.save(context, db)
        if (result.error != null) return listOf(result.error)
        Automation.afterTransactionsAdded(context, db)
        return result.messages
    }

    // ---- Transactions -------------------------------------------------------------------------

    suspend fun deleteTransaction(id: Long) {
        dao.getById(id)?.takeIf { it.isFromSms }?.let { DeletedSmsStore.remember(context, it.smsHash) }
        splitDao.detachTransaction(id)
        dao.delete(id)
    }

    suspend fun deleteAllTransactions() {
        dao.deleteAll()
        splitDao.deleteEverything()
        DeletedSmsStore.clear(context)
    }

    /** Adds reviewed SMS transactions; returns how many were new. */
    suspend fun addTransactions(items: List<ExpenseEntity>): Int {
        val saved = items.count { dao.insert(it) != -1L }
        if (saved > 0) Automation.afterTransactionsAdded(context, db)
        return saved
    }

    suspend fun groupMerchants(merchantNames: Collection<String>, category: String) {
        merchantNames.forEach { MerchantRules.saveCategory(context, it, category) }
        val keys = merchantNames.map { MerchantRules.normalize(it) }.toSet()
        // Fresh rows, not the on-screen list, so a concurrent edit is not overwritten.
        dao.getAll().filter { MerchantRules.normalize(it.merchant) in keys && it.category != category }
            .forEach { dao.update(it.copy(category = category)) }
    }

    // ---- Splits -------------------------------------------------------------------------------

    suspend fun addToSplit(split: SplitSummary, selected: List<ExpenseEntity>, memberId: Long?, all: List<SplitSummary>): String =
        addTransactionsToSplit(splitDao, split, selected, all, memberId)

    /**
     * Splits selected spends: a new split from them, or added to [existing]. Spends already in a
     * split, or linked to one as a payment, are skipped.
     */
    suspend fun splitSpends(selected: List<ExpenseEntity>, existing: SplitSummary?, name: String, people: Int, names: List<String>): String {
        val bills = splitDao.getBills().map { it.transactionId }.toSet() + splitDao.getSplits().map { it.transactionId }
        val linked = splitDao.getPayments().mapNotNull { it.transactionId }.toSet()
        val eligible = selected.filter { it.transactionType == "EXPENSE" && it.id !in bills && it.id !in linked }
        val skipped = selected.size - eligible.size
        if (eligible.isEmpty()) return "These spends are already in a split"
        val spends = eligible.sortedBy { it.transactionDate }.map { it.id to it.amount }
        val total = spends.sumOf { it.second }
        val message = if (existing == null) {
            splitDao.createSplitFromSpends(name, equalMemberDrafts(total, people, names), spends)
            "Split \"$name\" created from ${eligible.size} spend(s), ₹${money(total)}"
        } else {
            splitDao.addSpendsToSplit(existing.split.id, spends)
            "${eligible.size} spend(s) added to ${existing.split.name}"
        }
        return if (skipped > 0) "$message · $skipped already in a split" else message
    }

    suspend fun addSplitPayment(split: SplitSummary, memberId: Long?, amount: Double): String {
        val who = split.members.firstOrNull { it.member.id == memberId }?.member?.name
        splitDao.insertPayment(
            SplitPaymentEntity(splitId = split.split.id, amount = amount, note = who ?: "Recorded manually", memberId = memberId)
        )
        return "Payment of ₹${money(amount)}${who?.let { " from $it" } ?: ""} added to ${split.split.name}"
    }

    suspend fun markPaid(split: SplitSummary, member: SplitMemberEntity): String = addSplitPayment(split, member.id, member.share)

    suspend fun removeSplitPayment(payment: SplitPaymentEntity) = splitDao.deletePayment(payment.id)

    suspend fun acceptSuggestion(suggestion: SplitSuggestion): String =
        addTransactionsToSplit(splitDao, suggestion.split, listOf(suggestion.transaction), emptyList(), suggestion.member?.id)

    fun dismissSuggestion(suggestion: SplitSuggestion) {
        Automation.dismissSuggestion(context, suggestion.transaction.id)
        dismissedSuggestions = dismissedSuggestions + suggestion.transaction.id
    }

    // ---- Budgets and recurring ----------------------------------------------------------------

    suspend fun saveBudget(category: String, amount: Double) {
        val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        // One budget per category per month: a new amount replaces the old one.
        budgetDao.deleteFor(category, month)
        budgetDao.insert(BudgetEntity(category = category, amount = amount, monthKey = month))
        Automation.checkBudgets(context, db, System.currentTimeMillis())
    }

    suspend fun deleteBudget(id: Long) = budgetDao.delete(id)

    suspend fun saveRecurring(item: RecurringEntity): String {
        recurringDao.insert(item)
        val added = Automation.postDueRecurring(context, db, System.currentTimeMillis())
        if (added.isNotEmpty()) Automation.afterTransactionsAdded(context, db)
        return if (added.isEmpty()) "${item.title} added" else "${item.title} added, and ${added.size} due payment(s) recorded"
    }

    suspend fun updateRecurring(item: RecurringEntity) = recurringDao.update(item)

    suspend fun deleteRecurring(id: Long) = recurringDao.delete(id)

    // ---- Backup -------------------------------------------------------------------------------

    suspend fun backup(): Pair<String, Backup.Counts> = Backup.export(context, db)

    suspend fun restore(text: String): Backup.Counts = Backup.restore(context, db, text).also {
        dismissedSuggestions = Automation.dismissedSuggestions(context)
    }
}
