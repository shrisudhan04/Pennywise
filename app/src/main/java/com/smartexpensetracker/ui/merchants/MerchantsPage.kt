@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.merchants

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.components.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun MerchantsPage(
    items: List<ExpenseEntity>,
    onGroup: (Set<String>, String) -> Unit
) {
    var selectedTab by remember { mutableStateOf("Merchant") }
    var searchText by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedMerchants by remember { mutableStateOf(setOf<String>()) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("Food & Dining") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var openedMerchant by remember { mutableStateOf<String?>(null) }

    val merchantTransactions = remember(items) {
        items.filter { it.transactionType.equals("EXPENSE", true) }
            .groupBy { MerchantRules.normalize(it.merchant) }
            .filterKeys { it.isNotBlank() }
    }
    val merchantNames = remember(merchantTransactions) {
        merchantTransactions.mapValues { (_, txns) ->
            txns.firstOrNull()?.merchant?.ifBlank { txns.firstOrNull()?.receiver.orEmpty() }.orEmpty()
        }
    }
    val filteredMerchants = merchantTransactions.keys
        .filter { key ->
            val displayName = merchantNames[key].orEmpty()
            searchText.isBlank() || displayName.contains(searchText, true) ||
                    merchantTransactions[key].orEmpty().any { it.category.contains(searchText, true) }
        }
        .sortedBy { merchantNames[it].orEmpty().lowercase(Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Merchant Rules",
            color = Ink,
            fontFamily = LuxurySerif,
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            "Assign a category once. Future SMS transactions from these merchants will use it automatically.",
            color = Muted,
            fontFamily = LuxurySerif,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )

        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search merchants", color = Muted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Muted) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = Color(0xFFE85D32),
                unfocusedBorderColor = Color(0xFFF0D7C5),
                focusedTextColor = Ink,
                unfocusedTextColor = Ink,
                cursorColor = Purple
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Categories", "Merchant").forEach { tab ->
                val active = selectedTab == tab
                Surface(
                    modifier = Modifier.weight(1f).clickable {
                        selectedTab = tab
                        selectionMode = false
                        selectedMerchants = emptySet()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) Purple else Color.White,
                    border = BorderStroke(1.dp, if (active) Purple else Color(0xFFF0D7C5))
                ) {
                    Text(
                        tab,
                        modifier = Modifier.padding(vertical = 11.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = if (active) Color.White else Ink,
                        fontFamily = LuxurySerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        if (selectionMode && selectedTab == "Merchant") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selectedMerchants.size} selected", color = Ink, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    selectedMerchants = if (selectedMerchants.size == filteredMerchants.size)
                        emptySet() else filteredMerchants.toSet()
                }) { Text("Select all", color = Purple) }
                TextButton(onClick = {
                    selectedMerchants = emptySet()
                    selectionMode = false
                }) { Text("Clear", color = Purple) }
            }
        }

        if (selectedTab == "Merchant") {
            // "Other" is the app's Uncategorized bucket. Blank and legacy
            // "Uncategorized" values are displayed under the same "Other" heading.
            val categoryForMerchant = merchantTransactions.mapValues { (_, txns) ->
                val mostCommon = txns.groupingBy {
                    it.category.trim().ifBlank { "Other" }
                }.eachCount().maxByOrNull { it.value }?.key ?: "Other"

                if (mostCommon.equals("Uncategorized", ignoreCase = true) ||
                    mostCommon.isBlank()
                ) "Other" else mostCommon
            }
            val uncategorizedKeys = filteredMerchants.filter {
                categoryForMerchant[it].isNullOrBlank() ||
                        categoryForMerchant[it].equals("Other", ignoreCase = true) ||
                        categoryForMerchant[it].equals("Uncategorized", ignoreCase = true)
            }
            val categorizedGroups = filteredMerchants
                .filter { it !in uncategorizedKeys }
                .groupBy { categoryForMerchant[it].orEmpty() }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                item(key = "merchant_uncategorized_title") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(category = "Other", size = 30.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Other",
                            modifier = Modifier.weight(1f),
                            color = Ink,
                            fontFamily = LuxurySerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text("${uncategorizedKeys.size} merchants", color = Muted, fontSize = 11.sp)
                    }
                }
                if (uncategorizedKeys.isEmpty()) {
                    item(key = "merchant_uncategorized_empty") {
                        Text("No merchants in Other", color = Muted, fontSize = 12.sp)
                    }
                }
                items(uncategorizedKeys, key = { "uncat_$it" }) { key ->
                    val txns = merchantTransactions[key].orEmpty()
                    val displayName = merchantNames[key].orEmpty().ifBlank { key }
                    val checked = key in selectedMerchants
                    Card(
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (selectionMode) {
                                    selectedMerchants = if (checked) selectedMerchants - key else selectedMerchants + key
                                } else openedMerchant = key
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedMerchants = selectedMerchants + key
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = if (checked) Color(0xFFFFEFE5) else Color.White),
                        border = if (checked) BorderStroke(1.dp, Purple) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectionMode) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { value ->
                                        selectedMerchants = if (value) selectedMerchants + key else selectedMerchants - key
                                        if (selectedMerchants.isEmpty()) selectionMode = false
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Purple)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(displayName, color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("${txns.size} transaction${if (txns.size == 1) "" else "s"}", color = Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                            if (!selectionMode) Icon(Icons.Default.ChevronRight, contentDescription = "View transactions", tint = Muted)
                        }
                    }
                }

                categorizedGroups.forEach { (categoryName, keys) ->
                    item(key = "merchant_category_$categoryName") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(category = categoryName, size = 30.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                categoryName,
                                modifier = Modifier.weight(1f),
                                color = Ink,
                                fontFamily = LuxurySerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            Text("${keys.size} merchants", color = Muted, fontSize = 11.sp)
                        }
                    }
                    items(keys, key = { "merchant_${categoryName}_$it" }) { key ->
                        val txns = merchantTransactions[key].orEmpty()
                        val displayName = merchantNames[key].orEmpty().ifBlank { key }
                        val checked = key in selectedMerchants
                        Card(
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedMerchants = if (checked) selectedMerchants - key else selectedMerchants + key
                                    } else openedMerchant = key
                                },
                                onLongClick = {
                                    selectionMode = true
                                    selectedMerchants = selectedMerchants + key
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = if (checked) Color(0xFFFFEFE5) else Color.White),
                            border = if (checked) BorderStroke(1.dp, Purple) else null
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { value ->
                                            selectedMerchants = if (value) selectedMerchants + key else selectedMerchants - key
                                            if (selectedMerchants.isEmpty()) selectionMode = false
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = Purple)
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(displayName, color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text("${txns.size} transaction${if (txns.size == 1) "" else "s"}", color = Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                }
                                if (!selectionMode) Icon(Icons.Default.ChevronRight, contentDescription = "View transactions", tint = Muted)
                            }
                        }
                    }
                }
                if (filteredMerchants.isEmpty()) {
                    item(key = "merchant_empty") { Text("No merchants found", color = Muted, modifier = Modifier.padding(16.dp)) }
                }
            }
        } else {
            val categoryGroups = merchantTransactions.keys
                .groupBy { key ->
                    val mostCommon = merchantTransactions[key].orEmpty()
                        .groupingBy { it.category.trim().ifBlank { "Other" } }
                        .eachCount().maxByOrNull { it.value }?.key ?: "Other"
                    if (mostCommon.equals("Uncategorized", ignoreCase = true) ||
                        mostCommon.isBlank()
                    ) "Other" else mostCommon
                }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                categoryGroups.forEach { (categoryName, keys) ->
                    val visibleKeys = keys.filter { key ->
                        searchText.isBlank() || merchantNames[key].orEmpty().contains(searchText, true)
                    }
                    if (visibleKeys.isNotEmpty()) {
                        item(key = "category_$categoryName") {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(category = categoryName, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    categoryName,
                                    modifier = Modifier.weight(1f),
                                    color = Ink,
                                    fontFamily = LuxurySerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                                Text("${visibleKeys.size} merchants", color = Muted, fontSize = 11.sp)
                            }
                        }
                        items(visibleKeys, key = { "cat_${categoryName}_$it" }) { key ->
                            val txns = merchantTransactions[key].orEmpty()
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { openedMerchant = key },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(merchantNames[key].orEmpty().ifBlank { key }, color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        Text("${txns.size} transaction${if (txns.size == 1) "" else "s"}", color = Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Muted)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode && selectedMerchants.isNotEmpty() && selectedTab == "Merchant") {
            Button(
                onClick = { showGroupDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Purple)
            ) {
                Icon(Icons.Default.Category, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Group (${selectedMerchants.size})")
            }
        }
    }

    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            containerColor = Color.White,
            titleContentColor = Ink,
            textContentColor = Ink,
            title = { Text("Group merchants", color = Ink, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${selectedMerchants.size} merchant(s) will be assigned to:", color = Muted)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { categoryExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFE8D8CC)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Ink
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                selectedCategory,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                color = Ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose category", tint = Muted)
                        }
                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false },
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .heightIn(max = 250.dp)
                                .widthIn(min = 220.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 250.dp)
                                    .verticalScroll(rememberScrollState())
                                    .background(Color.White)
                            ) {
                                (categories + items.map { it.category }.filter { it.isNotBlank() })
                                    .distinct()
                                    .forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    option,
                                                    color = Ink,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 12.sp
                                                )
                                            },
                                            onClick = {
                                                selectedCategory = option
                                                categoryExpanded = false
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onGroup(selectedMerchants.mapNotNull { merchantNames[it] }.toSet(), selectedCategory)
                    showGroupDialog = false
                    selectedMerchants = emptySet()
                    selectionMode = false
                }) { Text("Confirm", color = Purple) }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text("Cancel", color = Muted) }
            }
        )
    }

    openedMerchant?.let { key ->
        val txns = merchantTransactions[key].orEmpty()
        MerchantTransactionsDialog(
            merchantName = merchantNames[key].orEmpty().ifBlank { key },
            transactions = txns,
            onDismiss = { openedMerchant = null }
        )
    }
}

@Composable
internal fun CategoryTransactionsDialog(
    categoryName: String,
    transactions: List<ExpenseEntity>,
    onDismiss: () -> Unit
) {
    val sortedTransactions = remember(transactions) {
        transactions.sortedByDescending { it.transactionDate }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        containerColor = Color.White,
        titleContentColor = Ink,
        textContentColor = Ink,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    categoryName,
                    color = Ink,
                    fontFamily = LuxurySerif,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${sortedTransactions.size} transaction${if (sortedTransactions.size == 1) "" else "s"}",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(sortedTransactions, key = { it.id }) { txn ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(category = txn.category, size = 34.dp)
                        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
                            Text(
                                txn.receiver.ifBlank { txn.merchant.ifBlank { "Transaction" } },
                                color = Ink,
                                fontFamily = Poppins,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                                    .format(Date(txn.transactionDate)),
                                color = Muted,
                                fontFamily = Poppins,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            (if (txn.transactionType.equals("INCOME", true)) "+₹" else "−₹") + money(txn.amount),
                            color = if (txn.transactionType.equals("INCOME", true)) Green else Coral,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    HorizontalDivider(color = Color(0xFFF0E6DF))
                }
                if (sortedTransactions.isEmpty()) {
                    item {
                        Text(
                            "No transactions found for this category.",
                            color = Muted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Purple)
            }
        }
    )
}

@Composable
internal fun MerchantTransactionsDialog(
    merchantName: String,
    transactions: List<ExpenseEntity>,
    onDismiss: () -> Unit
) {
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }
    var showFromPicker by remember { mutableStateOf(false) }
    var showToPicker by remember { mutableStateOf(false) }

    val filtered = transactions.filter { txn ->
        (fromDate == null || txn.transactionDate >= pickerDateStartLocalMillis(fromDate!!)) &&
                (toDate == null || txn.transactionDate < pickerDateEndExclusiveLocalMillis(toDate!!))
    }.sortedByDescending { it.transactionDate }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        containerColor = Color.White,
        titleContentColor = Ink,
        textContentColor = Ink,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(merchantName, color = Ink, fontFamily = LuxurySerif, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Text("${filtered.size} of ${transactions.size} transactions", color = Muted, fontSize = 11.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { showFromPicker = true }, modifier = Modifier.weight(1f)) {
                        Text(fromDate?.let { formatPickerDate(it, "dd MMM yy") } ?: "From", maxLines = 1)
                    }
                    OutlinedButton(onClick = { showToPicker = true }, modifier = Modifier.weight(1f)) {
                        Text(toDate?.let { formatPickerDate(it, "dd MMM yy") } ?: "To", maxLines = 1)
                    }
                    IconButton(onClick = { fromDate = null; toDate = null }) {
                        Icon(Icons.Default.FilterAltOff, contentDescription = "Clear date filter", tint = Purple)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(filtered, key = { it.id }) { txn ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(txn.receiver.ifBlank { txn.merchant }, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "${txn.category} · ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(txn.transactionDate))}",
                                    color = Muted,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                (if (txn.transactionType.equals("INCOME", true)) "+₹" else "−₹") + money(txn.amount),
                                color = if (txn.transactionType.equals("INCOME", true)) Green else Coral,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                        HorizontalDivider(color = Color(0xFFF0E6DF))
                    }
                    if (filtered.isEmpty()) item {
                        Text("No transactions in this date range.", color = Muted, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Purple) } }
    )

    if (showFromPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = fromDate)
        DatePickerDialog(
            onDismissRequest = { showFromPicker = false },
            modifier = Modifier.background(Color.White, RoundedCornerShape(28.dp)),
            confirmButton = {
                TextButton(onClick = {
                    fromDate = state.selectedDateMillis
                    showFromPicker = false
                }) { Text("Apply", color = Purple) }
            },
            dismissButton = { TextButton(onClick = { showFromPicker = false }) { Text("Cancel") } },
            colors = DatePickerDefaults.colors(
                containerColor = Color.White,
                titleContentColor = Ink,
                headlineContentColor = Ink,
                weekdayContentColor = Muted,
                subheadContentColor = Ink,
                yearContentColor = Ink,
                currentYearContentColor = Purple,
                selectedYearContainerColor = Purple,
                selectedYearContentColor = Color.White,
                dayContentColor = Ink,
                disabledDayContentColor = Muted.copy(alpha = 0.38f),
                selectedDayContainerColor = Purple,
                selectedDayContentColor = Color.White,
                todayContentColor = Purple,
                todayDateBorderColor = Purple,
                dayInSelectionRangeContainerColor = Color(0xFFFFE9DC),
                dayInSelectionRangeContentColor = Ink,
                dividerColor = Color(0xFFF0DCCB)
            )
        ) { DatePicker(state, colors = DatePickerDefaults.colors(
            containerColor = Color.White,
            titleContentColor = Ink,
            headlineContentColor = Ink,
            weekdayContentColor = Muted,
            subheadContentColor = Ink,
            yearContentColor = Ink,
            currentYearContentColor = Purple,
            selectedYearContainerColor = Purple,
            selectedYearContentColor = Color.White,
            dayContentColor = Ink,
            disabledDayContentColor = Muted.copy(alpha = 0.38f),
            selectedDayContainerColor = Purple,
            selectedDayContentColor = Color.White,
            todayContentColor = Purple,
            todayDateBorderColor = Purple,
            dayInSelectionRangeContainerColor = Color(0xFFFFE9DC),
            dayInSelectionRangeContentColor = Ink,
            dividerColor = Color(0xFFF0DCCB)
        )) }
    }

    if (showToPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = toDate)
        DatePickerDialog(
            onDismissRequest = { showToPicker = false },
            modifier = Modifier.background(Color.White, RoundedCornerShape(28.dp)),
            confirmButton = {
                TextButton(onClick = {
                    toDate = state.selectedDateMillis
                    showToPicker = false
                }) { Text("Apply", color = Purple) }
            },
            dismissButton = { TextButton(onClick = { showToPicker = false }) { Text("Cancel") } },
            colors = DatePickerDefaults.colors(
                containerColor = Color.White,
                titleContentColor = Ink,
                headlineContentColor = Ink,
                weekdayContentColor = Muted,
                subheadContentColor = Ink,
                yearContentColor = Ink,
                currentYearContentColor = Purple,
                selectedYearContainerColor = Purple,
                selectedYearContentColor = Color.White,
                dayContentColor = Ink,
                disabledDayContentColor = Muted.copy(alpha = 0.38f),
                selectedDayContainerColor = Purple,
                selectedDayContentColor = Color.White,
                todayContentColor = Purple,
                todayDateBorderColor = Purple,
                dayInSelectionRangeContainerColor = Color(0xFFFFE9DC),
                dayInSelectionRangeContentColor = Ink,
                dividerColor = Color(0xFFF0DCCB)
            )
        ) {
            DatePicker(state, colors = DatePickerDefaults.colors(
                containerColor = Color.White,
                titleContentColor = Ink,
                headlineContentColor = Ink,
                weekdayContentColor = Muted,
                subheadContentColor = Ink,
                yearContentColor = Ink,
                currentYearContentColor = Purple,
                selectedYearContainerColor = Purple,
                selectedYearContentColor = Color.White,
                dayContentColor = Ink,
                disabledDayContentColor = Muted.copy(alpha = 0.38f),
                selectedDayContainerColor = Purple,
                selectedDayContentColor = Color.White,
                todayContentColor = Purple,
                todayDateBorderColor = Purple,
                dayInSelectionRangeContainerColor = Color(0xFFFFE9DC),
                dayInSelectionRangeContentColor = Ink,
                dividerColor = Color(0xFFF0DCCB)
            ))
        }
    }
}

