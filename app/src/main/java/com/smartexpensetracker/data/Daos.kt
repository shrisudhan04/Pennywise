package com.smartexpensetracker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY transactionDate DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    /**
     * Transactions in [start, end) matching [query] (blank = all), filtered by the database using
     * the transactionDate index, so the Transactions list does not scan every row in memory.
     */
    @Query(
        """SELECT * FROM expenses
           WHERE transactionDate >= :start AND transactionDate < :end
             AND (:query = '' OR merchant LIKE '%' || :query || '%' OR receiver LIKE '%' || :query || '%'
                  OR category LIKE '%' || :query || '%' OR bankName LIKE '%' || :query || '%'
                  OR paymentMethod LIKE '%' || :query || '%' OR transactionType LIKE '%' || :query || '%'
                  OR printf('%.2f', amount) LIKE '%' || :query || '%')
           ORDER BY transactionDate DESC"""
    )
    fun observeFiltered(start: Long, end: Long, query: String): Flow<List<ExpenseEntity>>

    /** One-shot read of every transaction, for bulk updates that must not use a stale UI list. */
    @Query("SELECT * FROM expenses")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(expenses: List<ExpenseEntity>)

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Query("UPDATE expenses SET isMerchant = :isMerchant WHERE id = :id")
    suspend fun setMerchantFlag(id: Long, isMerchant: Boolean)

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

    @Query("SELECT * FROM expenses WHERE transactionDate >= :start AND transactionDate < :end ORDER BY transactionDate DESC")
    suspend fun range(start: Long, end: Long): List<ExpenseEntity>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY category")
    fun observeBudgets(): Flow<List<BudgetEntity>>
    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<BudgetEntity>)
    @Query("DELETE FROM budgets WHERE category = :category AND monthKey = :monthKey")
    suspend fun deleteFor(category: String, monthKey: String)
    @Query("DELETE FROM budgets WHERE id=:id")
    suspend fun delete(id: Long)
    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring ORDER BY nextDate")
    fun observeRecurring(): Flow<List<RecurringEntity>>
    @Query("SELECT * FROM recurring")
    suspend fun getAll(): List<RecurringEntity>
    @Insert
    suspend fun insert(item: RecurringEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<RecurringEntity>)
    @Update
    suspend fun update(item: RecurringEntity)
    @Query("UPDATE recurring SET category = :to WHERE category = :from")
    suspend fun renameCategory(from: String, to: String)
    @Query("DELETE FROM recurring WHERE id=:id")
    suspend fun delete(id: Long)
    @Query("DELETE FROM recurring")
    suspend fun deleteAll()
}

@Dao
interface SplitDao {
    @Query("SELECT * FROM splits ORDER BY createdAt DESC")
    fun observeSplits(): Flow<List<SplitEntity>>

    @Query("SELECT * FROM split_payments ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<SplitPaymentEntity>>

    @Query("SELECT * FROM split_members ORDER BY splitId, position")
    fun observeMembers(): Flow<List<SplitMemberEntity>>

    @Query("SELECT * FROM splits")
    suspend fun getSplits(): List<SplitEntity>

    @Query("SELECT * FROM split_payments")
    suspend fun getPayments(): List<SplitPaymentEntity>

    @Query("SELECT * FROM split_members")
    suspend fun getMembers(): List<SplitMemberEntity>

    @Query("SELECT * FROM split_members WHERE splitId = :splitId ORDER BY position")
    suspend fun membersOf(splitId: Long): List<SplitMemberEntity>

    @Query("SELECT * FROM splits WHERE transactionId = :transactionId")
    suspend fun splitForTransaction(transactionId: Long): SplitEntity?

    @Insert
    suspend fun insertSplit(split: SplitEntity): Long

    @Update
    suspend fun updateSplit(split: SplitEntity)

    @Insert
    suspend fun insertMember(member: SplitMemberEntity): Long

    @Update
    suspend fun updateMember(member: SplitMemberEntity)

    @Query("DELETE FROM split_members WHERE id = :memberId")
    suspend fun deleteMember(memberId: Long)

    @Query("UPDATE split_payments SET memberId = NULL WHERE memberId = :memberId")
    suspend fun unlinkMember(memberId: Long)

    @Query("DELETE FROM split_members WHERE splitId = :splitId")
    suspend fun deleteMembersOfSplit(splitId: Long)

    /**
     * Creates or updates the split of a transaction with its people and shares. The split keeps
     * its id, and people are updated by position, so payments already linked to them stay linked.
     */
    @Transaction
    suspend fun saveSplit(transactionId: Long, name: String, totalAmount: Double, members: List<MemberDraft>): Long {
        val existing = splitForTransaction(transactionId)
        val splitId = if (existing == null) {
            insertSplit(SplitEntity(transactionId = transactionId, name = name, peopleCount = members.size, totalAmount = totalAmount))
        } else {
            updateSplit(existing.copy(name = name, peopleCount = members.size, totalAmount = totalAmount))
            existing.id
        }
        val saved = membersOf(splitId)
        members.forEachIndexed { i, draft ->
            val row = SplitMemberEntity(splitId = splitId, name = draft.name, share = draft.share, isMe = i == 0, position = i)
            val old = saved.getOrNull(i)
            if (old == null) insertMember(row) else updateMember(row.copy(id = old.id))
        }
        saved.drop(members.size).forEach {
            unlinkMember(it.id)
            deleteMember(it.id)
        }
        return splitId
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

    /** Removes a split, its people and its payments; linked transactions count in totals again. */
    @Transaction
    suspend fun deleteSplit(splitId: Long) {
        deletePaymentsOfSplit(splitId)
        deleteMembersOfSplit(splitId)
        deleteSplitRow(splitId)
    }

    /** Clean-up when a transaction is deleted: its own split, or its link as a payment. */
    @Transaction
    suspend fun detachTransaction(transactionId: Long) {
        splitForTransaction(transactionId)?.let { deleteSplit(it.id) }
        deletePaymentForTransaction(transactionId)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplits(items: List<SplitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(items: List<SplitPaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(items: List<SplitMemberEntity>)

    @Query("DELETE FROM split_payments")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM split_members")
    suspend fun deleteAllMembers()

    @Query("DELETE FROM splits")
    suspend fun deleteAllSplits()

    @Transaction
    suspend fun deleteEverything() {
        deleteAllPayments()
        deleteAllMembers()
        deleteAllSplits()
    }
}
