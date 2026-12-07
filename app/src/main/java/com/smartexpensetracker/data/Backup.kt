package com.smartexpensetracker.data

import android.content.Context
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full backup to one JSON file the user keeps (Settings → Back up), and restore from it.
 * Holds every table (goals and custom categories included) plus the user's merchant rules and
 * deleted-SMS list. Device settings
 * (SMS tracking, app lock) are not included.
 */
object Backup {
    private const val FORMAT = "pennywise-backup"
    /** 2: goals and custom categories are tables. Version 1 files (goals in preferences) still restore. */
    private const val VERSION = 2
    private val prefFiles = listOf("merchant_categories", "merchant_learning", "deleted_sms")

    data class Counts(val transactions: Int, val budgets: Int, val recurring: Int, val splits: Int) {
        override fun toString() = "$transactions transactions, $budgets budgets, $recurring recurring payments, $splits splits"
    }

    suspend fun export(context: Context, db: ExpenseDatabase): Pair<String, Counts> {
        val expenses = db.expenseDao().getAll()
        val budgets = db.budgetDao().getAll()
        val recurring = db.recurringDao().getAll()
        val splits = db.splitDao().getSplits()
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("expenses", JSONArray(expenses.map(::expenseJson)))
            .put("budgets", JSONArray(budgets.map {
                JSONObject().put("id", it.id).put("category", it.category).put("amount", it.amount).put("monthKey", it.monthKey)
            }))
            .put("recurring", JSONArray(recurring.map {
                JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount).put("category", it.category)
                    .put("frequency", it.frequency).put("nextDate", it.nextDate)
                    .put("reminderEnabled", it.reminderEnabled).put("autoAdd", it.autoAdd)
            }))
            .put("splits", JSONArray(splits.map {
                JSONObject().put("id", it.id).put("transactionId", it.transactionId).put("name", it.name)
                    .put("peopleCount", it.peopleCount).put("totalAmount", it.totalAmount).put("createdAt", it.createdAt)
            }))
            .put("splitMembers", JSONArray(db.splitDao().getMembers().map {
                JSONObject().put("id", it.id).put("splitId", it.splitId).put("name", it.name).put("share", it.share)
                    .put("isMe", it.isMe).put("position", it.position)
            }))
            .put("splitBills", JSONArray(db.splitDao().getBills().map {
                JSONObject().put("id", it.id).put("splitId", it.splitId).put("transactionId", it.transactionId).put("fullAmount", it.fullAmount)
            }))
            .put("splitPayments", JSONArray(db.splitDao().getPayments().map {
                JSONObject().put("id", it.id).put("splitId", it.splitId).put("transactionId", it.transactionId ?: JSONObject.NULL)
                    .put("amount", it.amount).put("note", it.note).put("createdAt", it.createdAt)
                    .put("memberId", it.memberId ?: JSONObject.NULL)
            }))
            .put("goals", JSONArray(db.goalDao().getAll().map {
                JSONObject().put("id", it.id).put("category", it.category).put("amount", it.amount).put("cadence", it.cadence)
            }))
            .put("customCategories", JSONArray(db.customCategoryDao().getAll().map {
                JSONObject().put("name", it.name).put("icon", it.icon).put("color", it.color)
            }))
            .put("preferences", JSONObject().apply {
                prefFiles.forEach { file -> put(file, prefsJson(context, file)) }
            })
        return root.toString(1) to Counts(expenses.size, budgets.size, recurring.size, splits.size)
    }

    /** Replaces all data with the backup. Nothing changes if the file cannot be read. */
    suspend fun restore(context: Context, db: ExpenseDatabase, text: String): Counts {
        val root = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("This is not a Pennywise backup file.") }
        require(root.optString("format") == FORMAT) { "This is not a Pennywise backup file." }
        require(root.optInt("version") <= VERSION) { "This backup is from a newer version of the app. Update the app first." }

        // Parse everything before touching the database.
        val expenses = root.objects("expenses").map(::expenseFrom)
        val budgets = root.objects("budgets").map {
            BudgetEntity(it.getLong("id"), it.getString("category"), it.getDouble("amount"), it.getString("monthKey"))
        }
        val recurring = root.objects("recurring").map {
            RecurringEntity(
                id = it.getLong("id"), title = it.getString("title"), amount = it.getDouble("amount"),
                category = it.getString("category"), frequency = it.optString("frequency", "Monthly"),
                nextDate = it.getLong("nextDate"), reminderEnabled = it.optBoolean("reminderEnabled", true),
                autoAdd = it.optBoolean("autoAdd", true)
            )
        }
        val splits = root.objects("splits").map {
            SplitEntity(it.getLong("id"), it.getLong("transactionId"), it.getString("name"), it.getInt("peopleCount"),
                it.getDouble("totalAmount"), it.getLong("createdAt"))
        }
        val members = root.objects("splitMembers").map {
            SplitMemberEntity(it.getLong("id"), it.getLong("splitId"), it.getString("name"), it.getDouble("share"),
                it.optBoolean("isMe"), it.optInt("position"))
        }
        // Older backups have no spends list: each split's own transaction is its one spend.
        val bills = if (root.has("splitBills")) root.objects("splitBills").map {
            SplitBillEntity(it.getLong("id"), it.getLong("splitId"), it.getLong("transactionId"), it.getDouble("fullAmount"))
        } else splits.map { SplitBillEntity(splitId = it.id, transactionId = it.transactionId, fullAmount = it.totalAmount) }
        val payments = root.objects("splitPayments").map {
            SplitPaymentEntity(
                id = it.getLong("id"), splitId = it.getLong("splitId"),
                transactionId = if (it.isNull("transactionId")) null else it.getLong("transactionId"),
                amount = it.getDouble("amount"), note = it.optString("note"), createdAt = it.getLong("createdAt"),
                memberId = if (it.isNull("memberId")) null else it.getLong("memberId")
            )
        }

        val goals = if (root.has("goals")) LegacyGoals.parse(root.getJSONArray("goals").toString())
        else LegacyGoals.parse(
            // Version 1: goals were a preference holding a JSON string.
            root.optJSONObject("preferences")?.optJSONObject(LegacyGoals.PREFS)?.optJSONObject(LegacyGoals.KEY)?.optString("v")
        )
        val customCategories = root.objects("customCategories").map {
            CustomCategoryEntity(it.getString("name"), it.optString("icon", "Label"), it.optLong("color", 0xFF6D78A0))
        }

        db.withTransaction {
            db.goalDao().deleteAll()
            db.goalDao().insertAll(goals)
            db.customCategoryDao().deleteAll()
            db.customCategoryDao().insertAll(customCategories)
            db.splitDao().deleteEverything()
            db.expenseDao().deleteAll()
            db.budgetDao().deleteAll()
            db.recurringDao().deleteAll()
            db.expenseDao().insertAll(expenses)
            db.budgetDao().insertAll(budgets)
            db.recurringDao().insertAll(recurring)
            db.splitDao().insertSplits(splits)
            db.splitDao().insertMembers(members)
            db.splitDao().insertBills(bills)
            db.splitDao().insertPayments(payments)
        }
        root.optJSONObject("preferences")?.let { prefs ->
            prefFiles.forEach { file -> prefs.optJSONObject(file)?.let { restorePrefs(context, file, it) } }
        }
        return Counts(expenses.size, budgets.size, recurring.size, splits.size)
    }

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val array = optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    private fun expenseJson(e: ExpenseEntity) = JSONObject()
        .put("id", e.id).put("amount", e.amount).put("merchant", e.merchant).put("receiver", e.receiver)
        .put("category", e.category).put("transactionType", e.transactionType).put("paymentMethod", e.paymentMethod)
        .put("bankName", e.bankName).put("accountReference", e.accountReference)
        .put("transactionReference", e.transactionReference).put("transactionDate", e.transactionDate)
        .put("smsSender", e.smsSender).put("smsHash", e.smsHash).put("notes", e.notes)
        .put("manuallyAdded", e.manuallyAdded).put("isMerchant", e.isMerchant).put("createdAt", e.createdAt)

    private fun expenseFrom(o: JSONObject) = ExpenseEntity(
        id = o.getLong("id"), amount = o.getDouble("amount"), merchant = o.getString("merchant"),
        receiver = o.optString("receiver"), category = o.optString("category", "Other"),
        transactionType = o.optString("transactionType", "EXPENSE"), paymentMethod = o.optString("paymentMethod", "Unknown"),
        bankName = o.optString("bankName"), accountReference = o.optString("accountReference"),
        transactionReference = o.optString("transactionReference"), transactionDate = o.getLong("transactionDate"),
        smsSender = o.optString("smsSender"), smsHash = o.optString("smsHash").ifBlank { newManualTransactionKey() },
        notes = o.optString("notes"), manuallyAdded = o.optBoolean("manuallyAdded", true),
        isMerchant = o.optBoolean("isMerchant", true), createdAt = o.optLong("createdAt", o.getLong("transactionDate"))
    )

    private fun prefsJson(context: Context, file: String): JSONObject {
        val out = JSONObject()
        context.getSharedPreferences(file, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            val typed = when (value) {
                is String -> JSONObject().put("t", "s").put("v", value)
                is Boolean -> JSONObject().put("t", "b").put("v", value)
                is Int -> JSONObject().put("t", "i").put("v", value)
                is Long -> JSONObject().put("t", "l").put("v", value)
                is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(value.map { it.toString() }))
                else -> null
            }
            if (typed != null) out.put(key, typed)
        }
        return out
    }

    private fun restorePrefs(context: Context, file: String, values: JSONObject) {
        val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear()
        values.keys().forEach { key ->
            val item = values.getJSONObject(key)
            when (item.getString("t")) {
                "s" -> editor.putString(key, item.getString("v"))
                "b" -> editor.putBoolean(key, item.getBoolean("v"))
                "i" -> editor.putInt(key, item.getInt("v"))
                "l" -> editor.putLong(key, item.getLong("v"))
                "f" -> editor.putFloat(key, item.getDouble("v").toFloat())
                "set" -> item.getJSONArray("v").let { a -> editor.putStringSet(key, (0 until a.length()).map(a::getString).toSet()) }
            }
        }
        editor.apply()
    }
}
