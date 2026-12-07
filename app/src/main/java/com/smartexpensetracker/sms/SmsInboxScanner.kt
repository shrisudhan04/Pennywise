package com.smartexpensetracker.sms

import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import com.smartexpensetracker.data.DeletedSmsStore
import com.smartexpensetracker.data.ExpenseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the SMS inbox for the last [lookbackDays] days and returns the bank transactions it finds,
 * for the user to review. Nothing is saved here. Runs the content-provider query on [Dispatchers.IO].
 *
 * Skips SMS already imported ([existingHashes]) and SMS whose transaction the user deleted
 * ([DeletedSmsStore]), unless [reprocessExisting] is set.
 */
internal suspend fun scanRecentSms(
    context: Context,
    existingHashes: Set<String>,
    lookbackDays: Int = 7,
    reprocessExisting: Boolean = false
): List<ExpenseEntity> = withContext(Dispatchers.IO) {

    require(lookbackDays > 0) { "lookbackDays must be greater than zero" }

    val cutoff = System.currentTimeMillis() - lookbackDays.toLong() * 24L * 60L * 60L * 1000L
    val skipHashes = if (reprocessExisting) emptySet() else existingHashes + DeletedSmsStore.all(context)

    val detected = mutableListOf<ExpenseEntity>()
    val seenHashes = mutableSetOf<String>()

    val cursor: Cursor? = context.contentResolver.query(
        Telephony.Sms.Inbox.CONTENT_URI,
        arrayOf(Telephony.Sms.DATE, Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
        "${Telephony.Sms.DATE} >= ?",
        arrayOf(cutoff.toString()),
        "${Telephony.Sms.DATE} DESC"
    )

    cursor?.use { c ->
        val dateIndex = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
        val senderIndex = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyIndex = c.getColumnIndexOrThrow(Telephony.Sms.BODY)

        while (c.moveToNext()) {
            val transaction = buildSmsTransaction(
                context = context,
                sender = c.getString(senderIndex).orEmpty(),
                body = c.getString(bodyIndex).orEmpty(),
                timestamp = c.getLong(dateIndex)
            ) ?: continue

            // Deduplicate within this scan, then against what is already imported or deleted.
            if (!seenHashes.add(transaction.smsHash)) continue
            if (transaction.smsHash in skipHashes) continue

            detected += transaction
        }
    }

    detected
}
