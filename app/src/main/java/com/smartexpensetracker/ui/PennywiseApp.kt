@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.smartexpensetracker.MainActivity
import com.smartexpensetracker.data.*
import com.smartexpensetracker.export.*
import com.smartexpensetracker.notifications.*
import com.smartexpensetracker.security.AppLock
import com.smartexpensetracker.sms.*
import com.smartexpensetracker.ui.analytics.*
import com.smartexpensetracker.ui.budgets.*
import com.smartexpensetracker.ui.categories.*
import com.smartexpensetracker.ui.editor.GoalProgress
import com.smartexpensetracker.ui.editor.TransactionEditorDialog
import com.smartexpensetracker.ui.editor.TransactionEditorState
import com.smartexpensetracker.ui.editor.previewMyAmount
import com.smartexpensetracker.ui.home.*
import com.smartexpensetracker.ui.merchants.*
import com.smartexpensetracker.ui.recurring.*
import com.smartexpensetracker.ui.settings.*
import com.smartexpensetracker.ui.sms.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.ui.transactions.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The whole app: bottom navigation, pages and pop-ups. State and data writes live in [AppViewModel]. */
@Composable
internal fun TrackerApp(vm: AppViewModel, activity: MainActivity) {
    val transactions by vm.transactions.collectAsState()
    val allBudgets by vm.budgets.collectAsState()
    val recurring by vm.recurring.collectAsState()
    val splitPayments by vm.splitPayments.collectAsState()
    val goals by vm.goals.collectAsState()
    // Splits, totals and suggestions are worked out by the ViewModel on a background thread.
    val overview by vm.overview.collectAsState()
    // A budget belongs to the month it was created in (monthKey "yyyy-MM").
    val currentMonthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    val budgets = remember(allBudgets, currentMonthKey) { allBudgets.filter { it.monthKey == currentMonthKey } }
    val splitSummaries = overview.splitSummaries
    // Transactions linked to a split as a friend's repayment: shown struck out, never counted
    // in income, expenses or net flow.
    val splitPaymentTransactionIds = overview.splitPaymentTransactionIds
    val countedTransactions = overview.counted
    val splitSuggestions = overview.suggestions
    val income = overview.income
    val expensesTotal = overview.expenses
    val customCategories = com.smartexpensetracker.data.CustomCategories.items
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    /** Deletes, then offers Undo for a few seconds. */
    fun deleteWithUndo(ids: List<Long>) {
        scope.launch {
            val undo = vm.deleteTransactions(ids)
            if (undo.count == 0) return@launch
            val result = snackbar.showSnackbar(
                message = if (undo.count == 1) "Transaction deleted" else "${undo.count} transactions deleted",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) vm.undoDelete(undo)
        }
    }
    fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()

    var search by remember { mutableStateOf("") }
    var budgetAmount by remember { mutableStateOf("") }
    var budgetCategory by remember { mutableStateOf("Overall") }
    var detectedSms by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }
    var showSmsReview by remember { mutableStateOf(false) }
    var smsScanning by remember { mutableStateOf(false) }
    var showScanDaysDialog by remember { mutableStateOf(false) }
    var showSmsTrackingDialog by remember { mutableStateOf(false) }
    var selectedScanDays by remember { mutableIntStateOf(7) }
    var smsEnabled by remember {
        mutableStateOf(activity.getSharedPreferences("settings", 0).getBoolean("sms_tracking", false))
    }
    var appLockEnabled by remember { mutableStateOf(AppLock.isEnabled(activity)) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) toast("Notifications are disabled. You can enable them in Android Settings.")
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.RECEIVE_SMS] == true &&
                results[Manifest.permission.READ_SMS] == true
        smsEnabled = granted
        activity.getSharedPreferences("settings", 0).edit { putBoolean("sms_tracking", granted) }
        toast(if (granted) "SMS tracking enabled" else "SMS permissions denied")
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Reminders, budget alerts and the monthly summary need notifications on Android 13+.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !activity.getSharedPreferences("settings", 0).getBoolean("asked_notifications", false)
        ) {
            activity.getSharedPreferences("settings", 0).edit { putBoolean("asked_notifications", true) }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val (json, counts) = vm.backup()
                withContext(Dispatchers.IO) {
                    activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open the file")
                }
                toast("Backed up $counts")
            } catch (e: Exception) {
                toast("Backup failed: ${e.localizedMessage}")
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri
    }

    fun startSmsScan(days: Int) {
        scope.launch {
            smsScanning = true
            try {
                val existingHashes = transactions.mapNotNull { it.smsHash.takeIf(String::isNotBlank) }.toSet()
                detectedSms = scanRecentSms(
                    context = activity,
                    existingHashes = existingHashes,
                    lookbackDays = days,
                    reprocessExisting = false
                )
                showSmsReview = true
                if (detectedSms.isEmpty()) toast("No new eligible debit or credit SMS found in the last $days days")
            } catch (_: SecurityException) {
                toast("SMS permission is required")
            } catch (error: Exception) {
                toast("SMS scan failed: ${error.localizedMessage}")
            } finally {
                smsScanning = false
            }
        }
    }

    // Back from any other page returns to Home instead of closing the app.
    BackHandler(enabled = vm.page != "Home") { vm.page = "Home" }

    val onNavigate: (String) -> Unit = { destination ->
        if (destination == "SMS Import") showSmsTrackingDialog = true else vm.page = destination
    }

    Scaffold(
        containerColor = Navy,
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, containerColor = Ink, contentColor = Navy, actionColor = Purple, shape = RoundedCornerShape(12.dp))
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .background(SoftTint, RoundedCornerShape(16.dp))
                        .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Home", "Transactions", "Analytics", "Merchants").forEach { destination ->
                        val icon = when (destination) {
                            "Home" -> Icons.Default.Home
                            "Transactions" -> Icons.AutoMirrored.Filled.ReceiptLong
                            "Analytics" -> Icons.Default.BarChart
                            else -> Icons.Default.Storefront
                        }
                        val selected = (if (vm.page in MenuPages) "Home" else vm.page) == destination
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(vertical = 7.dp, horizontal = 5.dp)
                                .background(
                                    color = if (selected) Color(0xFFE85D32) else Color.Transparent,
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable { vm.page = destination },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = destination,
                                tint = if (selected) Color.White else Muted,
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
            // The ☰ menu pages open as pop-ups over Home.
            when (if (vm.page in MenuPages) "Home" else vm.page) {
                "Transactions" -> TransactionsPage(
                    transactions, search, context = activity, onSearch = { search = it },
                    onDelete = ::deleteWithUndo,
                    onDeleteAll = {
                        scope.launch {
                            vm.deleteAllTransactions()
                            search = ""
                            toast("All transactions deleted")
                        }
                    },
                    onEdit = vm::openEdit,
                    splits = splitSummaries,
                    splitPaymentTransactionIds = splitPaymentTransactionIds,
                    onAddToSplit = { split, selected, memberId ->
                        scope.launch { toast(vm.addToSplit(split, selected, memberId, splitSummaries)) }
                    },
                    onSplitSpends = { selected, existing, name, people, names ->
                        scope.launch { toast(vm.splitSpends(selected, existing, name, people, names)) }
                    },
                    queryTransactions = vm::filteredTransactions
                )
                "Analytics" -> AnalyticsPage(
                    countedTransactions, income, expensesTotal,
                    splits = splitSummaries,
                    allTransactions = transactions,
                    suggestions = splitSuggestions,
                    onAddSplitPayment = { split, memberId, amount -> scope.launch { toast(vm.addSplitPayment(split, memberId, amount)) } },
                    onRemoveSplitPayment = { payment -> scope.launch { vm.removeSplitPayment(payment) } },
                    onMarkPaid = { split, member -> scope.launch { toast(vm.markPaid(split, member)) } },
                    onAcceptSuggestion = { suggestion -> scope.launch { toast(vm.acceptSuggestion(suggestion)) } },
                    onDismissSuggestion = vm::dismissSuggestion,
                    goals = goals,
                    onSaveGoal = { goal -> scope.launch { vm.saveGoal(goal) } },
                    onDeleteGoal = { goal -> scope.launch { vm.deleteGoal(goal) } },
                    settleUp = overview.settleUp,
                    onUpdateSplitPeople = { split, drafts -> scope.launch { toast(vm.updateSplitPeople(split, drafts)) } },
                    onDeleteSplit = { split -> scope.launch { toast(vm.deleteSplit(split)) } }
                )
                "Merchants" -> MerchantsPage(
                    items = countedTransactions.filter { it.isMerchant },
                    onGroup = { merchantNames, selectedCategory ->
                        scope.launch {
                            vm.groupMerchants(merchantNames, selectedCategory)
                            toast("${merchantNames.size} merchant(s) grouped as $selectedCategory")
                        }
                    }
                )
                "SMS Import" -> Unit
                else -> DashboardPage(
                    countedTransactions, income, expensesTotal, budgets,
                    onNavigate = onNavigate,
                    onRefreshSms = {
                        if (!smsEnabled) toast("Enable SMS permission first") else showScanDaysDialog = true
                    },
                    onEdit = vm::openEdit,
                    onAddTransaction = { type -> vm.openAdd(type) },
                    onSetGoal = { vm.page = "Analytics" }
                )
            }
        }

        if (vm.page in MenuPages) {
            MenuPagePopup(
                title = if (vm.page == "Recurring") "Recurring payments" else vm.page,
                onDismiss = { vm.page = "Home" }
            ) {
                when (vm.page) {
                        "Budgets" -> BudgetsPage(
                            budgets, countedTransactions, budgetAmount, { budgetAmount = it },
                            budgetCategory, { budgetCategory = it },
                            onSave = {
                                val value = budgetAmount.toDoubleOrNull()
                                if (value != null && value > 0) scope.launch {
                                    vm.saveBudget(budgetCategory, value)
                                    budgetAmount = ""
                                }
                            },
                            onDelete = { id -> scope.launch { vm.deleteBudget(id) } }
                        )
                        "Categories" -> CategoriesPage(
                            countedTransactions, customCategories,
                            onSave = { category -> scope.launch { vm.saveCategory(category); toast("${category.name} added") } },
                            onDelete = { name -> scope.launch { vm.deleteCategory(name) } }
                        )
                        "Recurring" -> RecurringPage(
                            items = recurring,
                            onAdd = { item -> scope.launch { toast(vm.saveRecurring(item)) } },
                            onUpdate = { item -> scope.launch { vm.updateRecurring(item) } },
                            onDelete = { id -> scope.launch { vm.deleteRecurring(id) } }
                        )
                        "Settings" -> SettingsPage(
                            sms = smsEnabled,
                            onSms = { showSmsTrackingDialog = true },
                            onCsv = { exportCsv(activity, transactions) },
                            onBackup = {
                                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                backupLauncher.launch("pennywise-backup-$stamp.json")
                            },
                            onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                            theme = AppTheme.mode,
                            onTheme = { mode -> AppTheme.setMode(activity, mode) },
                            appLock = appLockEnabled,
                            onAppLock = { enable ->
                                if (!AppLock.isAvailable(activity)) {
                                    toast("Set a screen lock (PIN, pattern or fingerprint) in Android settings first")
                                } else {
                                    activity.confirmIdentity { ok ->
                                        if (ok) {
                                            AppLock.setEnabled(activity, enable)
                                            appLockEnabled = enable
                                            toast(if (enable) "App lock on" else "App lock off")
                                        } else {
                                            toast("Not confirmed, so App lock was not changed")
                                        }
                                    }
                                }
                            }
                        )
                }
            }
        }

        if (showSmsTrackingDialog) {
            AlertDialog(
                onDismissRequest = { showSmsTrackingDialog = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = Panel,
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
            containerColor = Panel,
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
            containerColor = Panel,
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
                        val saved = vm.addTransactions(detectedSms)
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

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = Panel,
            title = { Text("Restore backup?", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
            text = { Text("All transactions, budgets, recurring payments and splits on this phone are replaced by the ones in the backup. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        try {
                            val text = withContext(Dispatchers.IO) {
                                activity.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                                    ?: error("Could not open the file")
                            }
                            toast("Restored ${vm.restore(text)}")
                        } catch (e: Exception) {
                            toast("Restore failed: ${e.localizedMessage}")
                        }
                    }
                }) { Text("Replace my data", color = Coral) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }

    // Goals are kept by the Analytics page; read them again each time the pop-up opens.
    val editorGoals = goals
    var editPeopleForTransaction by remember { mutableStateOf<Long?>(null) }
    if (vm.editor.visible) {
        TransactionEditorDialog(
            state = vm.editor,
            splitSummaries = splitSummaries,
            splitPayments = splitPayments,
            onSave = { scope.launch { vm.saveEditor().forEach(::toast) } },
            onRemoveLinkedPayment = { id ->
                splitPayments.firstOrNull { it.id == id }?.let { payment -> scope.launch { vm.removeSplitPayment(payment) } }
                toast("Removed from split")
            },
            goalProgress = editorGoalProgress(vm.editor, editorGoals, countedTransactions),
            onRemoveFromSplit = { id -> scope.launch { toast(vm.removeSpendFromSplit(id)) } },
            onEditSplitPeople = { id -> editPeopleForTransaction = id }
        )
    }
    splitSummaries.firstOrNull { s -> editPeopleForTransaction?.let { it in s.billTransactionIds } == true }?.let { summary ->
        com.smartexpensetracker.ui.splits.EditSplitPeopleDialog(
            summary = summary,
            onDismiss = { editPeopleForTransaction = null },
            onSave = { drafts ->
                editPeopleForTransaction = null
                vm.editor.visible = false
                scope.launch { toast(vm.updateSplitPeople(summary, drafts)) }
            }
        )
    }
}

/**
 * The spending goals this expense counts towards (same category), measured over the goal's period
 * around the transaction's date, with what the pop-up currently shows included.
 */
private fun editorGoalProgress(
    editor: TransactionEditorState,
    goals: List<AnalyticsGoal>,
    counted: List<ExpenseEntity>
): List<GoalProgress> {
    if (editor.transactionType != "EXPENSE") return emptyList()
    val category = editor.category.trim()
    return goals.filter { it.category.equals(category, ignoreCase = true) }.map { goal ->
        val (start, end) = analyticsGoalRange(goal.cadence, editor.transactionDate)
        val others = counted.filter {
            it.id != editor.editingId && it.transactionType == "EXPENSE" &&
                    it.category.equals(goal.category, ignoreCase = true) && it.transactionDate >= start && it.transactionDate < end
        }.sumOf { it.amount }
        GoalProgress("${goal.cadence} goal · ${goal.category}", others + editor.previewMyAmount(), goal.amount)
    }
}

/** Pages opened from the ☰ menu on Home; they show as pop-ups, not full pages. */
private val MenuPages = setOf("Budgets", "Recurring", "Categories", "Settings")

/** A tall pop-up holding one of the ☰ menu pages, with its title and a close button. */
@Composable
private fun MenuPagePopup(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f),
            shape = RoundedCornerShape(16.dp),
            color = Navy
        ) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Ink, fontFamily = LuxurySerif, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close", tint = Muted) }
                }
                Box(Modifier.fillMaxSize().padding(end = 8.dp)) { content() }
            }
        }
    }
}
