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

    @Query("SELECT * FROM split_bills ORDER BY splitId, id")
    fun observeBills(): Flow<List<SplitBillEntity>>

    @Query("SELECT * FROM split_bills")
    suspend fun getBills(): List<SplitBillEntity>

    @Query("SELECT * FROM split_bills WHERE splitId = :splitId ORDER BY id")
    suspend fun billsOf(splitId: Long): List<SplitBillEntity>

    @Query("SELECT * FROM split_bills WHERE transactionId = :transactionId")
    suspend fun billForTransaction(transactionId: Long): SplitBillEntity?

    @Insert
    suspend fun insertBill(bill: SplitBillEntity): Long

    @Update
    suspend fun updateBill(bill: SplitBillEntity)

    @Query("DELETE FROM split_bills WHERE id = :billId")
    suspend fun deleteBill(billId: Long)

    @Query("DELETE FROM split_bills WHERE splitId = :splitId")
    suspend fun deleteBillsOfSplit(splitId: Long)

    @Query("SELECT * FROM splits WHERE id = :splitId")
    suspend fun getSplit(splitId: Long): SplitEntity?

    /** A spend in a split keeps only the user's part; this sets or restores it. */
    @Query("UPDATE expenses SET amount = :amount WHERE id = :transactionId")
    suspend fun setTransactionAmount(transactionId: Long, amount: Double)

    @Query("SELECT * FROM splits")
    suspend fun getSplits(): List<SplitEntity>

    @Query("SELECT * FROM split_payments")
    suspend fun getPayments(): List<SplitPaymentEntity>

    @Query("SELECT * FROM split_members")
    suspend fun getMembers(): List<SplitMemberEntity>

    @Query("SELECT * FROM split_members WHERE splitId = :splitId ORDER BY position")
    suspend fun membersOf(splitId: Long): List<SplitMemberEntity>

    /** The split a spend belongs to (as its first spend or an added one). */
    @Query(
        """SELECT * FROM splits WHERE transactionId = :transactionId
           OR id IN (SELECT splitId FROM split_bills WHERE transactionId = :transactionId) LIMIT 1"""
    )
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
        val bill = billForTransaction(transactionId)
        if (bill == null) insertBill(SplitBillEntity(splitId = splitId, transactionId = transactionId, fullAmount = totalAmount))
        else updateBill(bill.copy(fullAmount = totalAmount))
        return splitId
    }

    /**
     * A new split made of several spends ([spends]: transaction id to full amount). The bill is
     * their total; each spend keeps only the user's part. Returns the split id.
     */
    @Transaction
    suspend fun createSplitFromSpends(name: String, members: List<MemberDraft>, spends: List<Pair<Long, Double>>): Long {
        val total = spends.sumOf { it.second }
        val splitId = insertSplit(
            SplitEntity(transactionId = spends.first().first, name = name, peopleCount = members.size, totalAmount = total)
        )
        members.forEachIndexed { i, d ->
            insertMember(SplitMemberEntity(splitId = splitId, name = d.name, share = d.share, isMe = i == 0, position = i))
        }
        val mine = members.first().share
        spends.forEach { (id, full) ->
            insertBill(SplitBillEntity(splitId = splitId, transactionId = id, fullAmount = full))
            setTransactionAmount(id, myPartOf(full, mine, total))
        }
        return splitId
    }

    /** Adds spends to a split: the bill grows and everyone's share grows in proportion. */
    @Transaction
    suspend fun addSpendsToSplit(splitId: Long, spends: List<Pair<Long, Double>>) {
        val split = getSplit(splitId) ?: return
        val newTotal = split.totalAmount + spends.sumOf { it.second }
        val members = membersOf(splitId).ifEmpty {
            defaultMembers(split).map { it.copy(id = 0) }.onEach { insertMember(it) }
            membersOf(splitId)
        }
        val scaled = scaleShares(members, split.totalAmount, newTotal)
        scaled.forEach { updateMember(it) }
        updateSplit(split.copy(totalAmount = newTotal))
        if (billForTransaction(split.transactionId) == null) {
            insertBill(SplitBillEntity(splitId = splitId, transactionId = split.transactionId, fullAmount = split.totalAmount))
        }
        val mine = scaled.firstOrNull { it.isMe }?.share ?: shareOf(newTotal, split.peopleCount)
        spends.forEach { (id, full) ->
            insertBill(SplitBillEntity(splitId = splitId, transactionId = id, fullAmount = full))
            setTransactionAmount(id, myPartOf(full, mine, newTotal))
        }
    }

    /**
     * Takes one spend out of its split. With [restoreAmount] it gets its full amount back. The last
     * spend out removes the split.
     */
    @Transaction
    suspend fun removeSpend(transactionId: Long, restoreAmount: Boolean) {
        val split = splitForTransaction(transactionId) ?: return
        val bills = billsOf(split.id)
        val bill = bills.firstOrNull { it.transactionId == transactionId }
            ?: SplitBillEntity(splitId = split.id, transactionId = transactionId, fullAmount = split.totalAmount)
        val rest = bills.filter { it.transactionId != transactionId }
        if (rest.isEmpty()) {
            deleteSplit(split.id)
            if (restoreAmount) setTransactionAmount(transactionId, bill.fullAmount)
            return
        }
        val newTotal = split.totalAmount - bill.fullAmount
        scaleShares(membersOf(split.id), split.totalAmount, newTotal).forEach { updateMember(it) }
        updateSplit(split.copy(totalAmount = newTotal, transactionId = if (split.transactionId == transactionId) rest.first().transactionId else split.transactionId))
        if (bill.id > 0) deleteBill(bill.id)
        if (restoreAmount) setTransactionAmount(transactionId, bill.fullAmount)
    }

    /**
     * Changes who is in a split and their shares; the bill stays the same. Each spend's amount is
     * set again to the user's new part. People are updated by position, so payment links stay.
     */
    @Transaction
    suspend fun updatePeople(splitId: Long, members: List<MemberDraft>) {
        val split = getSplit(splitId) ?: return
        updateSplit(split.copy(peopleCount = members.size))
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
        val mine = members.first().share
        val bills = billsOf(splitId).ifEmpty { listOf(SplitBillEntity(splitId = splitId, transactionId = split.transactionId, fullAmount = split.totalAmount)) }
        bills.forEach { setTransactionAmount(it.transactionId, myPartOf(it.fullAmount, mine, split.totalAmount)) }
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

    /**
     * Removes a split, its people and its payments; linked transactions count in totals again, and
     * spends added to it get their full amounts back.
     */
    @Transaction
    suspend fun deleteSplit(splitId: Long) {
        val split = getSplit(splitId)
        billsOf(splitId).filter { it.transactionId != split?.transactionId }
            .forEach { setTransactionAmount(it.transactionId, it.fullAmount) }
        deletePaymentsOfSplit(splitId)
        deleteMembersOfSplit(splitId)
        deleteBillsOfSplit(splitId)
        deleteSplitRow(splitId)
    }

    /** Clean-up when a transaction is deleted: its own split, or its link as a payment. */
    @Transaction
    suspend fun detachTransaction(transactionId: Long) {
        removeSpend(transactionId, restoreAmount = false)
        deletePaymentForTransaction(transactionId)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplits(items: List<SplitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(items: List<SplitPaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(items: List<SplitMemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBills(items: List<SplitBillEntity>)

    @Query("DELETE FROM split_bills")
    suspend fun deleteAllBills()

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
        deleteAllBills()
        deleteAllSplits()
    }
}
