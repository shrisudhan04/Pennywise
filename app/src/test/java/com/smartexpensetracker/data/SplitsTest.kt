package com.smartexpensetracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitsTest {

    private fun split(id: Long = 1, tx: Long = 10, people: Int = 3, total: Double = 210.0, createdAt: Long = 1000) =
        SplitEntity(id = id, transactionId = tx, name = "Dinner", peopleCount = people, totalAmount = total, createdAt = createdAt)

    private fun tx(id: Long, amount: Double, type: String = "EXPENSE") =
        ExpenseEntity(id = id, amount = amount, merchant = "M$id", transactionType = type)

    @Test fun `share of 210 among 3 is 70`() {
        assertEquals(70.0, shareOf(210.0, 3), 0.0)
    }

    @Test fun `share is rounded to paise`() {
        assertEquals(33.33, shareOf(100.0, 3), 0.0)
    }

    @Test fun `share with no people is the whole bill`() {
        assertEquals(210.0, shareOf(210.0, 0), 0.0)
    }

    @Test fun `a new split is 1 of n with only my share collected`() {
        val s = buildSplitSummaries(listOf(split()), emptyList(), listOf(tx(10, 70.0))).single()
        assertEquals(1, s.paidPeople)
        assertEquals(70.0, s.collected, 0.0)
        assertFalse(s.isSettled)
        assertEquals(1f / 3f, s.progress, 0.0001f)
    }

    @Test fun `a linked payment counts the transaction's current amount`() {
        val payments = listOf(SplitPaymentEntity(id = 1, splitId = 1, transactionId = 20, amount = 50.0))
        val s = buildSplitSummaries(listOf(split()), payments, listOf(tx(10, 70.0), tx(20, 70.0, "INCOME"))).single()
        assertEquals(2, s.paidPeople)
        assertEquals(140.0, s.collected, 0.0)
    }

    @Test fun `a manual payment counts its own amount`() {
        val payments = listOf(SplitPaymentEntity(id = 1, splitId = 1, amount = 70.0))
        val s = buildSplitSummaries(listOf(split()), payments, emptyList()).single()
        assertEquals(2, s.paidPeople)
        assertEquals(140.0, s.collected, 0.0)
    }

    @Test fun `paid people is capped at the people count and the split is settled`() {
        val payments = (1L..4L).map { SplitPaymentEntity(id = it, splitId = 1, amount = 70.0) }
        val s = buildSplitSummaries(listOf(split()), payments, emptyList()).single()
        assertEquals(3, s.paidPeople)
        assertTrue(s.isSettled)
        assertEquals(1f, s.progress, 0f)
    }

    @Test fun `ongoing splits come before settled ones`() {
        val settled = split(id = 1, people = 2, createdAt = 2000)
        val ongoing = split(id = 2, tx = 11, createdAt = 1000)
        val payments = listOf(SplitPaymentEntity(id = 1, splitId = 1, amount = 105.0))
        val result = buildSplitSummaries(listOf(settled, ongoing), payments, emptyList())
        assertEquals(listOf(2L, 1L), result.map { it.split.id })
    }
}

class SplitMembersTest {
    private val split = SplitEntity(id = 1, transactionId = 10, name = "Dinner", peopleCount = 3, totalAmount = 300.0, createdAt = 0)
    private val bill = ExpenseEntity(id = 10, amount = 100.0, merchant = "Cafe", transactionDate = 1_000_000)
    private val members = listOf(
        SplitMemberEntity(id = 1, splitId = 1, name = "You", share = 100.0, isMe = true, position = 0),
        SplitMemberEntity(id = 2, splitId = 1, name = "Ravi Kumar", share = 150.0, position = 1),
        SplitMemberEntity(id = 3, splitId = 1, name = "Anu", share = 50.0, position = 2)
    )

    @Test fun `unequal shares give my share and who owes`() {
        val s = buildSplitSummaries(listOf(split), emptyList(), listOf(bill), members).single()
        assertEquals(100.0, s.myShare, 0.0)
        assertEquals(listOf("Ravi Kumar", "Anu"), s.unpaid.map { it.member.name })
    }

    @Test fun `a payment from a named person marks them paid`() {
        val pay = SplitPaymentEntity(id = 1, splitId = 1, amount = 150.0, memberId = 2)
        val s = buildSplitSummaries(listOf(split), listOf(pay), listOf(bill), members).single()
        assertEquals(2, s.paidPeople)
        assertEquals(listOf("Anu"), s.unpaid.map { it.member.name })
        assertEquals(250.0, s.collected, 0.0)
    }

    @Test fun `old splits without people get You and Person 2 to n`() {
        val s = buildSplitSummaries(listOf(split), emptyList(), listOf(bill)).single()
        assertEquals(listOf("You", "Person 2", "Person 3"), s.members.map { it.member.name })
        assertTrue(s.linkableMembers.isEmpty())
    }

    @Test fun `equal drafts keep typed names`() {
        val drafts = equalMemberDrafts(210.0, 3, listOf("You", "Ravi", ""))
        assertEquals(listOf("You", "Ravi", "Person 3"), drafts.map { it.name })
        assertTrue(drafts.all { it.share == 70.0 })
    }

    @Test fun `an income matching a share is suggested, preferring the named person`() {
        val s = buildSplitSummaries(listOf(split), emptyList(), listOf(bill), members)
        val income = ExpenseEntity(id = 20, amount = 150.0, merchant = "RAVI KUMAR", transactionType = "INCOME", transactionDate = 2_000_000)
        val other = ExpenseEntity(id = 21, amount = 999.0, merchant = "Salary", transactionType = "INCOME", transactionDate = 2_000_000)
        val found = suggestSplitPayments(s, listOf(income, other), emptySet())
        assertEquals(1, found.size)
        assertEquals(20L, found.single().transaction.id)
        assertEquals("Ravi Kumar", found.single().member?.name)
    }

    @Test fun `linked, dismissed and earlier incomes are not suggested`() {
        val s = buildSplitSummaries(listOf(split), emptyList(), listOf(bill), members)
        val income = ExpenseEntity(id = 20, amount = 50.0, merchant = "Anu", transactionType = "INCOME", transactionDate = 2_000_000)
        val before = ExpenseEntity(id = 22, amount = 50.0, merchant = "Anu", transactionType = "INCOME", transactionDate = 1_000_000 - 3L * 24 * 60 * 60 * 1000)
        assertTrue(suggestSplitPayments(s, listOf(income), linkedTransactionIds = setOf(20)).isEmpty())
        assertTrue(suggestSplitPayments(s, listOf(income), emptySet(), dismissedTransactionIds = setOf(20)).isEmpty())
        assertTrue(suggestSplitPayments(s, listOf(before), emptySet()).isEmpty())
    }

    @Test fun `shares scale with a bigger bill and rounding goes to the user`() {
        val people = listOf(
            SplitMemberEntity(id = 1, splitId = 1, name = "You", share = 70.0, isMe = true, position = 0),
            SplitMemberEntity(id = 2, splitId = 1, name = "Ravi", share = 70.0, position = 1),
            SplitMemberEntity(id = 3, splitId = 1, name = "Anu", share = 70.0, position = 2)
        )
        val scaled = scaleShares(people, 210.0, 310.0)
        assertEquals(listOf(103.34, 103.33, 103.33), scaled.map { it.share })
        assertEquals(310.0, scaled.sumOf { it.share }, 0.001)
    }

    @Test fun `my part of one spend follows my share of the split`() {
        assertEquals(33.34, myPartOf(100.0, 103.34, 310.0), 0.001)
        assertEquals(100.0, myPartOf(100.0, 0.0, 0.0), 0.001)
    }

    @Test fun `a split with several spends lists all of them`() {
        val second = ExpenseEntity(id = 11, amount = 30.0, merchant = "Taxi", transactionDate = 1_500_000)
        val bills = listOf(
            SplitBillEntity(id = 1, splitId = split.id, transactionId = bill.id, fullAmount = 210.0),
            SplitBillEntity(id = 2, splitId = split.id, transactionId = 11, fullAmount = 90.0)
        )
        val s = buildSplitSummaries(listOf(split), emptyList(), listOf(bill, second), members, bills).single()
        assertEquals(setOf(bill.id, 11L), s.billTransactionIds)
        val income = ExpenseEntity(id = 11, amount = 50.0, merchant = "Anu", transactionType = "INCOME", transactionDate = 2_000_000)
        assertTrue(suggestSplitPayments(listOf(s), listOf(income), emptySet()).isEmpty())
    }
}
