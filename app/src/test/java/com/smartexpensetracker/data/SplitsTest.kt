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
