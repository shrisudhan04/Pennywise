package com.smartexpensetracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * A shared expense. The source transaction's `amount` holds only the user's share; the full bill
 * is kept here so the split can be edited or undone. Who shares it, and how much each owes, is in
 * [SplitMemberEntity].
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
 * A spend that is part of a split. A split can hold several spends (a trip, a party): each keeps
 * only the user's share as its amount, and its full amount is kept here.
 */
@Entity(
    tableName = "split_bills",
    indices = [Index(value = ["splitId"]), Index(value = ["transactionId"], unique = true)]
)
data class SplitBillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val splitId: Long,
    val transactionId: Long,
    val fullAmount: Double
)

/** One person in a split, the user included (`isMe`). Shares may differ between people. */
@Entity(tableName = "split_members", indices = [Index(value = ["splitId"])])
data class SplitMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val splitId: Long,
    val name: String,
    val share: Double,
    val isMe: Boolean = false,
    val position: Int = 0
)

/**
 * Money received for a split. Either a linked transaction (`transactionId`), which is then left
 * out of income and net-flow totals, or a manual entry such as cash (`transactionId` null).
 * `memberId` says who paid, when known; a payment without one still counts as one person paid.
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
    val createdAt: Long = System.currentTimeMillis(),
    val memberId: Long? = null
)

/** A person and a share, as typed in the editor, before it is saved. */
data class MemberDraft(val name: String, val share: Double)

data class MemberStatus(val member: SplitMemberEntity, val paid: Boolean, val paidAmount: Double)

/** A split ready to display: progress counts the user as the first person paid. */
data class SplitSummary(
    val split: SplitEntity,
    val source: ExpenseEntity?,
    val payments: List<SplitPaymentEntity>,
    val members: List<MemberStatus>,
    /** The spends that make up the bill (one for a simple split). */
    val bills: List<SplitBillEntity>,
    val paidPeople: Int,
    val collected: Double
) {
    val myShare: Double
        get() = members.firstOrNull { it.member.isMe }?.member?.share ?: shareOf(split.totalAmount, split.peopleCount)
    val isSettled: Boolean get() = paidPeople >= split.peopleCount
    val progress: Float get() = (paidPeople.toFloat() / split.peopleCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    /** Other people who have not paid. Unnamed payments (cash with no name) are not matched here. */
    val unpaid: List<MemberStatus> get() = if (isSettled) emptyList() else members.filter { !it.member.isMe && !it.paid }

    /** Ids of the spends in this split. */
    val billTransactionIds: Set<Long> get() = bills.map { it.transactionId }.toSet()

    /** Saved members only (id > 0): ones a payment can be linked to. */
    val linkableMembers: List<SplitMemberEntity> get() = members.map { it.member }.filter { it.id > 0 && !it.isMe }
}

/** The user's share of a bill, rounded to paise. */
fun shareOf(total: Double, people: Int): Double =
    if (people <= 0) total else (total / people * 100.0).roundToLong() / 100.0

/** "You" plus "Person 2…n", each with an equal share. */
fun equalMemberDrafts(total: Double, people: Int, names: List<String> = emptyList()): List<MemberDraft> =
    (0 until people.coerceAtLeast(1)).map { i ->
        MemberDraft(
            name = names.getOrNull(i)?.takeIf { it.isNotBlank() } ?: if (i == 0) "You" else "Person ${i + 1}",
            share = shareOf(total, people)
        )
    }

/** Members for a split saved before names and shares existed (not stored; negative ids). */
internal fun defaultMembers(split: SplitEntity): List<SplitMemberEntity> =
    equalMemberDrafts(split.totalAmount, split.peopleCount).mapIndexed { i, d ->
        SplitMemberEntity(id = -(i + 1L), splitId = split.id, name = d.name, share = d.share, isMe = i == 0, position = i)
    }

fun buildSplitSummaries(
    splits: List<SplitEntity>,
    payments: List<SplitPaymentEntity>,
    transactions: List<ExpenseEntity>,
    members: List<SplitMemberEntity> = emptyList(),
    bills: List<SplitBillEntity> = emptyList()
): List<SplitSummary> {
    val billsBySplit = bills.groupBy { it.splitId }
    val byId = transactions.associateBy { it.id }
    val paymentsBySplit = payments.groupBy { it.splitId }
    val membersBySplit = members.groupBy { it.splitId }
    // A linked payment counts the transaction's current amount, so later edits are reflected.
    val amountOf = { p: SplitPaymentEntity -> p.transactionId?.let { byId[it]?.amount } ?: p.amount }
    return splits.map { split ->
        val own = paymentsBySplit[split.id].orEmpty().sortedByDescending { it.createdAt }
        val people = membersBySplit[split.id]?.sortedBy { it.position }?.takeIf { it.isNotEmpty() } ?: defaultMembers(split)
        val knownIds = people.map { it.id }.toSet()
        val byMember = own.filter { it.memberId != null && it.memberId in knownIds }.groupBy { it.memberId }
        val statuses = people.map { m ->
            if (m.isMe) MemberStatus(m, true, m.share)
            else byMember[m.id].orEmpty().let { MemberStatus(m, it.isNotEmpty(), it.sumOf(amountOf)) }
        }
        val unnamed = own.count { it.memberId == null || it.memberId !in knownIds }
        val myShare = people.firstOrNull { it.isMe }?.share ?: shareOf(split.totalAmount, split.peopleCount)
        SplitSummary(
            split = split,
            source = byId[split.transactionId],
            payments = own,
            members = statuses,
            // Splits saved before several spends were possible have just their own transaction.
            bills = billsBySplit[split.id] ?: listOf(SplitBillEntity(splitId = split.id, transactionId = split.transactionId, fullAmount = split.totalAmount)),
            paidPeople = (statuses.count { it.paid } + unnamed).coerceAtMost(split.peopleCount),
            collected = myShare + own.sumOf(amountOf)
        )
    }.sortedWith(compareBy<SplitSummary> { it.isSettled }.thenByDescending { it.split.createdAt })
}

/** An income that looks like someone's share of an unclosed split. */
data class SplitSuggestion(val transaction: ExpenseEntity, val split: SplitSummary, val member: SplitMemberEntity?)

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * Incomes not yet linked to a split whose amount matches an unpaid person's share (within
 * [tolerance] rupees), received on or after the bill. A person whose name appears in the
 * transaction is preferred. Newest first, at most [limit].
 */
fun suggestSplitPayments(
    splits: List<SplitSummary>,
    transactions: List<ExpenseEntity>,
    linkedTransactionIds: Set<Long>,
    dismissedTransactionIds: Set<Long> = emptySet(),
    tolerance: Double = 1.0,
    limit: Int = 5
): List<SplitSuggestion> {
    val open = splits.filter { !it.isSettled && it.unpaid.isNotEmpty() }
    if (open.isEmpty()) return emptyList()
    val sourceIds = splits.flatMap { it.billTransactionIds }.toSet()
    return transactions.asSequence()
        .filter {
            it.transactionType == "INCOME" && it.id !in linkedTransactionIds &&
                    it.id !in sourceIds && it.id !in dismissedTransactionIds
        }
        .sortedByDescending { it.transactionDate }
        .mapNotNull { tx -> suggestionFor(tx, open, tolerance) }
        .take(limit)
        .toList()
}

private fun suggestionFor(tx: ExpenseEntity, open: List<SplitSummary>, tolerance: Double): SplitSuggestion? {
    val party = "${tx.receiver} ${tx.merchant}".lowercase()
    val candidates = open.filter { s ->
        val billDate = s.source?.transactionDate ?: (s.split.createdAt - 7 * DAY_MS)
        tx.transactionDate >= billDate - DAY_MS
    }
    var fallback: SplitSuggestion? = null
    for (s in candidates) {
        val matching = s.unpaid.filter { abs(it.member.share - tx.amount) <= tolerance }
        val named = matching.firstOrNull { m ->
            val first = m.member.name.trim().lowercase().substringBefore(' ')
            first.length >= 3 && !m.member.name.startsWith("Person ") && party.contains(first)
        }
        if (named != null) return SplitSuggestion(tx, s, named.member.takeIf { it.id > 0 })
        if (fallback == null && matching.isNotEmpty()) {
            fallback = SplitSuggestion(tx, s, matching.first().member.takeIf { it.id > 0 })
        }
    }
    return fallback
}

/** Shares scaled to a new total, keeping each person's part of the bill; rounding goes to the user. */
fun scaleShares(members: List<SplitMemberEntity>, oldTotal: Double, newTotal: Double): List<SplitMemberEntity> {
    if (members.isEmpty()) return members
    val ratio = if (oldTotal > 0) newTotal / oldTotal else 0.0
    val others = members.filter { !it.isMe }.map { it.copy(share = (it.share * ratio * 100).roundToLong() / 100.0) }
    val mine = (newTotal - others.sumOf { it.share }).let { (it * 100).roundToLong() / 100.0 }
    return members.map { m -> if (m.isMe) m.copy(share = mine) else others.first { it.id == m.id && it.position == m.position } }
}

/** The user's part of one spend, given their share of the whole split. */
fun myPartOf(fullAmount: Double, myShare: Double, total: Double): Double =
    if (total <= 0) fullAmount else (fullAmount * myShare / total * 100).roundToLong() / 100.0

/** What one person owes the user across every unclosed split. */
data class PersonBalance(val name: String, val owed: Double, val items: List<Pair<SplitSummary, MemberStatus>>)

/**
 * Unpaid shares grouped by person, most owed first. Named people are matched across splits by
 * name (case and spaces ignored); unnamed ones ("Person 2") stay per split, as "Person 2 · Dinner".
 */
fun settleUpByPerson(splits: List<SplitSummary>): List<PersonBalance> =
    splits.filter { !it.isSettled }
        .flatMap { s -> s.unpaid.map { s to it } }
        .groupBy { (s, m) ->
            val name = m.member.name.trim()
            if (name.isEmpty() || name.matches(Regex("Person \\d+"))) "${name.ifEmpty { "Someone" }} · ${s.split.name}"
            else name.lowercase().replace(Regex("\\s+"), " ")
        }
        .map { (key, items) ->
            val first = items.first().second.member.name.trim()
            val display = if (key.contains(" · ")) key else first
            PersonBalance(display, items.sumOf { (_, m) -> (m.member.share - m.paidAmount).coerceAtLeast(0.0) }, items)
        }
        .filter { it.owed > 0.004 }
        .sortedByDescending { it.owed }
