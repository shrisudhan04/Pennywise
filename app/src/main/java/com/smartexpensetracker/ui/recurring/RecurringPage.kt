@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.recurring

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.automation.recurringFrequencies
import com.smartexpensetracker.data.*
import com.smartexpensetracker.sms.SmsParser
import com.smartexpensetracker.ui.splits.whiteFieldColors
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*

/**
 * Recurring payments. Each one is added as a transaction on its due date (when "Add
 * automatically" is on) and can remind the day before.
 */
@Composable
internal fun RecurringPage(
    items: List<RecurringEntity>,
    onAdd: (RecurringEntity) -> Unit,
    onUpdate: (RecurringEntity) -> Unit,
    onDelete: (Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("Monthly") }
    var dueDate by remember { mutableStateOf(todayAsPickerMillis()) }
    var autoAdd by remember { mutableStateOf(true) }
    var remind by remember { mutableStateOf(true) }
    var showPicker by remember { mutableStateOf(false) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
        item { Text("Recurring payments", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it }, singleLine = true,
                        label = { Text("Subscription / payment") }, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it }, singleLine = true,
                        label = { Text("Amount ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        recurringFrequencies.forEach { option ->
                            FilterChip(selected = frequency == option, onClick = { frequency = option }, label = { Text(option) })
                        }
                    }
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Event, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Next due: ${formatPickerDate(dueDate)}")
                    }
                    LabelledSwitch("Add automatically on the due date", autoAdd) { autoAdd = it }
                    LabelledSwitch("Remind me the day before", remind) { remind = it }
                    Button(
                        onClick = {
                            val value = amount.toDoubleOrNull()
                            if (value != null && value > 0 && title.isNotBlank()) {
                                onAdd(
                                    RecurringEntity(
                                        title = title.trim(), amount = value,
                                        category = SmsParser.classify(title, ""), frequency = frequency,
                                        // 9 am on the chosen day.
                                        nextDate = pickerDateStartLocalMillis(dueDate) + 9 * 60 * 60 * 1000L,
                                        reminderEnabled = remind, autoAdd = autoAdd
                                    )
                                )
                                title = ""
                                amount = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add recurring payment") }
                }
            }
        }
        items(items, key = { it.id }) { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = Ink)
                            Text("${item.frequency} · ${item.category} · next ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(item.nextDate))}", color = Muted, fontSize = 12.sp)
                        }
                        Text("₹${money(item.amount)}", color = Coral)
                        IconButton(onClick = { onDelete(item.id) }) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Muted)
                        }
                    }
                    LabelledSwitch("Add automatically", item.autoAdd) { onUpdate(item.copy(autoAdd = it)) }
                    LabelledSwitch("Remind the day before", item.reminderEnabled) { onUpdate(item.copy(reminderEnabled = it)) }
                }
            }
        }
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueDate)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { dueDate = it }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun LabelledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
