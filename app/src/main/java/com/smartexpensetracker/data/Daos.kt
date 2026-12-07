package com.smartexpensetracker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY transactionDate DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    /** One-shot read of every transaction, for bulk updates that must not use a stale UI list. */
    @Query("SELECT * FROM expenses")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(expense: ExpenseEntity): Long

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE expenses SET category = :to WHERE category = :from AND manuallyAdded = 0")
    suspend fun renameSmsCategory(from: String, to: String)

    @Query("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE transactionType='EXPENSE'")
    fun observeExpenseTotal(): Flow<Double>

    @Query("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE transactionType='INCOME'")
    fun observeIncomeTotal(): Flow<Double>

    @Query("SELECT * FROM expenses WHERE transactionDate BETWEEN :start AND :end ORDER BY transactionDate DESC")
    suspend fun range(start: Long, end: Long): List<ExpenseEntity>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY category")
    fun observeBudgets(): Flow<List<BudgetEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity)
    @Query("DELETE FROM budgets WHERE category = :category AND monthKey = :monthKey")
    suspend fun deleteFor(category: String, monthKey: String)
    @Query("DELETE FROM budgets WHERE id=:id")
    suspend fun delete(id: Long)
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring ORDER BY nextDate")
    fun observeRecurring(): Flow<List<RecurringEntity>>
    @Insert
    suspend fun insert(item: RecurringEntity)
    @Query("UPDATE recurring SET category = :to WHERE category = :from")
    suspend fun renameCategory(from: String, to: String)
    @Query("DELETE FROM recurring WHERE id=:id")
    suspend fun delete(id: Long)
}

@Dao
interface SplitDao {
    @Query("SELECT * FROM splits ORDER BY createdAt DESC")
    fun observeSplits(): Flow<List<SplitEntity>>

    @Query("SELECT * FROM split_payments ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<SplitPaymentEntity>>

    @Query("SELECT * FROM splits WHERE transactionId = :transactionId")
    suspend fun splitForTransaction(transactionId: Long): SplitEntity?

    @Insert
    suspend fun insertSplit(split: SplitEntity): Long

    @Update
    suspend fun updateSplit(split: SplitEntity)

    /** Creates or updates the split of a transaction, keeping its id so payments stay attached. */
    @Transaction
    suspend fun saveSplit(transactionId: Long, name: String, peopleCount: Int, totalAmount: Double) {
        val existing = splitForTransaction(transactionId)
        if (existing == null) {
            insertSplit(SplitEntity(transactionId = transactionId, name = name, peopleCount = peopleCount, totalAmount = totalAmount))
        } else {
            updateSplit(existing.copy(name = name, peopleCount = peopleCount, totalAmount = totalAmount))
        }
    }

    /** IGNORE: a transaction can pay into one split only (unique transactionId); returns -1 if already linked. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPayment(payment: SplitPaymentEntity): Long

    @Query("DELETE FROM split_payments WHERE id = :paymentId")
    suspend fun deletePayment(paymentId: Long)

    @Query("DELETE FROM split_payments WHERE splitId = :splitId")
    suspend fun deletePaymentsOfSplit(splitId: Long)

    @Query("DELETE FROM splits WHERE id = :splitId")
    suspend fun deleteSplitRow(splitId: Long)

    @Query("DELETE FROM split_payments WHERE transactionId = :transactionId")
    suspend fun deletePaymentForTransaction(transactionId: Long)

    /** Removes a split and its payments; linked transactions count in totals again. */
    @Transaction
    suspend fun deleteSplit(splitId: Long) {
        deletePaymentsOfSplit(splitId)
        deleteSplitRow(splitId)
    }

    /** Clean-up when a transaction is deleted: its own split, or its link as a payment. */
    @Transaction
    suspend fun detachTransaction(transactionId: Long) {
        splitForTransaction(transactionId)?.let { deleteSplit(it.id) }
        deletePaymentForTransaction(transactionId)
    }

    @Query("DELETE FROM split_payments")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM splits")
    suspend fun deleteAllSplits()
}
