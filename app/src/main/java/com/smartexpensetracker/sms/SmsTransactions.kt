package com.smartexpensetracker.sms

import android.content.Context
import com.smartexpensetracker.data.ExpenseEntity
import com.smartexpensetracker.data.MerchantRules
import com.smartexpensetracker.data.PartyKind

/**
 * Builds the transaction for one SMS, or null when it is not a bank transaction.
 * Used by both live import ([BankSmsReceiver]) and the inbox scan ([scanRecentSms]), so the
 * two paths always agree, including the user's "Remember merchant" and category rules.
 */
internal fun buildSmsTransaction(
    context: Context,
    sender: String,
    body: String,
    timestamp: Long
): ExpenseEntity? {
    val parsed = SmsParser.parse(sender, body) ?: return null
    val bankName = detectBankName(sender, body)
    val accountReference = extractAccountReference(body)
    val learned = MerchantRules.findLearning(
        context = context,
        bankName = bankName,
        accountReference = accountReference,
        smsSender = sender,
        originalDescriptor = parsed.merchant
    )
    val merchant = learned?.first ?: parsed.merchant
    val receiver = learned?.first ?: parsed.receiver
    return ExpenseEntity(
        amount = parsed.amount,
        merchant = merchant,
        receiver = receiver,
        category = MerchantRules.findCategory(context, merchant) ?: learned?.second ?: parsed.category,
        transactionType = parsed.type,
        paymentMethod = "UPI / Bank SMS",
        bankName = bankName,
        accountReference = accountReference,
        transactionReference = extractTransactionReference(body),
        transactionDate = timestamp,
        smsSender = parsed.sender,
        smsHash = parsed.hash,
        notes = if (learned != null) "Automatically detected from SMS · merchant rule applied"
        else "Automatically detected from SMS",
        manuallyAdded = false,
        // A UPI transfer to or from a person is not a merchant (left out of the Merchants tab).
        isMerchant = !PartyKind.looksLikePerson(receiver)
    )
}
