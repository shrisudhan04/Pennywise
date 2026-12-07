package com.smartexpensetracker.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.smartexpensetracker.automation.Automation
import com.smartexpensetracker.data.ExpenseDatabase
import com.smartexpensetracker.notifications.showTransactionNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Imports bank SMS as they arrive, while SMS tracking is enabled. Registered in the manifest for
 * android.provider.Telephony.SMS_RECEIVED; needs RECEIVE_SMS.
 */
class BankSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("sms_tracking", false)
        ) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                if (messages.isNullOrEmpty()) return@launch

                // Combine the parts of a multipart SMS from the same sender into one body.
                val grouped = messages.groupBy { it.originatingAddress.orEmpty() }
                val db = ExpenseDatabase.get(context)
                var added = 0
                for ((sender, parts) in grouped) {
                    val body = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
                    val timestamp = parts.minOfOrNull { it.timestampMillis } ?: System.currentTimeMillis()
                    val expense = buildSmsTransaction(context, sender, body, timestamp) ?: continue

                    // INSERT OR IGNORE on the unique smsHash: -1 means this SMS was already imported.
                    val insertedId = db.expenseDao().insert(expense)
                    if (insertedId != -1L) {
                        added++
                        showTransactionNotification(context, expense)
                    }
                }
                // Budget alerts, and "looks like a payment for a split".
                if (added > 0) Automation.afterTransactionsAdded(context, db)
            } catch (_: SecurityException) {
                // Permissions may have been revoked after tracking was enabled.
            } catch (_: Exception) {
                // Never crash while handling the system SMS broadcast.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
