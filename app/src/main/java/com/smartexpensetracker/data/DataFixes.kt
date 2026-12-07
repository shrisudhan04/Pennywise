package com.smartexpensetracker.data

import android.content.Context
import androidx.core.content.edit

/**
 * One-time repairs for data written by earlier versions. Each fix runs once per install,
 * tracked by a flag in SharedPreferences, and never changes the database schema.
 */
object DataFixes {
    private const val PREFS = "data_fixes"

    /** Old SMS auto-categories that were not in the app's category list, and their replacements. */
    private val legacySmsCategories = mapOf(
        "Food" to "Food & Dining",
        "Transport" to "Transportation",
        "Bills" to "Bills & Utilities"
    )

    suspend fun run(context: Context, db: ExpenseDatabase) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("sms_categories_v2", false)) {
            legacySmsCategories.forEach { (from, to) ->
                db.expenseDao().renameSmsCategory(from, to)
                db.recurringDao().renameCategory(from, to)
            }
            prefs.edit { putBoolean("sms_categories_v2", true) }
        }
        if (!prefs.getBoolean("person_not_merchant_v1", false)) {
            // Transactions imported before "Is merchant" existed: UPI transfers to people are not merchants.
            db.expenseDao().getAll()
                .filter { it.isFromSms && it.isMerchant && PartyKind.looksLikePerson(it.receiver.ifBlank { it.merchant }) }
                .forEach { db.expenseDao().setMerchantFlag(it.id, false) }
            prefs.edit { putBoolean("person_not_merchant_v1", true) }
        }
        if (!prefs.getBoolean("goals_to_database_v1", false)) {
            // Goals were kept in preferences before database version 6: copy them over once.
            val old = context.getSharedPreferences(LegacyGoals.PREFS, Context.MODE_PRIVATE)
            val goals = LegacyGoals.parse(old.getString(LegacyGoals.KEY, null))
            if (goals.isNotEmpty() && db.goalDao().getAll().isEmpty()) db.goalDao().insertAll(goals)
            old.edit { remove(LegacyGoals.KEY) }
            prefs.edit { putBoolean("goals_to_database_v1", true) }
        }
    }
}
