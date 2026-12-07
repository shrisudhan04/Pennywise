package com.smartexpensetracker.data

import java.util.Locale

/**
 * Guesses whether the other side of a transaction is a person (a UPI transfer to a friend) or a
 * business. People are left out of the Merchants tab. When unsure it says "merchant", so a shop
 * is never hidden by mistake; the user can still change it per transaction.
 */
object PartyKind {
    private val businessWords = setOf(
        "pvt", "private", "ltd", "limited", "llp", "inc", "corp", "corporation", "co", "company",
        "store", "stores", "mart", "shop", "shoppe", "shopping", "services", "service", "solutions",
        "technologies", "technology", "tech", "enterprises", "enterprise", "traders", "trading",
        "agency", "agencies", "restaurant", "restaurants", "cafe", "hotel", "hotels", "foods", "food",
        "kitchen", "bakery", "bakers", "sweets", "pharmacy", "medical", "medicals", "hospital", "clinic",
        "diagnostics", "labs", "petrol", "fuel", "fuels", "station", "bank", "finance", "financial",
        "insurance", "telecom", "recharge", "electricity", "broadband", "india", "retail", "super",
        "market", "supermarket", "industries", "motors", "automobiles", "travels", "tours", "airlines",
        "railway", "irctc", "amazon", "flipkart", "swiggy", "zomato", "uber", "ola", "rapido", "paytm",
        "phonepe", "gpay", "google", "netflix", "spotify", "jio", "airtel", "vodafone", "vi", "bsnl",
        "dmart", "bigbasket", "blinkit", "zepto", "myntra", "nykaa", "apple", "microsoft", "bookmyshow",
        "makemytrip", "merchant", "payu", "razorpay", "cashfree", "billdesk", "ccavenue", "bharatpe",
        "school", "college", "university", "academy", "club", "gym", "fitness", "salon", "spa", "studio",
        "centre", "center", "hub", "point", "house", "world", "mall", "pay", "payments", "online",
        "digital", "global", "international", "foundation", "trust", "society", "associates",
        "hardware", "electricals", "electronics", "mobiles", "textiles", "fashion", "jewellers",
        "garments", "furniture", "dairy", "farm", "fresh", "provision", "general", "kirana", "chemist",
        "optical", "opticals", "builders", "constructions", "logistics", "courier", "express", "cab",
        "cabs", "parking", "toll", "fastag", "municipal", "corporation", "government", "govt", "tax"
    )
    private val titles = setOf("mr", "mrs", "ms", "miss", "dr", "shri", "smt", "sri")

    fun looksLikePerson(party: String): Boolean {
        val raw = party.trim()
        if (raw.isEmpty()) return false
        val isVpa = '@' in raw
        val handle = raw.substringBefore('@')
        // A UPI id made of a phone number (9876543210@ybl) belongs to a person.
        if (isVpa && handle.count(Char::isDigit) >= 10 && handle.all { it.isDigit() || it == '-' || it == '+' }) return true
        // Digits in a plain name (store numbers, branch codes) point to a business.
        if (!isVpa && raw.any(Char::isDigit)) return false
        val text = if (isVpa) handle else raw
        val words = text.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.any { it in businessWords }) return false
        val nameWords = words.filterNot { it in titles }
        // Two to four name parts, such as "RAVI KUMAR", "A RAVI KUMAR" or "ravi.kumar".
        return nameWords.size in 2..4 &&
                nameWords.all { it.length <= 15 } &&
                nameWords.count { it.length >= 3 } >= 1 &&
                nameWords.all { it.any { c -> c in "aeiouy" } || it.length == 1 }
    }
}
