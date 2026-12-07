@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.categories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*

@Composable
internal fun CategoriesPage(items: List<ExpenseEntity>) {
    val totals = items.filter { it.transactionType == "EXPENSE" }
        .groupBy { it.category }.mapValues { entry -> entry.value.sumOf { it.amount } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Categories", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        items(categories) { categoryName ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(categoryName, color = Ink)
                    Text("₹${money(totals[categoryName] ?: 0.0)}", color = Muted)
                }
            }
        }
    }
}

