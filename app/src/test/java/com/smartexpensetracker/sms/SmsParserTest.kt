package com.smartexpensetracker.sms

import com.smartexpensetracker.data.categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SmsParser against sample bank SMS. Add a real (anonymised) message here whenever a bank's
 * format is parsed wrongly, then fix the parser until it passes.
 */
class SmsParserTest {

    private fun parse(body: String, sender: String = "VM-BANK") = SmsParser.parse(sender, body)

    @Test fun `Indian lakh grouping is read as the full amount`() {
        val sms = parse("Rs.1,50,000.00 debited from A/c XX1234 on 05-12-26 to RAVI KUMAR. Avl Bal Rs 2,10,000.00")
        assertNotNull(sms)
        assertEquals(150000.0, sms!!.amount, 0.001)
        assertEquals("EXPENSE", sms.type)
        assertEquals("RAVI KUMAR", sms.merchant)
    }

    @Test fun `international grouping still works`() {
        assertEquals(25000.0, parse("INR 25,000.00 debited from A/c XX1234")!!.amount, 0.001)
    }

    @Test fun `balance printed before the amount is skipped`() {
        val sms = parse("Avl Bal Rs 5,000.00. Rs 120.00 debited from A/c XX12 to UBER INDIA. Not you? Call 1800")
        assertEquals(120.0, sms!!.amount, 0.001)
    }

    @Test fun `HDFC UPI sent message is an expense`() {
        val sms = parse("Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 05/12/26 Ref 123456789012", "AD-HDFCBK")
        assertNotNull(sms)
        assertEquals("EXPENSE", sms!!.type)
        assertEquals(250.0, sms.amount, 0.001)
        assertEquals("SWIGGY", sms.merchant)
        assertEquals("Food & Dining", sms.category)
    }

    @Test fun `card spend is an expense at the merchant`() {
        val sms = parse("Rs.1,299.00 spent on HDFC Bank Card x1234 at AMAZON on 2026-12-05:10:11:12. Avl Lmt: Rs 50,000")
        assertNotNull(sms)
        assertEquals("EXPENSE", sms!!.type)
        assertEquals(1299.0, sms.amount, 0.001)
        assertEquals("AMAZON", sms.merchant)
        assertEquals("Shopping", sms.category)
    }

    @Test fun `ICICI beneficiary credited format names the payee`() {
        val sms = parse("ICICI Bank Acct XX123 debited for Rs 100.00 on 05-Dec-26; RAVI KUMAR credited. UPI:534512345678")
        assertEquals("EXPENSE", sms!!.type)
        assertEquals("RAVI KUMAR", sms.merchant)
    }

    @Test fun `credit from a person`() {
        val sms = parse("Your A/c XX1234 is credited with Rs 700.00 on 05-Dec-26 from SIVADEEPIKA P. UPI:123456")
        assertEquals("INCOME", sms!!.type)
        assertEquals(700.0, sms.amount, 0.001)
        assertEquals("SIVADEEPIKA P", sms.merchant)
        assertEquals("Income", sms.category)
    }

    @Test fun `money received by VPA`() {
        val sms = parse("Money Received - INR 500.00 in your A/C XX1234 on 05-12-26 by VPA abc@okaxis (UPI Ref No 1234)")
        assertEquals("INCOME", sms!!.type)
        assertEquals("abc@okaxis", sms.merchant)
    }

    @Test fun `refund is income`() {
        val sms = parse("Your refund of Rs 300.00 has been reversed and credited to a/c XX1234")
        assertEquals("INCOME", sms!!.type)
        assertEquals(300.0, sms.amount, 0.001)
    }

    @Test fun `scheduled and reminder messages are not transactions`() {
        assertNull(parse("Rs 499 will be debited from your a/c XX1234 on 10-Dec-26 towards NETFLIX mandate"))
        assertNull(parse("Your card bill of Rs 12,000 is due on 15-Dec-26. Min due Rs 600"))
        assertNull(parse("Reminder: Rs 2,000 EMI will be auto-debited on 05-Jan-27"))
        assertNull(parse("RAVI has requested money Rs 200 from you on UPI"))
    }

    @Test fun `OTP, failed and promotional messages are ignored`() {
        assertNull(parse("123456 is your OTP for a transaction of Rs 500.00 at AMAZON"))
        assertNull(parse("Payment of Rs 500.00 failed. Amount debited will be refunded"))
        assertNull(parse("Get Rs 500 cashback offer! Amount credited on your first order"))
    }

    @Test fun `card bill repayment is not income`() {
        assertNull(parse("Payment of Rs 5,000.00 received towards your Credit Card XX1234. Thank you"))
    }

    @Test fun `non transaction text returns null`() {
        assertNull(parse("Hello, your appointment is confirmed for tomorrow"))
    }

    @Test fun `same SMS always gives the same hash`() {
        val body = "INR 100.00 debited from A/c XX1 to RAVI."
        assertEquals(parse(body)!!.hash, parse(body)!!.hash)
    }

    @Test fun `every category the parser can return is in the app list`() {
        val merchants = listOf(
            "ATM CASH", "SWIGGY", "BIGBASKET", "UBER", "IRCTC", "AMAZON", "AIRTEL RECHARGE", "NETFLIX",
            "APOLLO PHARMACY", "UDEMY", "HOUSE RENT", "ZERODHA", "SOMEONE UNKNOWN"
        )
        merchants.forEach { merchant ->
            val category = SmsParser.classify(merchant, "")
            assertTrue("'$category' (from $merchant) is not in the category list", category in categories)
        }
        assertTrue(SmsParser.classify("x", "", "INCOME") in categories)
    }

    @Test fun `keywords match whole words only`() {
        assertEquals("Other", SmsParser.classify("BUSINESS CENTRE", ""))
        assertEquals("Other", SmsParser.classify("COCA COLA AGENCY", ""))
        assertEquals("Other", SmsParser.classify("CURRENT ACCOUNT", ""))
    }
}
