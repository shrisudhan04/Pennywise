@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*

@Composable
internal fun BudgetsPage(
    budgets: List<BudgetEntity>,
    transactions: List<ExpenseEntity>,
    amount: String,
    onAmount: (String) -> Unit,
    category: String,
    onCategory: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Budgets", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = onAmount,
                    label = { Text("Budget amount ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        disabledContainerColor = Color.White,
                        focusedBorderColor = Color(0xFFE85D32),
                        unfocusedBorderColor = Color(0xFFF0CDB4),
                        focusedLabelColor = Color(0xFFE85D32),
                        unfocusedLabelColor = Muted,
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        cursorColor = Color(0xFFE85D32)
                    )
                )
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        modifier = Modifier.menuAnchor(type = MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            disabledContainerColor = Color.White,
                            focusedBorderColor = Color(0xFFE85D32),
                            unfocusedBorderColor = Color(0xFFF0CDB4),
                            focusedLabelColor = Color(0xFFE85D32),
                            unfocusedLabelColor = Muted,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink,
                            cursorColor = Color(0xFFE85D32)
                        )
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        (listOf("Overall") + categories).forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    onCategory(option)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Create budget") }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
            // Budgets are monthly, so only this month's spending counts against them.
            val (monthStart, nextMonthStart) = currentMonthRangeLocalMillis()
            items(budgets) { budget ->
                val spent = transactions.filter {
                    it.transactionType == "EXPENSE" &&
                            it.transactionDate >= monthStart && it.transactionDate < nextMonthStart &&
                            (budget.category == "Overall" || it.category.equals(budget.category, ignoreCase = true))
                }.sumOf { it.amount }
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(budget.category, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { onDelete(budget.id) }) {
                                Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete budget", tint = Muted)
                            }
                        }
                        BudgetProgress(budget.category, spent, budget.amount)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BudgetProgress(category: String, spent: Double, limit: Double) {
    val ratio = if (limit > 0) (spent / limit).toFloat().coerceIn(0f, 1f) else 0f
    val animatedRatio by androidx.compose.animation.core.animateFloatAsState(
        targetValue = ratio,
        animationSpec = androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "budgetProgress-$category"
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Spent ₹${money(spent)}", color = Muted, fontSize = 12.sp)
            Text("Limit ₹${money(limit)}", color = Muted, fontSize = 12.sp)
        }
        LinearProgressIndicator(
            progress = { animatedRatio },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (ratio >= 1f) Coral else Purple,
            trackColor = Color(0xFF26324A)
        )
        if (ratio >= 0.8f) {
            Text(if (ratio >= 1f) "$category budget exceeded" else "$category budget reached 80%", color = Coral, fontSize = 11.sp)
        }
    }
}

