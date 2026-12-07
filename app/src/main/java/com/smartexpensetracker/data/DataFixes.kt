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
    }
}
