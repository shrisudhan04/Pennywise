package com.smartexpensetracker.data

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

internal val builtInCategories = listOf(
    "Food & Dining", "Shopping", "Transportation", "Bills & Utilities",
    "Entertainment", "Healthcare", "Education", "Groceries", "Rent",
    "Travel", "Investments", "Transfers", "Cash Withdrawal", "Income", "Other"
)

/** The user's own categories, kept in step with the database by the ViewModel. */
internal object CustomCategories {
    var items by mutableStateOf<List<CustomCategoryEntity>>(emptyList())

    fun find(name: String): CustomCategoryEntity? = items.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
}

/** Every category for pickers and filters: the built-in ones, then the user's own, then Income and Other. */
internal val categories: List<String>
    get() {
        val custom = CustomCategories.items.map { it.name }
            .filter { name -> builtInCategories.none { it.equals(name, ignoreCase = true) } }
        return builtInCategories.dropLast(2) + custom + builtInCategories.takeLast(2)
    }

