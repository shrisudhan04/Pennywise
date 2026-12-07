@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.analytics

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

internal data class AnalyticsGoal(
    val id: String,
    val category: String,
    val amount: Double,
    val cadence: String
)

internal const val ANALYTICS_GOALS_PREFS = "pennywise_analytics_goals"
internal const val ANALYTICS_GOALS_KEY = "goals_json"

internal fun loadAnalyticsGoals(context: Context): List<AnalyticsGoal> {
    return try {
        val raw = context.getSharedPreferences(ANALYTICS_GOALS_PREFS, Context.MODE_PRIVATE)
            .getString(ANALYTICS_GOALS_KEY, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val amount = item.optDouble("amount", 0.0)
            if (amount <= 0.0) null else AnalyticsGoal(
                id = item.optString("id"),
                category = item.optString("category", "Other"),
                amount = amount,
                cadence = item.optString("cadence", "Monthly")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun saveAnalyticsGoals(context: Context, goals: List<AnalyticsGoal>) {
    val array = JSONArray()
    goals.forEach { goal ->
        array.put(JSONObject().apply {
            put("id", goal.id)
            put("category", goal.category)
            put("amount", goal.amount)
            put("cadence", goal.cadence)
        })
    }
    context.getSharedPreferences(ANALYTICS_GOALS_PREFS, Context.MODE_PRIVATE)
        .edit().putString(ANALYTICS_GOALS_KEY, array.toString()).apply()
}

internal fun analyticsGoalRange(cadence: String, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val start = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
        when (cadence) {
            "Daily" -> Unit
            "Weekly" -> {
                val day = get(java.util.Calendar.DAY_OF_WEEK)
                val diff = (day - java.util.Calendar.MONDAY + 7) % 7
                add(java.util.Calendar.DAY_OF_MONTH, -diff)
            }
            else -> set(java.util.Calendar.DAY_OF_MONTH, 1)
        }
    }
    val end = (start.clone() as java.util.Calendar).apply {
        when (cadence) {
            "Daily" -> add(java.util.Calendar.DAY_OF_MONTH, 1)
            "Weekly" -> add(java.util.Calendar.DAY_OF_MONTH, 7)
            else -> add(java.util.Calendar.MONTH, 1)
        }
    }
    return start.timeInMillis to end.timeInMillis
}

