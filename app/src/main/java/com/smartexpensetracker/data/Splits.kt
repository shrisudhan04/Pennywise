package com.smartexpensetracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.math.roundToLong

/**
 * A shared expense. The source transaction's `amount` holds only the user's share
 * (totalAmount / peopleCount); the full bill is kept here so the split can be edited or undone.
 */
@Entity(tableName = "splits", indices = [Index(value = ["transactionId"], unique = true)])
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val name: String,
    val peopleCount: Int,
    val totalAmount: Double,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Money received from one person for a split. Either a linked transaction (`transactionId`),
 * which is then left out of income and net-flow totals, or a manual entry such as cash
 * (`transactionId` null). Each payment counts as one person paid.
 */
@Entity(
    tableName = "split_payments",
    indices = [Index(value = ["splitId"]), Index(value = ["transactionId"], unique = true)]
)
data class SplitPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val splitId: Long,
    val transactionId: Long? = null,
    val amount: Double,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** A split ready to display: progress counts the user as the first person paid. */
data class SplitSummary(
    val split: SplitEntity,
    val source: ExpenseEntity?,
    val payments: List<SplitPaymentEntity>,
    val paidPeople: Int,
    val collected: Double
) {
    val myShare: Double get() = shareOf(split.totalAmount, split.peopleCount)
    val isSettled: Boolean get() = paidPeople >= split.peopleCount
    val progress: Float get() = (paidPeople.toFloat() / split.peopleCount.coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** The user's share of a bill, rounded to paise. */
fun shareOf(total: Double, people: Int): Double =
    if (people <= 0) total else (total / people * 100.0).roundToLong() / 100.0

fun buildSplitSummaries(
    splits: List<SplitEntity>,
    payments: List<SplitPaymentEntity>,
    transactions: List<ExpenseEntity>
): List<SplitSummary> {
    val byId = transactions.associateBy { it.id }
    val paymentsBySplit = payments.groupBy { it.splitId }
    return splits.map { split ->
        val own = paymentsBySplit[split.id].orEmpty().sortedByDescending { it.createdAt }
        val myShare = shareOf(split.totalAmount, split.peopleCount)
        SplitSummary(
            split = split,
            source = byId[split.transactionId],
            payments = own,
            paidPeople = (1 + own.size).coerceAtMost(split.peopleCount),
            // A linked payment counts the transaction's current amount, so later edits are reflected.
            collected = myShare + own.sumOf { payment ->
                payment.transactionId?.let { byId[it]?.amount } ?: payment.amount
            }
        )
    }.sortedWith(compareBy<SplitSummary> { it.isSettled }.thenByDescending { it.split.createdAt })
}
