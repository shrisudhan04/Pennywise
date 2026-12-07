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
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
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
    val goals = db.goalDao().observe().state()

    var page by mutableStateOf("Home")
    val editor = TransactionEditorState()
    private val dismissed = MutableStateFlow(Automation.dismissedSuggestions(application))
    val dismissedSuggestions: Set<Long> get() = dismissed.value

    init {
        // Category pickers and icons read the user's own categories from here.
        viewModelScope.launch { db.customCategoryDao().observe().collect { CustomCategories.items = it } }
    }

    /**
     * Splits, totals and suggestions, worked out on a background thread whenever the data changes,
     * so screens only display them.
     */
    val overview: StateFlow<Overview> =
        combine(combine(transactions, splits, splitPayments, splitMembers, splitBills, ::OverviewInputs), dismissed) { input, dismissedIds ->
            Overview.of(input, dismissedIds)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Overview.EMPTY)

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

    /** Deletes transactions and returns what is needed to put them back (Undo). */
    suspend fun deleteTransactions(ids: Collection<Long>): DeleteUndo {
        val rows = ids.mapNotNull { dao.getById(it) }
        val bills = splitDao.getBills()
        val undo = DeleteUndo(
            expenses = rows,
            splits = splitDao.getSplits(), members = splitDao.getMembers(), bills = bills, payments = splitDao.getPayments(),
            // Removing a spend from a split changes the others' shares; keep their amounts too.
            amounts = (bills.map { it.transactionId } + splitDao.getSplits().map { it.transactionId })
                .distinct().mapNotNull { id -> dao.getById(id)?.let { id to it.amount } }.toMap(),
            smsHashes = rows.filter { it.isFromSms }.map { it.smsHash }
        )
        db.withTransaction {
            rows.forEach { row ->
                splitDao.detachTransaction(row.id)
                dao.delete(row.id)
            }
        }
        undo.smsHashes.forEach { DeletedSmsStore.remember(context, it) }
        return undo
    }

    /** Puts deleted transactions back, with the splits exactly as they were. */
    suspend fun undoDelete(undo: DeleteUndo) {
        db.withTransaction {
            dao.insertAll(undo.expenses)
            splitDao.deleteEverything()
            splitDao.insertSplits(undo.splits)
            splitDao.insertMembers(undo.members)
            splitDao.insertBills(undo.bills)
            splitDao.insertPayments(undo.payments)
            undo.amounts.forEach { (id, amount) -> splitDao.setTransactionAmount(id, amount) }
        }
        DeletedSmsStore.forget(context, undo.smsHashes)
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

    /** Deletes a split; its spends get their full amounts back and linked payments count again. */
    suspend fun deleteSplit(split: SplitSummary): String {
        splitDao.deleteSplit(split.split.id)
        // The first spend keeps only the user's share until it is given its full bill again.
        val first = split.bills.firstOrNull { it.transactionId == split.split.transactionId }
        splitDao.setTransactionAmount(split.split.transactionId, first?.fullAmount ?: split.split.totalAmount)
        return "Split \"${split.split.name}\" deleted"
    }

    /** New people and shares for a split (its bill stays the same). */
    suspend fun updateSplitPeople(split: SplitSummary, members: List<MemberDraft>): String {
        splitDao.updatePeople(split.split.id, members)
        return "${split.split.name}: ${members.size} people saved"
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
        dismissed.value = dismissed.value + suggestion.transaction.id
    }

    // ---- Goals and categories -----------------------------------------------------------------

    suspend fun saveGoal(goal: GoalEntity) = db.goalDao().insert(goal)

    suspend fun deleteGoal(goal: GoalEntity) = db.goalDao().delete(goal.id)

    suspend fun saveCategory(category: CustomCategoryEntity) = db.customCategoryDao().insert(category)

    /** Removes a category the user added. Transactions keep the name; it shows with the default icon. */
    suspend fun deleteCategory(name: String) = db.customCategoryDao().delete(name)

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
        dismissed.value = Automation.dismissedSuggestions(context)
    }
}

internal data class OverviewInputs(
    val transactions: List<ExpenseEntity>,
    val splits: List<SplitEntity>,
    val payments: List<SplitPaymentEntity>,
    val members: List<SplitMemberEntity>,
    val bills: List<SplitBillEntity>
)

/** Everything derived from the data that several screens show. */
internal data class Overview(
    val splitSummaries: List<SplitSummary>,
    /** Incomes linked to a split as repayments: shown struck out, never counted in totals. */
    val splitPaymentTransactionIds: Set<Long>,
    val counted: List<ExpenseEntity>,
    val suggestions: List<SplitSuggestion>,
    val settleUp: List<PersonBalance>,
    val income: Double,
    val expenses: Double
) {
    companion object {
        val EMPTY = Overview(emptyList(), emptySet(), emptyList(), emptyList(), emptyList(), 0.0, 0.0)

        fun of(i: OverviewInputs, dismissed: Set<Long>): Overview {
            val summaries = buildSplitSummaries(i.splits, i.payments, i.transactions, i.members, i.bills)
            val paymentIds = i.payments.mapNotNull { it.transactionId }.toSet()
            val counted = i.transactions.filter { it.id !in paymentIds }
            return Overview(
                splitSummaries = summaries,
                splitPaymentTransactionIds = paymentIds,
                counted = counted,
                suggestions = suggestSplitPayments(summaries, i.transactions, paymentIds, dismissed),
                settleUp = settleUpByPerson(summaries),
                income = counted.filter { it.transactionType == "INCOME" }.sumOf { it.amount },
                expenses = counted.filter { it.transactionType == "EXPENSE" }.sumOf { it.amount }
            )
        }
    }
}

/** What a delete removed, to put back if the user taps Undo. */
internal class DeleteUndo(
    val expenses: List<ExpenseEntity>,
    val splits: List<SplitEntity>,
    val members: List<SplitMemberEntity>,
    val bills: List<SplitBillEntity>,
    val payments: List<SplitPaymentEntity>,
    val amounts: Map<Long, Double>,
    val smsHashes: List<String>
) {
    val count: Int get() = expenses.size
}
