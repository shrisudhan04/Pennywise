package com.smartexpensetracker

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartexpensetracker.data.LegacyGoals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Goals saved by versions before 6 are read on the device (real org.json), bad entries skipped. */
@RunWith(AndroidJUnit4::class)
class LegacyGoalsDeviceTest {
    @Test fun goalsSavedByOlderVersionsAreRead() {
        val raw = """[{"id":"a","category":"Food & Dining","amount":5000,"cadence":"Monthly"},
                      {"id":"b","category":"Fuel","amount":0,"cadence":"Weekly"},
                      {"category":"Rent","amount":12000}]"""
        val goals = LegacyGoals.parse(raw)
        assertEquals(listOf("Food & Dining", "Rent"), goals.map { it.category })
        assertEquals("Monthly", goals[1].cadence)
        assertTrue(goals[1].id.isNotBlank())
    }
}
