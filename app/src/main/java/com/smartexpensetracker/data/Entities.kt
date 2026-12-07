package com.smartexpensetracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["smsHash"], unique = true), Index(value = ["transactionDate"])]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val merchant: String,
    val receiver: String = "",
    val category: String = "Other",
    val transactionType: String = "EXPENSE",
    val paymentMethod: String = "Unknown",
    val bankName: String = "",
    val accountReference: String = "",
    val transactionReference: String = "",
    val transactionDate: Long = System.currentTimeMillis(),
    val smsSender: String = "",
    val smsHash: String = "",
    val notes: String = "",
    val manuallyAdded: Boolean = true,
    /** Listed in the Merchants tab. Untick for transfers, refunds and the like. */
    @ColumnInfo(defaultValue = "1") val isMerchant: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val amount: Double,
    val monthKey: String
)

@Entity(tableName = "recurring")
data class RecurringEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val category: String,
    val frequency: String = "Monthly",
    /** Next due date. Advanced by [frequency] each time the payment is added. */
    val nextDate: Long = System.currentTimeMillis(),
    /** Notify the day before it is due. */
    val reminderEnabled: Boolean = true,
    /** Add the transaction automatically on the due date. */
    @ColumnInfo(defaultValue = "1") val autoAdd: Boolean = true
)

/**
 * `smsHash` has a UNIQUE index and inserts use INSERT OR IGNORE, so every row needs its own value.
 * Manual entries used to save "" and every manual add after the first was silently dropped.
 */
internal fun newManualTransactionKey(): String = "manual-${java.util.UUID.randomUUID()}"

internal val ExpenseEntity.isFromSms: Boolean
    get() = !manuallyAdded && smsHash.isNotBlank() && !smsHash.startsWith("manual-")
