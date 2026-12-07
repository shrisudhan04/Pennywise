package com.smartexpensetracker.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyKindTest {
    @Test fun `people are recognised`() {
        listOf("RAVI KUMAR", "A RAVI KUMAR", "Mr Suresh Babu", "ravi.kumar@okaxis", "9876543210@ybl", "Priya Sharma")
            .forEach { assertTrue(it, PartyKind.looksLikePerson(it)) }
    }

    @Test fun `businesses stay merchants`() {
        listOf(
            "SWIGGY", "Zomato Ltd", "AMAZON PAY INDIA", "Sri Krishna Stores", "swiggy@icici", "Reliance Retail",
            "HP Petrol Station", "Apollo Pharmacy", "STORE 123", "Uber India", "BigBasket", ""
        ).forEach { assertFalse(it, PartyKind.looksLikePerson(it)) }
    }

    @Test fun `a single word is not treated as a person`() {
        assertFalse(PartyKind.looksLikePerson("RAVI"))
    }
}
