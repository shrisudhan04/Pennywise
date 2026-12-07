package com.smartexpensetracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettleUpTest {
    private fun summary(id: Long, name: String, people: List<Pair<String, Double>>, paidIds: Set<Long> = emptySet()): SplitSummary {
        val split = SplitEntity(id = id, transactionId = id * 10, name = name, peopleCount = people.size, totalAmount = people.sumOf { it.second }, createdAt = id)
        val members = people.mapIndexed { i, (n, share) ->
            SplitMemberEntity(id = id * 100 + i, splitId = id, name = n, share = share, isMe = i == 0, position = i)
        }
        val payments = paidIds.map { SplitPaymentEntity(splitId = id, amount = 1.0, memberId = it) }
        val bill = ExpenseEntity(id = id * 10, amount = people.first().second, merchant = name, transactionDate = 1)
        return buildSplitSummaries(listOf(split), payments, listOf(bill), members).single()
    }

    @Test fun `the same person is added up across splits`() {
        val dinner = summary(1, "Dinner", listOf("You" to 100.0, "Ravi Kumar" to 150.0, "Anu" to 50.0))
        val cab = summary(2, "Cab", listOf("You" to 40.0, "ravi  kumar" to 60.0))
        val people = settleUpByPerson(listOf(dinner, cab))
        assertEquals(listOf("Ravi Kumar", "Anu"), people.map { it.name })
        assertEquals(210.0, people.first().owed, 0.001)
        assertEquals(2, people.first().items.size)
    }

    @Test fun `unnamed people stay per split and paid people are left out`() {
        val trip = summary(3, "Trip", listOf("You" to 50.0, "Person 2" to 50.0, "Anu" to 50.0), paidIds = setOf(302))
        val people = settleUpByPerson(listOf(trip))
        assertEquals(listOf("Person 2 · Trip"), people.map { it.name })
    }
}

class LegacyGoalsTest {
    // Reading real goal JSON needs Android's org.json: see LegacyGoalsDeviceTest (androidTest).

    @Test fun `unreadable text gives no goals`() {
        assertTrue(LegacyGoals.parse("not json").isEmpty())
        assertTrue(LegacyGoals.parse(null).isEmpty())
    }
}
