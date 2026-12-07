package com.smartexpensetracker.sms

import java.security.MessageDigest
import java.util.Locale

data class ParsedSms(
    val amount: Double,
    val merchant: String,
    val receiver: String,
    val type: String,
    val category: String,
    val sender: String,
    val hash: String
)

/**
 * Turns a bank / UPI / card SMS into a transaction, or returns null when the message is not a
 * completed transaction (OTP, reminder, scheduled debit, failed payment, promotion…).
 *
 * Pure Kotlin with no Android dependencies, so it is covered by plain JVM unit tests
 * (app/src/test/.../SmsParserTest.kt).
 */
object SmsParser {

    // Currency marker followed by a number. Accepts Indian grouping (1,50,000.00) as well as
    // international grouping (150,000.00) and none at all (150000).
    private val amountRegex = Regex(
        """(?i)(?:INR|Rs\.?|₹)\s*([0-9]+(?:,[0-9]+)*(?:\.[0-9]{1,2})?)"""
    )

    // An amount right after one of these words is a balance or limit, not the transaction.
    private val balanceBefore = Regex("""(?i)\b(?:bal|balance|avl|available|limit|lmt)\b""")

    // Messages that mention money but are not a completed transaction.
    private val notATransaction = Regex(
        """(?i)\b(?:otp|one time password|verification code""" +
            """|will be (?:debited|credited|deducted|charged|auto-?debited)""" +
            """|is due|due on|due date|amt due|amount due|min(?:imum)? due|total due|payment due""" +
            """|reminder|scheduled|upcoming|has requested|requested (?:money|rs|inr)|collect request""" +
            """|failed|unsuccessful|declined""" +
            """|received towards|payment received|thank you for (?:your )?payment""" +
            """|offer|offers|promo|pre-?approved|eligible)\b"""
    )

    private val refundPattern = Regex("""(?i)\b(?:refund|refunded|reversed|reversal)\b""")
    private val debitedPattern = Regex("""(?i)\bdebited\b""")
    private val creditedPattern = Regex("""(?i)\bcredited\b""")
    private val otherDebitPattern = Regex(
        """(?i)\b(?:spent|sent|paid|withdrawn|withdrawal|purchase|purchased|deducted|charged|debit of|debit for)\b"""
    )
    private val otherCreditPattern = Regex("""(?i)\b(?:received|deposited|added to)\b""")

    // ICICI style: "Acct XX123 debited for Rs 100.00 on 05-Dec-26; RAVI KUMAR credited."
    private val debitBeneficiaryCreditedPattern = Regex(
        """(?i)(?:^|[.;]\s*)(?:B\s+)?([A-Z][A-Z .&'-]{1,40}?)\s+credited\b"""
    )

    // "debited ... to SIVADEEPIKA P info: ..." / "... to RAVI KUMAR. Avl Bal ..."
    private val debitReceiverPattern = Regex(
        """(?i)\bto\s+([A-Z][A-Z .&'-]{1,40}?)(?=\s+(?:info\s*:|UPI\s*:|Avl(?:ailable)?\s+Bal\b|available\s+balance\b|SMS\s+BLOCK\b)|[.;]|$)"""
    )

    // HDFC UPI "Sent Rs.250 From … To SWIGGY On 05/12/26", cards "spent … at AMAZON on …", "to VPA x@ybl".
    private val debitPartyPattern = Regex(
        """(?i)\b(?:to|at)\s+(?:VPA\s+)?([A-Z0-9][A-Z0-9 .&'@_-]{1,40}?)(?=\s+(?:on|info|upi|ref|avl|via|using|txn|from)\b|\s*\(|[;\n]|\.\s|\.$|$)"""
    )

    // "... credited with Rs 700.00 on ... from SIVADEEPIKA P. UPI:..."
    private val creditSourcePattern = Regex(
        """(?i)\bfrom\s+(?:VPA\s+)?(.+?)(?=\s+(?:UPI\s*:|IMPS\b|NEFT\b|RTGS\b|on\b|Ref(?:erence)?\s*(?:No|Number)?\b)|[;\n]|\.\s|\.$|$)"""
    )

    // HDFC "Money Received - INR 500 in your A/C … by VPA abc@okaxis on …"
    private val creditByPattern = Regex(
        """(?i)\bby\s+(?:VPA\s+)?([A-Z0-9][A-Z0-9 .&'@_-]{1,40}?)(?=\s+(?:on|ref|upi|imps|neft)\b|\s*\(|[;\n]|\.\s|\.$|$)"""
    )

    fun parse(sender: String, body: String): ParsedSms? {
        if (notATransaction.containsMatchIn(body)) return null

        val type = when {
            refundPattern.containsMatchIn(body) -> "INCOME"
            debitedPattern.containsMatchIn(body) -> "EXPENSE"
            creditedPattern.containsMatchIn(body) -> "INCOME"
            otherDebitPattern.containsMatchIn(body) -> "EXPENSE"
            otherCreditPattern.containsMatchIn(body) -> "INCOME"
            else -> return null
        }

        val amount = findAmount(body) ?: return null
        if (amount <= 0.0) return null

        val party = when (type) {
            "EXPENSE" -> debitBeneficiaryCreditedPattern.find(body)?.groupValues?.get(1)
                ?: debitReceiverPattern.find(body)?.groupValues?.get(1)
                ?: debitPartyPattern.find(body)?.groupValues?.get(1)
            else -> creditSourcePattern.find(body)?.groupValues?.get(1)
                ?: creditByPattern.find(body)?.groupValues?.get(1)
        }?.let(::cleanParty)?.takeIf { it.isNotBlank() }

        val partyName = party ?: sender.trim().ifBlank { "Unknown" }
        val category = classify(partyName, body, type)

        // Unchanged from earlier versions: existing rows are de-duplicated by this hash.
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((sender + body).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        return ParsedSms(
            amount = amount,
            merchant = partyName,
            receiver = partyName,
            type = type,
            category = category,
            sender = sender,
            hash = digest
        )
    }

    /** First currency amount that is not a balance or limit. */
    internal fun findAmount(body: String): Double? {
        val matches = amountRegex.findAll(body).toList()
        val chosen = matches.withIndex().firstOrNull { (index, match) ->
            // Look at the few characters before the amount, but never back past the previous amount.
            val previousEnd = if (index == 0) 0 else matches[index - 1].range.last + 1
            val from = maxOf(previousEnd, match.range.first - 16)
            !balanceBefore.containsMatchIn(body.substring(from, match.range.first))
        }?.value ?: matches.firstOrNull()
        return chosen?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun cleanParty(raw: String): String = raw
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trimEnd('.', ',', ';', ':', '-')
        .trim()

    // Names must match the app's category list (data/Categories.kt); SmsParserTest checks this.
    private val categoryRules: List<Pair<String, Regex>> = listOf(
        "Cash Withdrawal" to listOf("atm", "cash withdrawal", "withdrawn", "withdrawal"),
        "Food & Dining" to listOf("swiggy", "zomato", "restaurant", "food", "cafe", "dominos", "domino's",
            "pizza", "kfc", "mcdonalds", "mcdonald's", "starbucks", "eatery", "bakery"),
        "Groceries" to listOf("bigbasket", "blinkit", "zepto", "dmart", "grocery", "groceries",
            "supermarket", "jiomart", "instamart"),
        "Transportation" to listOf("uber", "ola", "rapido", "fuel", "petrol", "diesel", "bus", "metro",
            "fastag", "parking", "indian oil", "iocl", "bpcl", "hpcl"),
        "Travel" to listOf("irctc", "makemytrip", "goibibo", "indigo", "air india", "redbus", "cleartrip",
            "yatra", "airbnb", "oyo", "train", "flight"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "shopping"),
        "Bills & Utilities" to listOf("electricity", "water bill", "recharge", "broadband", "mobile bill",
            "airtel", "jio", "vodafone", "bescom", "tneb", "gas bill", "lpg", "dth", "tata play",
            "postpaid", "prepaid", "bill payment"),
        "Entertainment" to listOf("netflix", "spotify", "hotstar", "prime video", "bookmyshow", "pvr",
            "inox", "youtube"),
        "Healthcare" to listOf("pharmacy", "apollo", "1mg", "pharmeasy", "netmeds", "hospital", "clinic",
            "medical", "diagnostics"),
        "Education" to listOf("school", "college", "tuition", "udemy", "coursera", "university"),
        "Rent" to listOf("rent", "nobroker"),
        "Investments" to listOf("zerodha", "groww", "upstox", "mutual fund", "sip", "nps")
    ).map { (category, words) ->
        category to Regex(
            """(?i)(?<![a-z0-9])(?:${words.joinToString("|") { Regex.escape(it) }})(?![a-z0-9])"""
        )
    }

    /** Category for a transaction; kept public for callers that classify free text (recurring items). */
    fun classify(merchant: String, body: String, type: String = "EXPENSE"): String {
        if (type.equals("INCOME", ignoreCase = true)) return "Income"
        val text = "$merchant $body".lowercase(Locale.ROOT)
        return categoryRules.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }?.first ?: "Other"
    }
}
