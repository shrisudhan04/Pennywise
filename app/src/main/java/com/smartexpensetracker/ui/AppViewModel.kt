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
        val split = splits.value.firstOrNull { it.transactionId == item.id }
        val members = split?.let { s -> splitMembers.value.filter { it.splitId == s.id } }.orEmpty()
        val linked = splitPayments.value.firstOrNull { it.transactionId == item.id }
        editor.openEdit(item, split, members, linked)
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
