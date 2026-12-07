@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.transactions

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.smartexpensetracker.data.*
import com.smartexpensetracker.notifications.*
import com.smartexpensetracker.ui.components.*
import com.smartexpensetracker.ui.home.*
import com.smartexpensetracker.ui.splits.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun TransactionsPage(
    items: List<ExpenseEntity>,
    search: String,
    context: Context,
    onSearch: (String) -> Unit,
    /** Deletes these transactions (the app then offers Undo). */
    onDelete: (List<Long>) -> Unit,
    onDeleteAll: () -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    splits: List<SplitSummary> = emptyList(),
    splitPaymentTransactionIds: Set<Long> = emptySet(),
    onAddToSplit: (SplitSummary, List<ExpenseEntity>, Long?) -> Unit = { _, _, _ -> },
    /** Selected spends: a new split (existing null, with name and people) or added to an existing one. */
    onSplitSpends: (List<ExpenseEntity>, SplitSummary?, String, Int, List<String>) -> Unit = { _, _, _, _, _ -> },
    /** Rows for [start, end) matching a search, read from the database. Null: filter [items] in memory. */
    queryTransactions: ((Long, Long, String) -> Flow<List<ExpenseEntity>>)? = null
) {
    var selectionMode by remember { mutableStateOf(false) }
    var showChooseSplitDialog by remember { mutableStateOf(false) }
    var showSplitSpendsDialog by remember { mutableStateOf(false) }
    // Every spend in a split carries its tag, not only the first one.
    val splitByTransactionId = remember(splits) {
        splits.flatMap { s -> (s.billTransactionIds + s.split.transactionId).map { it to s } }.toMap()
    }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(search.isNotEmpty()) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var quickCategory by remember { mutableStateOf("All") }
    var filterCategory by remember { mutableStateOf("All") }
    var filterType by remember { mutableStateOf("All") }
    var filterFromDate by remember { mutableStateOf<Long?>(null) }
    var filterToDate by remember { mutableStateOf<Long?>(null) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) }

    // Use the same category source as the Add/Edit Transaction dropdown.
    // Also include categories already present on transactions so custom categories
    // entered through that dropdown remain available as quick filters.
    val quickFilters = remember(items) {
        val transactionCategories = items
            .map { it.category.trim() }
            .filter { it.isNotEmpty() }
        (listOf("All") + categories + transactionCategories)
            .distinctBy { it.lowercase(Locale.getDefault()) }
    }

    // Default Transactions view is limited to the current calendar month.
    // When the user explicitly selects a date range, that range takes precedence
    // and may include transactions from previous months. Category/type/search
    // filters are then combined with the selected date range.
    val monthStartMillis = remember {
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val nextMonthStartMillis = remember(monthStartMillis) {
        java.util.Calendar.getInstance().apply {
            timeInMillis = monthStartMillis
            add(java.util.Calendar.MONTH, 1)
        }.timeInMillis
    }
    val currentMonthTransactions = items.filter { txn ->
        txn.transactionDate >= monthStartMillis && txn.transactionDate < nextMonthStartMillis
    }
    val hasExplicitDateRange = filterFromDate != null || filterToDate != null
    // A search looks through every month; otherwise the default view is the current month.
    val wholeHistory = hasExplicitDateRange || search.isNotBlank()
    // The date range and search go to the database (indexed on transactionDate), so only the
    // rows shown are loaded; category and type filters then apply to that smaller list.
    val queryStart = filterFromDate?.let(::pickerDateStartLocalMillis) ?: if (wholeHistory) 0L else monthStartMillis
    val queryEnd = filterToDate?.let(::pickerDateEndExclusiveLocalMillis) ?: if (wholeHistory) Long.MAX_VALUE else nextMonthStartMillis
    val databaseRows: List<ExpenseEntity>? = queryTransactions?.let { query ->
        val rows by remember(queryStart, queryEnd, search.trim()) { query(queryStart, queryEnd, search.trim()) }
            .collectAsState(initial = null)
        rows
    }
    val transactionsForFilters = databaseRows ?: if (wholeHistory) items else currentMonthTransactions

    // Remembered: recomputed only when the rows or a filter change, not on every redraw.
    val filtered: List<ExpenseEntity> = remember(transactionsForFilters, search, quickCategory, filterCategory, filterType, filterFromDate, filterToDate) {
      transactionsForFilters
        .filter { txn ->
            val query = search.trim()
            query.isEmpty() ||
                    txn.merchant.contains(query, ignoreCase = true) ||
                    txn.receiver.contains(query, ignoreCase = true) ||
                    txn.category.contains(query, ignoreCase = true) ||
                    txn.bankName.contains(query, ignoreCase = true) ||
                    txn.transactionType.contains(query, ignoreCase = true) ||
                    txn.paymentMethod.contains(query, ignoreCase = true) ||
                    money(txn.amount).contains(query, ignoreCase = true)
        }
        .filter { txn ->
            quickCategory == "All" || txn.category.equals(quickCategory, ignoreCase = true)
        }
        .filter { txn -> filterCategory == "All" || txn.category.equals(filterCategory, true) }
        .filter { txn -> filterType == "All" || txn.transactionType.equals(filterType, true) }
        .filter { txn ->
            val from = filterFromDate?.let(::pickerDateStartLocalMillis)
            val toExclusive = filterToDate?.let(::pickerDateEndExclusiveLocalMillis)
            (from == null || txn.transactionDate >= from) &&
                    (toExclusive == null || txn.transactionDate < toExclusive)
        }
        .sortedByDescending { it.transactionDate }
    }
    // Paging: the list is built PAGE_SIZE rows at a time and grows as you near the end. Totals
    // and "Select all" still cover every matching transaction.
    val listState = rememberLazyListState()
    var shownCount by remember(filtered) { mutableIntStateOf(PAGE_SIZE) }
    val shown = remember(filtered, shownCount) { if (filtered.size <= shownCount) filtered else filtered.take(shownCount) }
    val dayGroups = remember(shown, splitPaymentTransactionIds) { groupByDay(shown, splitPaymentTransactionIds) }
    LaunchedEffect(listState, filtered) {
        snapshotFlow { listState.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) to it.totalItemsCount } }
            .collect { (last, total) ->
                if (total > 0 && last >= total - 15 && shownCount < filtered.size) shownCount += PAGE_SIZE
            }
    }

    // The default view shows the current month. Explicit date selections can
    // expand the list to earlier months; all other filters still apply together.
    val isDefaultAllView = quickCategory == "All" &&
            filterCategory == "All" &&
            filterType == "All" &&
            search.isBlank() &&
            filterFromDate == null &&
            filterToDate == null

    // Totals leave out repayments linked to a split; the list still shows them, struck out.
    val dashboardTransactions = remember(filtered, splitPaymentTransactionIds) { filtered.filter { it.id !in splitPaymentTransactionIds } }

    val filteredExpenseTotal = dashboardTransactions
        .filter { it.transactionType.equals("EXPENSE", ignoreCase = true) }
        .sumOf { it.amount }
    val filteredIncomeTotal = dashboardTransactions
        .filter { it.transactionType.equals("INCOME", ignoreCase = true) }
        .sumOf { it.amount }
    val filteredExpenseCount = dashboardTransactions.count {
        it.transactionType.equals("EXPENSE", ignoreCase = true)
    }
    val filteredTransactionCount = dashboardTransactions.size

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            // Warm pale-orange canvas for the Finora-inspired Transactions screen.
            .background(Navy),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
    ) {
        item(key = "title_row") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = if (selectionMode) "${selectedIds.size} selected" else "Transactions",
                        fontFamily = LuxurySerif,
                        fontSize = 29.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    )
                    if (!selectionMode) {
                        Text(
                            "Track your money activity",
                            fontFamily = LuxurySerif,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    }
                }
                if (selectionMode) {
                    TextButton(onClick = {
                        selectionMode = false
                        selectedIds = emptySet()
                    }) { Text("Cancel", fontFamily = LuxurySerif, color = Color(0xFFE94B35)) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = { showSearch = !showSearch; if (!showSearch) onSearch("") },
                            shape = RoundedCornerShape(12.dp), color = Panel
                        ) {
                            Icon(
                                Icons.Default.Search, contentDescription = "Search transactions",
                                tint = Ink, modifier = Modifier.padding(10.dp).size(19.dp)
                            )
                        }
                        Surface(
                            onClick = { showFilterSheet = true },
                            shape = RoundedCornerShape(12.dp), color = Panel
                        ) {
                            Icon(
                                Icons.Default.FilterList, contentDescription = "Filter transactions",
                                tint = Ink, modifier = Modifier.padding(10.dp).size(19.dp)
                            )
                        }
                        Box {
                            Surface(
                                onClick = { showMoreMenu = true },
                                shape = RoundedCornerShape(12.dp), color = Panel
                            ) {
                                Icon(
                                    Icons.Default.MoreVert, contentDescription = "More actions",
                                    tint = Color(0xFF555555), modifier = Modifier.padding(10.dp).size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                modifier = Modifier
                                    .background(Panel, RoundedCornerShape(12.dp))
                                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Test notification", fontFamily = LuxurySerif, fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        val now = System.currentTimeMillis()
                                        val testItem = ExpenseEntity(
                                            amount = 2700.0, merchant = "Test Salary", receiver = "Salary credit",
                                            category = "Income", transactionType = "INCOME", paymentMethod = "NEFT",
                                            bankName = "TEST BANK", transactionDate = now,
                                            smsHash = "test_notification_$now", notes = "Test notification", manuallyAdded = true
                                        )
                                        showTransactionNotification(context, testItem)
                                    }
                                )
                                DropdownMenuItem(
                                    enabled = items.isNotEmpty(),
                                    text = { Text("Delete all transactions", fontFamily = LuxurySerif, fontSize = 14.sp, color = Color(0xFFD94848)) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFD94848)) },
                                    onClick = { showMoreMenu = false; showDeleteAllDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Select transactions", fontFamily = LuxurySerif, fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Default.CheckCircleOutline, contentDescription = null) },
                                    onClick = { showMoreMenu = false; selectionMode = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!selectionMode) {
            item(key = "filtered_spending_dashboard") {
                FilteredSpendingDashboard(
                    totalSpent = filteredExpenseTotal,
                    totalIncome = filteredIncomeTotal,
                    transactionCount = filteredTransactionCount,
                    expenseCount = filteredExpenseCount,
                    isCurrentMonth = isDefaultAllView
                )
            }
        }

        item(key = "quick_filters") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 13.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                quickFilters.forEach { filter ->
                    val selected = quickCategory == filter
                    Surface(
                        onClick = { quickCategory = filter },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color(0xFFE94B35) else Color.White
                    ) {
                        Text(
                            filter,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
                            fontFamily = LuxurySerif,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFF353535),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (showSearch || search.isNotEmpty()) {
            item(key = "search_row") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                        .height(43.dp).clip(RoundedCornerShape(12.dp))
                        .background(Panel).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (search.isEmpty()) Text("Search transactions", color = Color(0xFF929292), fontFamily = LuxurySerif, fontSize = 13.sp)
                        BasicTextField(
                            value = search, onValueChange = onSearch, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = Color(0xFF202020), fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.Normal
                            ), modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { onSearch("") }, modifier = Modifier.size(25.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Muted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        if (selectionMode) {
            item(key = "bulk_row") {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    // "Add split" only when every selected transaction is income (money received).
                    val selectedItems = items.filter { it.id in selectedIds }
                    val onlyIncomeSelected = selectedItems.isNotEmpty() && selectedItems.all { it.transactionType == "INCOME" }
                    // "Split" when every selected transaction is a spend: share them with people.
                    val onlyExpenseSelected = selectedItems.isNotEmpty() && selectedItems.all { it.transactionType == "EXPENSE" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            selectedIds = if (selectedIds.size == filtered.size) emptySet() else filtered.map { it.id }.toSet()
                        }) { Text(if (selectedIds.size == filtered.size) "Deselect all" else "Select all", fontFamily = LuxurySerif) }
                        if (onlyIncomeSelected) {
                            TextButton(onClick = { showChooseSplitDialog = true }) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = Purple, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add split", fontFamily = LuxurySerif, color = Purple)
                            }
                        }
                        if (onlyExpenseSelected) {
                            TextButton(onClick = { showSplitSpendsDialog = true }) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = Purple, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Split", fontFamily = LuxurySerif, color = Purple)
                            }
                        }
                    }
                    TextButton(enabled = selectedIds.isNotEmpty(), onClick = { showBulkDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFD94848))
                        Text("Delete selected", fontFamily = LuxurySerif, color = Color(0xFFD94848))
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty_state") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 55.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = Muted, modifier = Modifier.size(38.dp))
                    Text("No transactions found", color = Ink, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("Try changing your search or filters", color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp)
                }
            }
        } else {
            dayGroups.forEach { group ->
                val dateTitle = group.title
                val dayNet = group.net
                val dayItems = group.items
                item(key = "header_${group.dayStart}", contentType = "day_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dateTitle, fontFamily = LuxurySerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Spacer(Modifier.weight(1f))
                        Text(
                            (if (dayNet >= 0) "+ " else "− ") + "₹${money(kotlin.math.abs(dayNet))}",
                            fontFamily = LuxurySerif, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = if (dayNet > 0) Color(0xFF14845A) else Muted
                        )
                    }
                }
                dayItems.forEachIndexed { index, txn ->
                    item(key = "transaction_${txn.id}", contentType = "transaction") {
                        // Each transaction is its own white card, separated from the warm screen background.
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            border = BorderStroke(1.dp, Hairline),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = txn.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + txn.id else selectedIds - txn.id
                                        }
                                    )
                                }
                                Box(Modifier.weight(1f)) {
                                    val ownSplit = splitByTransactionId[txn.id]
                                    TransactionRow(
                                        txn,
                                        inGroupedCard = true,
                                        struckOut = txn.id in splitPaymentTransactionIds,
                                        tag = when {
                                            txn.id in splitPaymentTransactionIds -> "Split payment"
                                            ownSplit != null -> "Split ${ownSplit.paidPeople}/${ownSplit.split.peopleCount}"
                                            else -> null
                                        },
                                        onClick = {
                                            if (selectionMode) {
                                                selectedIds = if (txn.id in selectedIds) selectedIds - txn.id else selectedIds + txn.id
                                            } else onEdit(txn)
                                        },
                                        onLongClick = {
                                            if (!selectionMode) {
                                                selectionMode = true
                                                selectedIds = selectedIds + txn.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Panel,
            title = { Text("Delete all transactions?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAllDialog = false
                    onDeleteAll()
                    selectionMode = false
                    selectedIds = emptySet()
                }) { Text("Delete all", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSplitSpendsDialog) {
        val chosen = items.filter { it.id in selectedIds && it.transactionType == "EXPENSE" }
        val finish = {
            showSplitSpendsDialog = false
            selectedIds = emptySet()
            selectionMode = false
        }
        SplitSpendsDialog(
            spends = chosen,
            splits = splits,
            onDismiss = { showSplitSpendsDialog = false },
            onCreate = { name, people, names -> onSplitSpends(chosen, null, name, people, names); finish() },
            onAddTo = { split -> onSplitSpends(chosen, split, split.split.name, split.split.peopleCount, emptyList()); finish() }
        )
    }

    if (showChooseSplitDialog) {
        ChooseSplitDialog(
            splits = splits,
            selectedCount = selectedIds.size,
            onDismiss = { showChooseSplitDialog = false },
            onChoose = { split, memberId ->
                onAddToSplit(split, items.filter { it.id in selectedIds && it.transactionType == "INCOME" }, memberId)
                showChooseSplitDialog = false
                selectedIds = emptySet()
                selectionMode = false
            }
        )
    }

    if (showBulkDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Panel,
            title = { Text("Delete selected transactions?") },
            text = { Text("Delete ${selectedIds.size} selected transaction(s)?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(selectedIds.toList())
                    selectedIds = emptySet()
                    selectionMode = false
                    showBulkDeleteDialog = false
                }) { Text("Delete", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showFilterSheet) {
        // Render Filter Transactions as a centered standard dialog (not a bottom sheet).
        // Dialog stays compact and does not expand when the user swipes.
        val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
        val filterPopupHeight = (screenHeightDp * 0.70f).coerceAtMost(620.dp)
        Dialog(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .height(filterPopupHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Panel)
                    .padding(top = 16.dp)
            ) {
                var categoryMenuExpanded by remember { mutableStateOf(false) }
                var filterCategorySearch by remember { mutableStateOf("") }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 8.dp)
                ) {
                    // Scrollable filter controls stay within the available sheet height.
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Filter transactions",
                            fontFamily = LuxurySerif,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )

                        Text(
                            text = "Transaction type",
                            fontFamily = LuxurySerif,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("All", "INCOME", "EXPENSE").forEach { type ->
                                val selected = filterType == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { filterType = type },
                                    label = {
                                        Text(
                                            text = if (type == "All") "All" else type.lowercase().replaceFirstChar { ch -> ch.uppercase() },
                                            fontFamily = LuxurySerif,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFE85D32),
                                        selectedLabelColor = Color.White,
                                        containerColor = Panel,
                                        labelColor = Ink
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = Hairline,
                                        selectedBorderColor = Color(0xFFE85D32)
                                    )
                                )
                            }
                        }

                        Text(
                            text = "Date range",
                            fontFamily = LuxurySerif,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            listOf("From date" to filterFromDate, "To date" to filterToDate).forEach { (label, selectedDate) ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    // Date label stays outside the input field for a cleaner form layout.
                                    Text(
                                        text = label,
                                        fontFamily = LuxurySerif,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Ink
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Panel)
                                            .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                                            .clickable {
                                                datePickerTarget = if (label == "From date") "from" else "to"
                                            }
                                            .padding(horizontal = 12.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            selectedDate?.let { formatPickerDate(it) } ?: "Select date",
                                            fontFamily = LuxurySerif,
                                            fontSize = 13.sp,
                                            color = Ink,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = "Choose $label",
                                            tint = Color(0xFFE85D32),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Category",
                            fontFamily = LuxurySerif,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )

                        ExposedDropdownMenuBox(
                            expanded = categoryMenuExpanded,
                            onExpandedChange = {
                                categoryMenuExpanded = it
                                if (it) filterCategorySearch = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = if (categoryMenuExpanded) filterCategorySearch else filterCategory,
                                onValueChange = { typed ->
                                    filterCategorySearch = typed
                                    categoryMenuExpanded = true
                                },
                                readOnly = false,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true),
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Panel,
                                    unfocusedContainerColor = Panel,
                                    disabledContainerColor = Panel,
                                    focusedBorderColor = Color(0xFFE85D32),
                                    unfocusedBorderColor = Hairline,
                                    focusedTextColor = Ink,
                                    unfocusedTextColor = Ink
                                ),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = LuxurySerif,
                                    fontSize = 14.sp
                                )
                            )

                            ExposedDropdownMenu(
                                expanded = categoryMenuExpanded,
                                onDismissRequest = { categoryMenuExpanded = false },
                                modifier = Modifier
                                    .heightIn(max = 280.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Panel)
                                    .padding(6.dp)
                            ) {
                                val matchingCategories = (listOf("All") + categories).distinct().filter {
                                    it.contains(filterCategorySearch, ignoreCase = true)
                                }
                                matchingCategories.forEach { cat ->
                                    val selected = filterCategory == cat
                                    DropdownMenuItem(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (selected) SoftTint
                                                else Color.Transparent
                                            ),
                                        text = {
                                            Text(
                                                text = cat,
                                                fontFamily = LuxurySerif,
                                                fontSize = 14.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = Ink
                                            )
                                        },
                                        onClick = {
                                            filterCategory = cat
                                            filterCategorySearch = ""
                                            categoryMenuExpanded = false
                                        },
                                        trailingIcon = if (selected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFFE85D32)) }
                                        } else null,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                    } // End of scrollable filter controls

                    // Keep Reset and Apply visible at the bottom of the sheet.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                filterCategory = "All"
                                filterType = "All"
                                filterFromDate = null
                                filterToDate = null
                                quickCategory = "All"
                                showFilterSheet = false
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Reset", fontFamily = LuxurySerif, color = Color(0xFFE85D32), fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showFilterSheet = false },
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE85D32))
                        ) {
                            Text("Apply", fontFamily = LuxurySerif, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    val filterDateToastContext = androidx.compose.ui.platform.LocalContext.current

    datePickerTarget?.let { target ->
        val initialDate = if (target == "from") filterFromDate else filterToDate
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDate)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            modifier = Modifier.background(Panel, RoundedCornerShape(28.dp)),
            colors = DatePickerDefaults.colors(
                containerColor = Panel,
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
                dayInSelectionRangeContainerColor = SoftTint,
                dayInSelectionRangeContentColor = Ink,
                dividerColor = Hairline
            ),
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { picked ->
                        // Compare calendar days the way the date picker stores them (UTC day millis),
                        // using the LOCAL date for today so early-morning picks of today are allowed.
                        val todayUtc = todayAsPickerMillis()

                        when (target) {
                            "from" -> {
                                when {
                                    picked > todayUtc -> Toast.makeText(
                                        filterDateToastContext,
                                        "From date cannot be in the future",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    filterToDate != null && picked > filterToDate!! -> Toast.makeText(
                                        filterDateToastContext,
                                        "From date cannot be after To date",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    else -> {
                                        filterFromDate = picked
                                        datePickerTarget = null
                                    }
                                }
                            }
                            "to" -> {
                                if (filterFromDate != null && picked < filterFromDate!!) {
                                    Toast.makeText(
                                        filterDateToastContext,
                                        "To date cannot be before From date",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    filterToDate = picked
                                    datePickerTarget = null
                                }
                            }
                        }
                    } ?: run { datePickerTarget = null }
                }, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("OK", fontFamily = LuxurySerif, color = Color(0xFFE85D32), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { datePickerTarget = null },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", fontFamily = LuxurySerif, color = Muted)
                }
            },
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = Panel,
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
                    dayInSelectionRangeContainerColor = SoftTint,
                    dayInSelectionRangeContentColor = Ink,
                    dividerColor = Hairline
                )
            )
        }
    }
}


/** One day of the Transactions list: its title ("Today", "Yesterday", "07 Dec 2026"), net and rows. */
private class DayGroup(val dayStart: Long, val title: String, val net: Double, val items: List<ExpenseEntity>)

/** Groups rows (newest first) by calendar day, with one Calendar and one formatter for the lot. */
private fun groupByDay(rows: List<ExpenseEntity>, excludedFromTotals: Set<Long>): List<DayGroup> {
    val calendar = java.util.Calendar.getInstance()
    fun startOfDay(millis: Long): Long = calendar.run {
        timeInMillis = millis
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        timeInMillis
    }
    val today = startOfDay(System.currentTimeMillis())
    val yesterday = calendar.run { timeInMillis = today; add(java.util.Calendar.DAY_OF_YEAR, -1); timeInMillis }
    val format = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    return rows.groupBy { startOfDay(it.transactionDate) }.map { (day, items) ->
        DayGroup(
            dayStart = day,
            title = when (day) { today -> "Today"; yesterday -> "Yesterday"; else -> format.format(Date(day)) },
            net = items.filter { it.id !in excludedFromTotals }.sumOf { if (it.transactionType == "INCOME") it.amount else -it.amount },
            items = items
        )
    }
}

/** Rows the Transactions list builds at a time. */
private const val PAGE_SIZE = 100
