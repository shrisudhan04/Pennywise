@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.smartexpensetracker.data.*
import com.smartexpensetracker.export.*
import com.smartexpensetracker.notifications.*
import com.smartexpensetracker.sms.*
import com.smartexpensetracker.ui.analytics.*
import com.smartexpensetracker.ui.budgets.*
import com.smartexpensetracker.ui.categories.*
import com.smartexpensetracker.ui.home.*
import com.smartexpensetracker.ui.merchants.*
import com.smartexpensetracker.ui.recurring.*
import com.smartexpensetracker.ui.settings.*
import com.smartexpensetracker.ui.sms.*
import com.smartexpensetracker.ui.splits.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.ui.transactions.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackerApp(db: ExpenseDatabase, activity: ComponentActivity) {
    val dao = db.expenseDao()
    val budgetDao = db.budgetDao()
    val recurringDao = db.recurringDao()
    val transactions by dao.observeExpenses().collectAsState(initial = emptyList())
    val allBudgets by budgetDao.observeBudgets().collectAsState(initial = emptyList())
    // A budget belongs to the month it was created in (monthKey "yyyy-MM").
    val currentMonthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    val budgets = allBudgets.filter { it.monthKey == currentMonthKey }
    val recurring by recurringDao.observeRecurring().collectAsState(initial = emptyList())
    val splitDao = db.splitDao()
    val splitRows by splitDao.observeSplits().collectAsState(initial = emptyList())
    val splitPayments by splitDao.observePayments().collectAsState(initial = emptyList())
    val splitSummaries = remember(splitRows, splitPayments, transactions) {
        buildSplitSummaries(splitRows, splitPayments, transactions)
    }
    // Transactions linked to a split as a friend's repayment: shown struck out, never counted
    // in income, expenses or net flow.
    val splitPaymentTransactionIds = remember(splitPayments) {
        splitPayments.mapNotNull { it.transactionId }.toSet()
    }
    val countedTransactions = remember(transactions, splitPaymentTransactionIds) {
        transactions.filter { it.id !in splitPaymentTransactionIds }
    }
    val income = countedTransactions.filter { it.transactionType == "INCOME" }.sumOf { it.amount }
    val expensesTotal = countedTransactions.filter { it.transactionType == "EXPENSE" }.sumOf { it.amount }
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf("Home") }
    var showEditor by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var amountText by remember { mutableStateOf("") }
    var merchantText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var transactionType by remember { mutableStateOf("EXPENSE") }
    var rememberMerchantRule by remember { mutableStateOf(false) }
    var applyCategoryToAll by remember { mutableStateOf(false) }
    var originalMerchantForRule by remember { mutableStateOf("") }
    var originalCategoryForRule by remember { mutableStateOf("Other") }
    var originalBankForRule by remember { mutableStateOf("") }
    var originalAccountForRule by remember { mutableStateOf("") }
    var originalSenderForRule by remember { mutableStateOf("") }
    var splitEnabled by remember { mutableStateOf(false) }
    var splitName by remember { mutableStateOf("") }
    var splitCountText by remember { mutableStateOf("2") }
    var isMerchant by remember { mutableStateOf(true) }
    var splitPaymentEnabled by remember { mutableStateOf(false) }
    var splitPaymentSplitId by remember { mutableStateOf<Long?>(null) }
    var search by remember { mutableStateOf("") }
    var budgetAmount by remember { mutableStateOf("") }
    var budgetCategory by remember { mutableStateOf("Overall") }
    var recurringTitle by remember { mutableStateOf("") }
    var recurringAmount by remember { mutableStateOf("") }
    var detectedSms by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }
    var showSmsReview by remember { mutableStateOf(false) }
    var smsScanning by remember { mutableStateOf(false) }
    var showScanDaysDialog by remember { mutableStateOf(false) }
    var showSmsTrackingDialog by remember { mutableStateOf(false) }
    var selectedScanDays by remember { mutableIntStateOf(7) }
    var smsEnabled by remember {
        mutableStateOf(activity.getSharedPreferences("settings", 0).getBoolean("sms_tracking", false))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(activity, "Notifications are disabled. You can enable them in Android Settings.", Toast.LENGTH_LONG).show()
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.RECEIVE_SMS] == true &&
                results[Manifest.permission.READ_SMS] == true
        smsEnabled = granted
        activity.getSharedPreferences("settings", 0).edit {
            putBoolean("sms_tracking", granted)
        }
        Toast.makeText(activity, if (granted) "SMS tracking enabled" else "SMS permissions denied", Toast.LENGTH_LONG).show()
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun openAdd() {
        editingId = null
        amountText = ""
        merchantText = ""
        category = "Other"
        transactionType = "EXPENSE"
        rememberMerchantRule = false
        applyCategoryToAll = false
        originalMerchantForRule = ""
        originalCategoryForRule = "Other"
        originalBankForRule = ""
        originalAccountForRule = ""
        originalSenderForRule = ""
        splitEnabled = false
        splitName = ""
        splitCountText = "2"
        isMerchant = true
        splitPaymentEnabled = false
        splitPaymentSplitId = null
        showEditor = true
    }

    /** Opens the editor for an existing transaction (same for Home, Transactions and fallback pages). */
    fun openEdit(item: ExpenseEntity) {
        val split = splitRows.firstOrNull { it.transactionId == item.id }
        editingId = item.id
        // A split transaction stores only the user's share; the editor shows the full bill.
        amountText = (split?.totalAmount ?: item.amount).toString()
        merchantText = item.merchant
        category = item.category
        transactionType = item.transactionType
        originalMerchantForRule = item.merchant
        originalCategoryForRule = item.category
        originalBankForRule = item.bankName
        originalAccountForRule = item.accountReference
        originalSenderForRule = item.smsSender
        rememberMerchantRule = item.smsHash.isNotBlank() && !item.manuallyAdded
        applyCategoryToAll = false
        splitEnabled = split != null
        splitName = split?.name ?: item.receiver.ifBlank { item.merchant }
        splitCountText = (split?.peopleCount ?: 2).toString()
        isMerchant = item.isMerchant
        val linked = splitPayments.firstOrNull { it.transactionId == item.id }
        splitPaymentEnabled = linked != null
        splitPaymentSplitId = linked?.splitId
        showEditor = true
    }

    fun startSmsScan(days: Int) {
        scope.launch {
            smsScanning = true
            try {
                val existingHashes = transactions.mapNotNull {
                    it.smsHash.takeIf(String::isNotBlank)
                }.toSet()

                detectedSms = scanRecentSms(
                    context = activity,
                    existingHashes = existingHashes,
                    lookbackDays = days,
                    reprocessExisting = false
                )
                showSmsReview = true

                if (detectedSms.isEmpty()) {
                    Toast.makeText(
                        activity,
                        "No new eligible debit or credit SMS found in the last $days days",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (_: SecurityException) {
                Toast.makeText(activity, "SMS permission is required", Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Toast.makeText(activity, "SMS scan failed: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            } finally {
                smsScanning = false
            }
        }
    }

    Scaffold(
        containerColor = Navy,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .background(Color(0xFFFFF1E6), RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFFF1DCCB), RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Home", "Transactions", "Analytics", "Merchants").forEach { destination ->
                        val icon = when (destination) {
                            "Home"         -> Icons.Default.Home
                            "Transactions" -> Icons.AutoMirrored.Filled.ReceiptLong
                            "Analytics"    -> Icons.Default.BarChart
                            else           -> Icons.Default.Storefront
                        }
                        val selected = page == destination
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(vertical = 7.dp, horizontal = 5.dp)
                                .background(
                                    color = if (selected) Color(0xFFE85D32) else Color.Transparent,
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable { page = destination },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = destination,
                                tint = if (selected) Color.White else Color(0xFF806F63),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(scaffoldPadding).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            when (page) {
                "Home" -> DashboardPage(
                    countedTransactions, income, expensesTotal, budgets,
                    onNavigate = { destination ->
                        if (destination == "SMS Import") showSmsTrackingDialog = true else page = destination
                    },
                    onRefreshSms = {
                        if (!smsEnabled) {
                            Toast.makeText(activity, "Enable SMS permission first", Toast.LENGTH_LONG).show()
                        } else {
                            showScanDaysDialog = true
                        }
                    },
                    onEdit = { openEdit(it) },
                    onAddTransaction = { type ->
                        openAdd()
                        transactionType = type
                    },
                    onSetGoal = { page = "Analytics" }
                )
                "Transactions" -> TransactionsPage(
                    transactions, search, context = activity, onSearch = { search = it },
                    onDelete = { id ->
                        scope.launch {
                            dao.getById(id)?.takeIf { it.isFromSms }?.let { DeletedSmsStore.remember(activity, it.smsHash) }
                            splitDao.detachTransaction(id)
                            dao.delete(id)
                        }
                    },
                    onDeleteAll = {
                        scope.launch {
                            dao.deleteAll()
                            splitDao.deleteAllPayments()
                            splitDao.deleteAllSplits()
                            DeletedSmsStore.clear(activity)
                            search = ""
                            Toast.makeText(activity, "All transactions deleted", Toast.LENGTH_LONG).show()
                        }
                    },
                    onEdit = { openEdit(it) },
                    splits = splitSummaries,
                    splitPaymentTransactionIds = splitPaymentTransactionIds,
                    onAddToSplit = { split, selected ->
                        scope.launch {
                            val added = addTransactionsToSplit(splitDao, split, selected, splitSummaries)
                            Toast.makeText(activity, added, Toast.LENGTH_LONG).show()
                        }
                    }
                )
                "Analytics" -> AnalyticsPage(
                    countedTransactions, income, expensesTotal,
                    splits = splitSummaries,
                    allTransactions = transactions,
                    onAddSplitPayment = { split, amount ->
                        scope.launch {
                            splitDao.insertPayment(
                                SplitPaymentEntity(splitId = split.split.id, amount = amount, note = "Recorded manually")
                            )
                            Toast.makeText(activity, "Payment of ₹${money(amount)} added to ${split.split.name}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRemoveSplitPayment = { payment -> scope.launch { splitDao.deletePayment(payment.id) } }
                )
                "Budgets" -> BudgetsPage(
                    budgets, countedTransactions, budgetAmount, { budgetAmount = it },
                    budgetCategory, { budgetCategory = it },
                    onSave = {
                        val value = budgetAmount.toDoubleOrNull()
                        if (value != null && value > 0) scope.launch {
                            val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                            // One budget per category per month: a new amount replaces the old one.
                            budgetDao.deleteFor(budgetCategory, month)
                            budgetDao.insert(BudgetEntity(category = budgetCategory, amount = value, monthKey = month))
                            budgetAmount = ""
                        }
                    },
                    onDelete = { id -> scope.launch { budgetDao.delete(id) } }
                )
                "Categories" -> CategoriesPage(countedTransactions)
                "Merchants" -> MerchantsPage(
                    items = countedTransactions.filter { it.isMerchant },
                    onGroup = { merchantNames, selectedCategory ->
                        scope.launch {
                            merchantNames.forEach { merchant ->
                                MerchantRules.saveCategory(activity, merchant, selectedCategory)
                            }
                            val targetKeys = merchantNames.map { MerchantRules.normalize(it) }.toSet()
                            // Fresh rows, not the on-screen list, so a concurrent edit is not overwritten.
                            dao.getAll().filter { MerchantRules.normalize(it.merchant) in targetKeys }
                                .forEach { transaction ->
                                    if (transaction.category != selectedCategory) {
                                        dao.update(transaction.copy(category = selectedCategory))
                                    }
                                }
                            Toast.makeText(
                                activity,
                                "${merchantNames.size} merchant(s) grouped as $selectedCategory",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )
                "Recurring" -> RecurringPage(
                    recurring, recurringTitle, { recurringTitle = it },
                    recurringAmount, { recurringAmount = it },
                    onSave = {
                        val value = recurringAmount.toDoubleOrNull()
                        if (value != null && value > 0 && recurringTitle.isNotBlank()) scope.launch {
                            recurringDao.insert(
                                RecurringEntity(
                                    title = recurringTitle.trim(),
                                    amount = value,
                                    category = SmsParser.classify(recurringTitle, ""),
                                    frequency = "Monthly"
                                )
                            )
                            recurringTitle = ""
                            recurringAmount = ""
                        }
                    },
                    onDelete = { id -> scope.launch { recurringDao.delete(id) } }
                )
                "SMS Import" -> Unit
                "Settings" -> SettingsPage(
                    smsEnabled,
                    onSms = { showSmsTrackingDialog = true },
                    onCsv = { exportCsv(activity, transactions) }
                )
                else -> DashboardPage(
                    countedTransactions, income, expensesTotal, budgets,
                    onNavigate = { destination ->
                        if (destination == "SMS Import") showSmsTrackingDialog = true else page = destination
                    },
                    onRefreshSms = {},
                    onAddTransaction = { type: String ->
                        openAdd()
                        transactionType = type
                    },
                    onSetGoal = { page = "Analytics" },
                    onEdit = { openEdit(it) }
                )
            }
        }

        if (showSmsTrackingDialog) {
            AlertDialog(
                onDismissRequest = { showSmsTrackingDialog = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = Color.White,
                title = {
                    Text(
                        "SMS auto tracking",
                        color = Ink,
                        fontFamily = LuxurySerif,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    SmsPage(
                        enabled = smsEnabled,
                        onScan = {
                            if (!smsEnabled) {
                                Toast.makeText(activity, "Enable SMS permission first", Toast.LENGTH_LONG).show()
                            } else {
                                showSmsTrackingDialog = false
                                showScanDaysDialog = true
                            }
                        },
                        onTestNotification = {
                            val notificationPermissionGranted =
                                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                        ContextCompat.checkSelfPermission(
                                            activity,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

                            if (!notificationPermissionGranted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                Toast.makeText(
                                    activity,
                                    "Allow notifications, then tap Test Notification again.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                val now = System.currentTimeMillis()
                                val testTransaction = ExpenseEntity(
                                    amount = 150.0,
                                    merchant = "Test Merchant",
                                    receiver = "Test Merchant",
                                    category = "Shopping",
                                    transactionType = "EXPENSE",
                                    paymentMethod = "Test Notification",
                                    bankName = "PENNYWISE TEST",
                                    transactionDate = now,
                                    smsHash = "pennywise_test_notification_$now",
                                    notes = "Sample notification only",
                                    manuallyAdded = true
                                )
                                showTransactionNotification(activity, testTransaction)
                                Toast.makeText(activity, "Test notification sent.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onToggle = {
                            if (!smsEnabled) {
                                smsPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
                                )
                            } else {
                                smsEnabled = false
                                activity.getSharedPreferences("settings", 0).edit {
                                    putBoolean("sms_tracking", false)
                                }
                            }
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showSmsTrackingDialog = false }) {
                        Text("Close", color = Purple, fontFamily = LuxurySerif)
                    }
                }
            )
        }
    }

    if (showScanDaysDialog) {
        AlertDialog(
            onDismissRequest = { showScanDaysDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text("Scan SMS history") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose how many previous days to recheck in your SMS inbox.")
                    listOf(1, 3, 7, 15, 30, 90).forEach { days ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedScanDays == days,
                                onClick = { selectedScanDays = days }
                            )
                            Text(
                                text = "Last $days ${if (days == 1) "day" else "days"}",
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val days = selectedScanDays
                    showScanDaysDialog = false
                    startSmsScan(days)
                }) { Text("Scan") }
            },
            dismissButton = {
                TextButton(onClick = { showScanDaysDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSmsReview) {
        AlertDialog(
            onDismissRequest = { showSmsReview = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text("Review detected transactions (${detectedSms.size})") },
            text = {
                if (detectedSms.isEmpty()) {
                    Text("No new eligible debit or credit transactions were found in the selected period.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(detectedSms, key = { it.smsHash }) { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.merchant, color = Ink, fontWeight = FontWeight.SemiBold)
                                    Text("${item.category} · ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(item.transactionDate))}", color = Muted, fontSize = 12.sp)
                                }
                                Text((if (item.transactionType == "INCOME") "+₹" else "−₹") + money(item.amount), color = if (item.transactionType == "INCOME") Green else Coral, fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(color = Muted.copy(alpha = 0.2f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = detectedSms.isNotEmpty(), onClick = {
                    scope.launch {
                        var saved = 0
                        detectedSms.forEach { item ->
                            val result = dao.insert(item)
                            if (result != -1L) saved++
                        }
                        detectedSms = emptyList()
                        showSmsReview = false
                        Toast.makeText(activity, "$saved transactions added", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Add All") }
            },
            dismissButton = {
                TextButton(onClick = { showSmsReview = false }) { Text("Cancel") }
            }
        )
    }

    if (showEditor) {
        // Set when the transaction being edited is a repayment linked to a split.
        val editorLinkedPayment = editingId?.let { id -> splitPayments.firstOrNull { it.transactionId == id } }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            titleContentColor = Color(0xFF0B1F3A),
            textContentColor = Color(0xFF202235),
            title = {
                Text(
                    text = if (editingId == null) "Add transaction" else "Edit transaction",
                    fontFamily = LuxurySerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color(0xFF0B1F3A)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(if (splitEnabled && transactionType == "EXPENSE") "Total bill ₹" else "Amount ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            disabledContainerColor = Color.White,
                            focusedBorderColor = Color(0xFFE85D32),
                            unfocusedBorderColor = Color(0xFFF0CDB4),
                            focusedLabelColor = Color(0xFFE85D32),
                            unfocusedLabelColor = Color(0xFF7A8495),
                            focusedTextColor = Color(0xFF182338),
                            unfocusedTextColor = Color(0xFF182338),
                            cursorColor = Color(0xFFE85D32)
                        )
                    )
                    OutlinedTextField(
                        value = merchantText,
                        onValueChange = { merchantText = it },
                        label = { Text("Merchant / receiver") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            disabledContainerColor = Color.White,
                            focusedBorderColor = Color(0xFFE85D32),
                            unfocusedBorderColor = Color(0xFFF0CDB4),
                            focusedLabelColor = Color(0xFFE85D32),
                            unfocusedLabelColor = Color(0xFF7A8495),
                            focusedTextColor = Color(0xFF182338),
                            unfocusedTextColor = Color(0xFF182338),
                            cursorColor = Color(0xFFE85D32)
                        )
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Checkbox(checked = isMerchant, onCheckedChange = { isMerchant = it })
                        Column {
                            Text("Is merchant", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Only merchants are listed in the Merchants tab", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                    if (editingId != null && originalSenderForRule.isNotBlank() && originalMerchantForRule.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Checkbox(
                                checked = rememberMerchantRule,
                                onCheckedChange = { rememberMerchantRule = it }
                            )
                            Text("Remember merchant for matching SMS", color = Ink, fontFamily = LuxurySerif, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = transactionType == "EXPENSE",
                            onClick = { transactionType = "EXPENSE" },
                            label = {
                                Text(
                                    "Expense",
                                    fontFamily = LuxurySerif,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (transactionType == "EXPENSE") Color.White else Color(0xFF0B1F3A)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE85D32),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = Color(0xFF0B1F3A)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = transactionType == "EXPENSE",
                                borderColor = Color(0xFFF0CDB4),
                                selectedBorderColor = Color(0xFFE85D32)
                            )
                        )
                        FilterChip(
                            selected = transactionType == "INCOME",
                            onClick = { transactionType = "INCOME" },
                            label = {
                                Text(
                                    "Income",
                                    fontFamily = LuxurySerif,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (transactionType == "INCOME") Color.White else Color(0xFF0B1F3A)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE85D32),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = Color(0xFF0B1F3A)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = transactionType == "INCOME",
                                borderColor = Color(0xFFF0CDB4),
                                selectedBorderColor = Color(0xFFE85D32)
                            )
                        )
                    }
                    var expanded by remember { mutableStateOf(false) }
                    var categoryInput by remember { mutableStateOf(category) }
                    val categoryFocusRequester = remember { FocusRequester() }
                    val categoryKeyboardController = LocalSoftwareKeyboardController.current
                    val paleViolet = Color(0xFFFFF1E6)
                    val selectedViolet = Color(0xFFFFE5D2)
                    val violetAccent = Color(0xFFE85D32)

                    // The category input itself is searchable; no separate search bar is shown.
                    LaunchedEffect(showEditor, editingId) {
                        categoryInput = category
                    }

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        // The field and its trailing X share the menu anchor. Never toggle
                        // the menu closed from an anchor click; only outside dismissal closes it.
                        onExpandedChange = {
                            expanded = true
                        }
                    ) {
                        OutlinedTextField(
                            value = categoryInput,
                            onValueChange = { typed ->
                                categoryInput = typed
                                category = typed.trim()
                                expanded = true
                            },
                            label = {
                                Text(
                                    "Category",
                                    fontFamily = LuxurySerif,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(
                                    type = MenuAnchorType.PrimaryEditable,
                                    enabled = true
                                )
                                .focusRequester(categoryFocusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) expanded = true
                                },
                            shape = RoundedCornerShape(10.dp),
                            trailingIcon = {
                                if (expanded) {
                                    // Show a clear button while the category dropdown is open.
                                    IconButton(
                                        onClick = {
                                            categoryInput = ""
                                            category = ""
                                            // Keep the dropdown open; blank query displays all categories.
                                            expanded = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear category",
                                            tint = Muted
                                        )
                                    }
                                } else {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = false)
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                disabledContainerColor = Color.White,
                                focusedBorderColor = violetAccent,
                                unfocusedBorderColor = Color(0xFFD8D1EA),
                                focusedLabelColor = violetAccent,
                                unfocusedLabelColor = Muted,
                                focusedTextColor = Ink,
                                unfocusedTextColor = Ink,
                                cursorColor = violetAccent
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = LuxurySerif,
                                fontSize = 13.sp,
                                color = Ink
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Search
                            )
                        )

                        // Empty search text means show every available category.
                        val filteredCategories = if (categoryInput.isBlank()) {
                            categories
                        } else {
                            categories.filter {
                                it.contains(categoryInput.trim(), ignoreCase = true)
                            }
                        }

                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier
                                .exposedDropdownSize(matchTextFieldWidth = true)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .heightIn(max = 300.dp)
                                .padding(5.dp)
                        ) {
                            filteredCategories.forEach { option ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 3.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (category.equals(option, ignoreCase = true))
                                                selectedViolet else Color.Transparent
                                        )
                                        .clickable {
                                            category = option
                                            categoryInput = option
                                            expanded = false
                                            categoryKeyboardController?.hide()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = option,
                                        fontFamily = LuxurySerif,
                                        fontWeight = if (category.equals(option, ignoreCase = true))
                                            FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 12.sp,
                                        color = Ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (category.equals(option, ignoreCase = true)) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = violetAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            val typedCategory = categoryInput.trim()
                            if (typedCategory.isNotEmpty() &&
                                categories.none { it.equals(typedCategory, ignoreCase = true) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 3.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFFFFE9D8))
                                        .clickable {
                                            category = typedCategory
                                            categoryInput = typedCategory
                                            expanded = false
                                            categoryKeyboardController?.hide()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add category",
                                        tint = violetAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = "Add '$typedCategory'",
                                        fontFamily = LuxurySerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = violetAccent
                                    )
                                }
                            }
                        }
                    }
                    if (editingId != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Checkbox(
                                checked = applyCategoryToAll,
                                onCheckedChange = { applyCategoryToAll = it }
                            )
                            Text(
                                "Apply this category to all transactions from this receiver",
                                color = Ink,
                                fontFamily = LuxurySerif,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    if (transactionType == "INCOME") {
                        SplitPaymentEditorSection(
                            enabled = splitPaymentEnabled,
                            onEnabledChange = { splitPaymentEnabled = it },
                            splits = splitSummaries,
                            chosenSplitId = splitPaymentSplitId,
                            onChoose = { splitPaymentSplitId = it.split.id }
                        )
                    } else if (editorLinkedPayment != null) {
                        // This transaction is a friend's repayment into a split.
                        val parent = splitSummaries.firstOrNull { it.split.id == editorLinkedPayment.splitId }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8)).padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Payment for split \"${parent?.split?.name ?: "Split"}\"", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("Not counted in income, expenses or net flow", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                scope.launch { splitDao.deletePayment(editorLinkedPayment.id) }
                                Toast.makeText(activity, "Removed from split", Toast.LENGTH_SHORT).show()
                            }) { Text("Remove", color = Coral, fontFamily = LuxurySerif) }
                        }
                    } else if (transactionType == "EXPENSE") {
                        SplitEditorSection(
                            enabled = splitEnabled,
                            onEnabledChange = { checked ->
                                splitEnabled = checked
                                if (checked && splitName.isBlank()) splitName = merchantText.trim()
                            },
                            name = splitName,
                            onNameChange = { splitName = it },
                            countText = splitCountText,
                            onCountChange = { splitCountText = it.filter(Char::isDigit).take(2) },
                            totalAmount = amountText.toDoubleOrNull()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsedAmount = amountText.toDoubleOrNull()
                    val wantsSplit = splitEnabled && transactionType == "EXPENSE" && editorLinkedPayment == null
                    val splitPeople = splitCountText.toIntOrNull()
                    val wantsPayment = transactionType == "INCOME" && splitPaymentEnabled
                    if (wantsSplit && (splitPeople == null || splitPeople < 2)) {
                        Toast.makeText(activity, "Enter how many people share this bill (2 or more)", Toast.LENGTH_SHORT).show()
                    } else if (wantsPayment && splitPaymentSplitId == null) {
                        Toast.makeText(activity, "Choose the split this payment is for", Toast.LENGTH_SHORT).show()
                    } else if (parsedAmount != null && parsedAmount > 0 && merchantText.isNotBlank()) {
                        // Save exactly what the category field shows: match a list name ignoring case,
                        // keep a custom name as typed, and fall back to "Other" when it was cleared.
                        val typedCategory = category.trim()
                        val finalCategory = categories.firstOrNull { it.equals(typedCategory, ignoreCase = true) }
                            ?: typedCategory.ifBlank { "Other" }
                        category = finalCategory
                        // A split keeps only the user's share on the transaction (e.g. 210 / 3 = 70).
                        val storedAmount = if (wantsSplit) shareOf(parsedAmount, splitPeople!!) else parsedAmount
                        val splitTitle = splitName.trim().ifBlank { merchantText.trim() }
                        scope.launch {
                            var savedId: Long? = editingId
                            if (editingId == null) {
                                savedId = dao.insert(
                                    ExpenseEntity(
                                        amount = storedAmount,
                                        merchant = merchantText.trim(),
                                        receiver = merchantText.trim(),
                                        category = finalCategory,
                                        transactionType = transactionType,
                                        smsHash = newManualTransactionKey(),
                                        manuallyAdded = true,
                                        isMerchant = isMerchant
                                    )
                                )
                            } else {
                                val old = dao.getById(editingId!!)
                                if (old != null) {
                                    dao.update(
                                        old.copy(
                                            amount = storedAmount,
                                            merchant = merchantText.trim(),
                                            receiver = merchantText.trim(),
                                            category = finalCategory,
                                            transactionType = transactionType,
                                            isMerchant = isMerchant
                                        )
                                    )
                                }
                            }
                            val splitTarget = savedId?.takeIf { it > 0 }
                            if (splitTarget != null) {
                                if (wantsSplit) {
                                    splitDao.saveSplit(splitTarget, splitTitle, splitPeople!!, parsedAmount)
                                } else {
                                    // Split unticked: the transaction now holds the full amount again.
                                    splitDao.splitForTransaction(splitTarget)?.let { splitDao.deleteSplit(it.id) }
                                }
                                if (transactionType == "INCOME") {
                                    val chosenSplitId = splitPaymentSplitId
                                    val keep = wantsPayment && editorLinkedPayment?.splitId == chosenSplitId
                                    if (editorLinkedPayment != null && !keep) splitDao.deletePayment(editorLinkedPayment.id)
                                    if (wantsPayment && chosenSplitId != null && !keep) {
                                        splitDao.insertPayment(
                                            SplitPaymentEntity(
                                                splitId = chosenSplitId,
                                                transactionId = splitTarget,
                                                amount = storedAmount,
                                                note = merchantText.trim()
                                            )
                                        )
                                    }
                                }
                            }
                            if (applyCategoryToAll && editingId != null) {
                                // Apply the selected category to every transaction from this receiver/merchant.
                                val editedTransaction = dao.getById(editingId!!)
                                val targetReceiver = (editedTransaction?.receiver?.takeIf { it.isNotBlank() }
                                    ?: editedTransaction?.merchant.orEmpty()).trim()

                                if (targetReceiver.isNotBlank()) {
                                    MerchantRules.saveCategory(activity, targetReceiver, finalCategory)
                                    // Read fresh rows: the on-screen list can still hold the pre-edit copy of the
                                    // transaction just saved, and writing that back would undo the edit.
                                    dao.getAll().forEach { transaction ->
                                        val transactionReceiver = (transaction.receiver.takeIf { it.isNotBlank() }
                                            ?: transaction.merchant).trim()
                                        if (transactionReceiver.equals(targetReceiver, ignoreCase = true) &&
                                            transaction.category != finalCategory
                                        ) {
                                            dao.update(transaction.copy(category = finalCategory))
                                        }
                                    }
                                }
                            }
                            if (rememberMerchantRule && originalMerchantForRule.isNotBlank()) {
                                MerchantRules.saveLearning(
                                    context = activity,
                                    bankName = originalBankForRule,
                                    accountReference = originalAccountForRule,
                                    smsSender = originalSenderForRule,
                                    originalDescriptor = originalMerchantForRule,
                                    learnedMerchant = merchantText.trim(),
                                    learnedCategory = finalCategory
                                )
                                Toast.makeText(activity, "Merchant learning rule saved", Toast.LENGTH_SHORT).show()
                            }
                            showEditor = false
                            editingId = null
                        }
                    } else {
                        Toast.makeText(activity, "Enter a valid amount and merchant", Toast.LENGTH_SHORT).show()
                    }
                }, shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)) {
                    Text("Save", fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, color = Color(0xFFE85D32))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditor = false },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", fontFamily = LuxurySerif, fontWeight = FontWeight.Medium, color = Color(0xFF806F63))
                }
            }
        )
    }
}

