package com.smartexpensetracker.data

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import java.util.Locale

/**
 * On-device rules the user teaches the app, stored in SharedPreferences.
 *
 * - **Category rules**: "transactions from merchant X are category Y" (prefs `merchant_categories`,
 *   keyed by the normalised merchant name).
 * - **Learning rules**: "SMS descriptor D from sender S (bank B, account A) is really merchant M,
 *   category C" (prefs `merchant_learning`, keyed by a SHA-256 of those fields).
 *
 * The preference names and key formats are unchanged from the earlier single-file version,
 * so rules saved by existing installs keep working.
 */
object MerchantRules {
    private const val CATEGORY_PREFS = "merchant_categories"
    private const val LEARNING_PREFS = "merchant_learning"
    private const val SEPARATOR = '\u001F'

    fun normalize(merchant: String): String =
        merchant.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    // ---- Category rules -------------------------------------------------------------------

    fun saveCategory(context: Context, merchant: String, category: String) {
        val normalized = normalize(merchant)
        if (normalized.isBlank() || category.isBlank()) return
        context.getSharedPreferences(CATEGORY_PREFS, Context.MODE_PRIVATE)
            .edit { putString(normalized, category.trim()) }
    }

    fun findCategory(context: Context, merchant: String): String? {
        val normalized = normalize(merchant)
        if (normalized.isBlank()) return null
        return context.getSharedPreferences(CATEGORY_PREFS, Context.MODE_PRIVATE)
            .getString(normalized, null)
    }

    // ---- Learning rules -------------------------------------------------------------------

    fun saveLearning(
        context: Context,
        bankName: String,
        accountReference: String,
        smsSender: String,
        originalDescriptor: String,
        learnedMerchant: String,
        learnedCategory: String
    ) {
        val exactKey = learningKey(bankName, accountReference, smsSender, originalDescriptor)
        // Also keep a sender+descriptor fallback so older transactions with missing bank/account
        // metadata can still teach a rule for later messages from the same SMS sender.
        val fallbackKey = learningKey("", "", smsSender, originalDescriptor)
        val value = "$learnedMerchant$SEPARATOR$learnedCategory"
        context.getSharedPreferences(LEARNING_PREFS, Context.MODE_PRIVATE).edit {
            putString(exactKey, value)
            putString(fallbackKey, value)
        }
    }

    /** Returns the learned (merchant, category) pair, or null when no rule matches. */
    fun findLearning(
        context: Context,
        bankName: String,
        accountReference: String,
        smsSender: String,
        originalDescriptor: String
    ): Pair<String, String>? {
        val prefs = context.getSharedPreferences(LEARNING_PREFS, Context.MODE_PRIVATE)
        val value = prefs.getString(learningKey(bankName, accountReference, smsSender, originalDescriptor), null)
            ?: prefs.getString(learningKey("", "", smsSender, originalDescriptor), null)
            ?: return null
        val parts = value.split(SEPARATOR, limit = 2)
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return parts[0] to parts[1]
    }

    private fun learningKey(bankName: String, accountReference: String, smsSender: String, descriptor: String): String {
        val normalized = listOf(bankName, accountReference, smsSender, descriptor)
            .joinToString("|") { it.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), " ") }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "merchant_learning_$digest"
    }
}
