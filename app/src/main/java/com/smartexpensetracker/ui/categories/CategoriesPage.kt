@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.components.*
import com.smartexpensetracker.ui.splits.whiteFieldColors
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*

/**
 * Spending per category, plus the user's own categories: add one with a name, icon and colour,
 * or delete one (its transactions keep the name and show the default icon).
 */
@Composable
internal fun CategoriesPage(
    items: List<ExpenseEntity>,
    custom: List<CustomCategoryEntity> = emptyList(),
    onSave: (CustomCategoryEntity) -> Unit = {},
    onDelete: (String) -> Unit = {}
) {
    val totals = remember(items) {
        items.filter { it.transactionType == "EXPENSE" }
            .groupBy { it.category }.mapValues { entry -> entry.value.sumOf { it.amount } }
    }
    var showAdd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val customNames = custom.map { it.name.lowercase() }.toSet()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "add") {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Purple)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add category")
            }
        }
        items(categories, key = { "cat-$it" }) { name ->
            val visual = categoryVisual(name)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryIconBadge(name, size = 34.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(name, color = Ink, fontSize = 15.sp)
                        if (name.lowercase() in customNames) Text("Your category", color = visual.tint, fontSize = 12.sp)
                    }
                    Text("₹${money(totals[name] ?: 0.0)}", color = Muted, fontSize = 14.sp)
                    if (name.lowercase() in customNames) {
                        IconButton(onClick = { confirmDelete = name }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete $name", tint = Coral)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) AddCategoryDialog(onDismiss = { showAdd = false }, onSave = { onSave(it); showAdd = false })

    confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Panel,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Delete \"$name\"?", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
            text = { Text("Transactions in it keep the name and show the default icon.", color = Muted) },
            confirmButton = { TextButton(onClick = { onDelete(name); confirmDelete = null }) { Text("Delete", color = Coral) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AddCategoryDialog(onDismiss: () -> Unit, onSave: (CustomCategoryEntity) -> Unit) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf(categoryIconChoices.first().first) }
    var color by remember { mutableLongStateOf(categoryColorChoices.first()) }
    val trimmed = name.trim()
    val taken = categories.any { it.equals(trimmed, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Panel,
        title = { Text("Add category", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(30) }, singleLine = true,
                    label = { Text("Name") }, isError = taken,
                    supportingText = if (taken) ({ Text("There is already a category with this name") }) else null,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                )
                Text("Icon", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                categoryIconChoices.chunked(8).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { (key, vector) ->
                            val chosen = key == icon
                            Box(
                                Modifier.size(32.dp).clip(CircleShape)
                                    .background(if (chosen) Color(color).copy(alpha = 0.18f) else Color.Transparent)
                                    .border(if (chosen) 1.5.dp else 0.dp, if (chosen) Color(color) else Color.Transparent, CircleShape)
                                    .semantics { contentDescription = "$key icon"; selected = chosen }
                                    .clickable { icon = key },
                                contentAlignment = Alignment.Center
                            ) { Icon(vector, contentDescription = null, tint = if (chosen) Color(color) else Muted, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
                Text("Colour", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categoryColorChoices.forEachIndexed { i, c ->
                        val chosen = c == color
                        Box(
                            Modifier.size(24.dp).clip(CircleShape).background(Color(c))
                                .border(if (chosen) 2.dp else 0.dp, if (chosen) Ink else Color.Transparent, CircleShape)
                                .semantics { contentDescription = "Colour ${i + 1}"; selected = chosen }
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && !taken,
                onClick = { onSave(CustomCategoryEntity(trimmed, icon, color)) }
            ) { Text("Save", color = Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
