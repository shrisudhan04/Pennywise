@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.merchants.*
import com.smartexpensetracker.ui.splits.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*
import com.smartexpensetracker.automation.MonthSummary
import com.smartexpensetracker.automation.summarizeMonth
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

@Composable
internal fun AnalyticsPage(
    items: List<ExpenseEntity>,
    income: Double,
    total: Double,
    splits: List<SplitSummary> = emptyList(),
    allTransactions: List<ExpenseEntity> = items,
    suggestions: List<SplitSuggestion> = emptyList(),
    onAddSplitPayment: (SplitSummary, Long?, Double) -> Unit = { _, _, _ -> },
    onRemoveSplitPayment: (SplitPaymentEntity) -> Unit = {},
    onMarkPaid: (SplitSummary, SplitMemberEntity) -> Unit = { _, _ -> },
    onAcceptSuggestion: (SplitSuggestion) -> Unit = {},
    onDismissSuggestion: (SplitSuggestion) -> Unit = {}
) {
    // This month so far, and last month in full, compared with the month before each.
    val monthSummaries = remember(items) {
        val now = System.currentTimeMillis()
        summarizeMonth(items, now, 0) to summarizeMonth(items, now, 1)
    }
    var showAddSplitPayment by remember { mutableStateOf(false) }
    var openedSplitId by remember { mutableStateOf<Long?>(null) }
    var selectedTab by remember { mutableStateOf("By Categories") }
    var selectedType by remember { mutableStateOf("EXPENSE") }
    val currentCalendar = remember { java.util.Calendar.getInstance() }
    var selectedYear by remember { mutableIntStateOf(currentCalendar.get(java.util.Calendar.YEAR)) }
    var selectedMonths by remember { mutableStateOf(setOf(currentCalendar.get(java.util.Calendar.MONTH) + 1)) }
    var yearMenu by remember { mutableStateOf(false) }
    var monthMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var goals by remember { mutableStateOf(loadAnalyticsGoals(context)) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var goalCategory by remember { mutableStateOf(categories.first()) }
    var goalCadence by remember { mutableStateOf("Monthly") }
    var goalAmount by remember { mutableStateOf("") }
    var goalCategoryMenu by remember { mutableStateOf(false) }
    var goalCadenceMenu by remember { mutableStateOf(false) }
    var expandedDeleteGoalId by remember { mutableStateOf<String?>(null) }
    var selectedCategoryForTransactions by remember { mutableStateOf<String?>(null) }
    var selectedGoalForTransactions by remember { mutableStateOf<AnalyticsGoal?>(null) }
    val availableGoalCategories = categories.filter { category ->
        goals.none { it.category == category && it.cadence == goalCadence }
    }

    val monthLabels = remember {
        (1..12).associateWith { month ->
            SimpleDateFormat("MMMM", Locale.getDefault()).format(
                // Day 1 first: setting February on the 30th would otherwise roll over into March.
                java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.DAY_OF_MONTH, 1)
                    set(java.util.Calendar.MONTH, month - 1)
                }.time
            )
        }
    }
    val availableYears = remember(items) {
        (items.map {
            java.util.Calendar.getInstance().apply { timeInMillis = it.transactionDate }
                .get(java.util.Calendar.YEAR)
        } + currentCalendar.get(java.util.Calendar.YEAR))
            .distinct()
            .sortedDescending()
    }
    val filtered = remember(items, selectedYear, selectedMonths) {
        items.filter { transaction ->
            val transactionCalendar = java.util.Calendar.getInstance().apply {
                timeInMillis = transaction.transactionDate
            }
            transactionCalendar.get(java.util.Calendar.YEAR) == selectedYear &&
                    transactionCalendar.get(java.util.Calendar.MONTH) + 1 in selectedMonths
        }.sortedByDescending { it.transactionDate }
    }
    val visibleItems = filtered.filter { it.transactionType.equals(selectedType, true) }
    val visibleTotal = visibleItems.sumOf { it.amount }
    val categoryTotals = visibleItems.groupBy { it.category.ifBlank { "Other" } }
        .mapValues { (_, rows) -> rows.sumOf { it.amount } }
        .toList().sortedByDescending { it.second }
    val palette = listOf(
        Color(0xFFE85D32), Color(0xFF159B68), Color(0xFF3986C8),
        Color(0xFF8B6CCB), Color(0xFFE0A13A), Color(0xFFCA6680), Color(0xFF5C9C9A)
    )
    val periodIncome = filtered.filter { it.transactionType == "INCOME" }.sumOf { it.amount }
    val periodExpense = filtered.filter { it.transactionType == "EXPENSE" }.sumOf { it.amount }
    val net = periodIncome - periodExpense
    val selectedMonthKey = selectedMonths.sorted().joinToString(",")
    val animationKey = "$selectedTab-$selectedType-$selectedYear-$selectedMonthKey"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 100.dp)
    ) {
        item {
            Text("Analytics", color = Ink, fontFamily = LuxurySerif, fontSize = 30.sp, fontWeight = FontWeight.Medium)
        }
        item(key = "month_summary") { MonthSummaryCard(monthSummaries.first, monthSummaries.second) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("By Categories", "Dynamics", "Net Income").forEach { tab ->
                    val selected = selectedTab == tab
                    Surface(
                        modifier = Modifier.weight(1f).height(38.dp).clickable { selectedTab = tab },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) Color(0xFFE85D32) else Color.White
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(tab, color = if (selected) Color.White else Color(0xFF6F625B), fontFamily = Poppins, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box {
                    Surface(
                        onClick = { yearMenu = true },
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White
                    ) {
                        Row(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("$selectedYear", color = Ink, fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.ExpandMore, null, tint = Ink, modifier = Modifier.size(17.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = yearMenu,
                        onDismissRequest = { yearMenu = false },
                        modifier = Modifier.background(Color.White, RoundedCornerShape(10.dp)),
                        containerColor = Color.White
                    ) {
                        availableYears.forEach { year ->
                            DropdownMenuItem(
                                text = { Text(year.toString(), fontFamily = Poppins, fontSize = 12.sp, color = if (selectedYear == year) Coral else Ink) },
                                onClick = { selectedYear = year; yearMenu = false }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { monthMenu = true },
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            val monthLabel = when {
                                selectedMonths.size == 12 -> "All months"
                                selectedMonths.isEmpty() -> "Select months"
                                selectedMonths.size <= 2 -> selectedMonths.sorted().joinToString(", ") { monthLabels[it].orEmpty().take(3) }
                                else -> "${selectedMonths.size} months selected"
                            }
                            Text(monthLabel, modifier = Modifier.weight(1f), color = Ink, fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Icon(Icons.Default.ExpandMore, null, tint = Ink, modifier = Modifier.size(17.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = monthMenu,
                        onDismissRequest = { monthMenu = false },
                        modifier = Modifier.background(Color.White, RoundedCornerShape(10.dp)).heightIn(max = 360.dp).widthIn(min = 190.dp),
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("All months", fontFamily = Poppins, color = Ink, fontSize = 12.sp) },
                            trailingIcon = {
                                Checkbox(
                                    checked = selectedMonths.size == 12,
                                    onCheckedChange = { checked -> selectedMonths = if (checked) (1..12).toSet() else emptySet() },
                                    colors = CheckboxDefaults.colors(checkedColor = Coral)
                                )
                            },
                            onClick = { selectedMonths = if (selectedMonths.size == 12) emptySet() else (1..12).toSet() }
                        )
                        HorizontalDivider(color = Color(0xFFF0E6DF))
                        monthLabels.forEach { (monthNumber, monthName) ->
                            DropdownMenuItem(
                                text = { Text(monthName, fontFamily = Poppins, color = Ink, fontSize = 12.sp) },
                                trailingIcon = {
                                    Checkbox(
                                        checked = monthNumber in selectedMonths,
                                        onCheckedChange = { checked ->
                                            selectedMonths = if (checked) selectedMonths + monthNumber else selectedMonths - monthNumber
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = Coral)
                                    )
                                },
                                onClick = {
                                    selectedMonths = if (monthNumber in selectedMonths) selectedMonths - monthNumber else selectedMonths + monthNumber
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("EXPENSE" to "Expenses", "INCOME" to "Income").forEach { (type, label) ->
                        val selected = selectedType == type
                        Surface(
                            modifier = Modifier.clickable { selectedType = type },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Color(0xFFE85D32) else Color.White
                        ) {
                            Text(label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp), color = if (selected) Color.White else Color(0xFF6F625B), fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            "By Categories" -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (selectedType == "EXPENSE") "Total Expenses" else "Total Income", color = Muted, fontFamily = Poppins, fontSize = 12.sp)
                            AnimatedAnalyticsAmount(visibleTotal, animationKey, color = Ink, fontSize = 32.sp)
                            Spacer(Modifier.height(10.dp))
                            if (categoryTotals.isEmpty() || visibleTotal <= 0.0) {
                                Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                                    Text("No ${if (selectedType == "EXPENSE") "expenses" else "income"} in this period", color = Muted, fontFamily = Poppins, fontSize = 12.sp)
                                }
                            } else {
                                PennywiseDonutChart(values = categoryTotals.map { it.second }, colors = categoryTotals.indices.map { palette[it % palette.size] }, animationKey = animationKey)
                            }
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("Category breakdown", color = Ink, fontFamily = LuxurySerif, fontSize = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                            if (categoryTotals.isEmpty()) {
                                Text("Your category details will appear here.", color = Muted, fontFamily = Poppins, fontSize = 12.sp, modifier = Modifier.padding(vertical = 14.dp))
                            }
                            categoryTotals.forEachIndexed { index, (name, amount) ->
                                val percent = if (visibleTotal > 0) amount / visibleTotal * 100.0 else 0.0
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedCategoryForTransactions = name }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(palette[index % palette.size].copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                        Icon(analyticsCategoryIcon(name), null, tint = palette[index % palette.size], modifier = Modifier.size(19.dp))
                                    }
                                    Column(Modifier.weight(1f).padding(start = 11.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(name, color = Ink, fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Spacer(Modifier.width(7.dp))
                                            AnimatedAnalyticsPercent(percent, animationKey)
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        val targetProgress = (percent / 100.0).toFloat().coerceIn(0f, 1f)
                                        val progress = remember { androidx.compose.animation.core.Animatable(0f) }
                                        androidx.compose.runtime.LaunchedEffect(animationKey, targetProgress) {
                                            progress.snapTo(0f)
                                            progress.animateTo(targetProgress, androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                                        }
                                        val animatedProgress = progress.value
                                        LinearProgressIndicator(progress = { animatedProgress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)), color = palette[index % palette.size], trackColor = Color(0xFFF4EEE9))
                                    }
                                    AnimatedAnalyticsAmount(amount, animationKey, color = Ink, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                                }
                                if (index != categoryTotals.lastIndex) HorizontalDivider(color = Color(0xFFF3ECE6))
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Goals", color = Ink, fontFamily = LuxurySerif, fontSize = 21.sp)
                        Button(
                            onClick = {
                                goalAmount = ""
                                goalCadence = "Monthly"
                                goalCategory = categories.firstOrNull { category ->
                                    goals.none { it.category == category && it.cadence == "Monthly" }
                                } ?: categories.first()
                                showAddGoalDialog = true
                            },
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Coral)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add goal", fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (goals.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                "Set a daily, weekly or monthly spending goal to track your progress.",
                                color = Muted,
                                fontFamily = Poppins,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            )
                        }
                    }
                }
                items(goals, key = { "goal-${it.id}" }) { goal ->
                    val range = analyticsGoalRange(goal.cadence, System.currentTimeMillis())
                    val spent = items.asSequence()
                        .filter { it.transactionType.equals("EXPENSE", true) }
                        .filter { it.category.equals(goal.category, true) }
                        .filter { it.transactionDate >= range.first && it.transactionDate < range.second }
                        .sumOf { it.amount }
                    val ratio = (spent / goal.amount).toFloat().coerceIn(0f, 1f)
                    val progress = remember(goal.id) { androidx.compose.animation.core.Animatable(0f) }
                    androidx.compose.runtime.LaunchedEffect(goal.id, spent, goal.amount) {
                        progress.snapTo(0f)
                        progress.animateTo(ratio, androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Panel),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().combinedClickable(
                                    onClick = { selectedGoalForTransactions = goal },
                                    onLongClick = {
                                        expandedDeleteGoalId = if (expandedDeleteGoalId == goal.id) null else goal.id
                                    }
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    analyticsCategoryIcon(goal.category),
                                    contentDescription = goal.category,
                                    tint = Coral,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(goal.category, color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${goal.cadence} goal", color = Muted, fontFamily = LuxurySerif, fontSize = 10.sp)
                                }
                                Text("₹${money(spent)} / ₹${money(goal.amount)}", color = Ink, fontFamily = LuxurySerif, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                if (expandedDeleteGoalId == goal.id) {
                                    IconButton(
                                        onClick = {
                                            goals = goals.filterNot { it.id == goal.id }
                                            saveAnalyticsGoals(context, goals)
                                            expandedDeleteGoalId = null
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete goal", tint = Coral, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { progress.value },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                                color = if (spent > goal.amount) Coral else Green,
                                trackColor = Color(0xFFF0E9E3)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (spent > goal.amount) "Goal exceeded by ₹${money(spent - goal.amount)}"
                                else "₹${money((goal.amount - spent).coerceAtLeast(0.0))} remaining",
                                color = if (spent > goal.amount) Coral else Muted,
                                fontFamily = LuxurySerif,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                splitsSection(
                    splits = splits,
                    suggestions = suggestions,
                    onAddSplit = { showAddSplitPayment = true },
                    onOpenSplit = { openedSplitId = it.split.id },
                    onAcceptSuggestion = onAcceptSuggestion,
                    onDismissSuggestion = onDismissSuggestion
                )
            }
            "Dynamics" -> {
                item { AnalyticsSummaryCard("Income", periodIncome, "Expenses", periodExpense, "Net cash flow", net) }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("Spending dynamics", color = Ink, fontFamily = LuxurySerif, fontSize = 20.sp)
                            Text("Daily ${if (selectedType == "EXPENSE") "expenses" else "income"}", color = Muted, fontFamily = Poppins, fontSize = 11.sp)
                            Spacer(Modifier.height(18.dp))
                            AnalyticsTrendChart(visibleItems, animationKey)
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("Top categories", color = Ink, fontFamily = LuxurySerif, fontSize = 20.sp)
                            categoryTotals.take(5).forEachIndexed { index, entry ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(entry.first, color = Ink, fontFamily = Poppins, fontSize = 12.sp)
                                    AnimatedAnalyticsAmount(entry.second, animationKey, color = Ink, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF29221E)), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(20.dp)) {
                            Text("NET INCOME", color = Color(0xFFFFC6A5), fontFamily = Poppins, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                            Text("₹${money(net)}", color = Color.White, fontFamily = LuxurySerif, fontSize = 36.sp, fontWeight = FontWeight.Medium)
                            Text(if (net >= 0) "You're saving more than you're spending." else "Your expenses are higher than your income.", color = Color(0xFFE7DAD1), fontFamily = Poppins, fontSize = 11.sp)
                        }
                    }
                }
                item { AnalyticsSummaryCard("Total income", periodIncome, "Total expenses", periodExpense, "Savings rate", if (periodIncome > 0) net / periodIncome * 100.0 else 0.0, isRate = true) }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("Cash flow", color = Ink, fontFamily = LuxurySerif, fontSize = 20.sp)
                            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f)) { Text("Income", color = Muted, fontFamily = Poppins, fontSize = 11.sp); Text("₹${money(periodIncome)}", color = Green, fontFamily = LuxurySerif, fontSize = 18.sp) }
                                Column(Modifier.weight(1f)) { Text("Expenses", color = Muted, fontFamily = Poppins, fontSize = 11.sp); Text("₹${money(periodExpense)}", color = Coral, fontFamily = LuxurySerif, fontSize = 18.sp) }
                            }
                            Spacer(Modifier.height(14.dp))
                            val expenseRatio = if (periodIncome > 0) (periodExpense / periodIncome).toFloat().coerceIn(0f, 1f) else 0f
                            val ratioAnimation = remember { androidx.compose.animation.core.Animatable(0f) }
                            androidx.compose.runtime.LaunchedEffect(animationKey, expenseRatio) {
                                ratioAnimation.snapTo(0f)
                                ratioAnimation.animateTo(expenseRatio, androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                            }
                            val animatedExpenseRatio = ratioAnimation.value
                            LinearProgressIndicator(progress = { animatedExpenseRatio }, modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)), color = Coral, trackColor = Color(0xFFE5F2EB))
                        }
                    }
                }
            }
        }
    }

    if (showAddSplitPayment) {
        AddSplitPaymentDialog(
            splits = splits,
            onDismiss = { showAddSplitPayment = false },
            onSave = { split, memberId, amount ->
                onAddSplitPayment(split, memberId, amount)
                showAddSplitPayment = false
            }
        )
    }

    // Looked up by id so the dialog follows live data after a payment is removed.
    splits.firstOrNull { it.split.id == openedSplitId }?.let { summary ->
        SplitDetailsDialog(
            summary = summary,
            allTransactions = allTransactions,
            onDismiss = { openedSplitId = null },
            onRemovePayment = onRemoveSplitPayment,
            onMarkPaid = { member -> onMarkPaid(summary, member) }
        )
    }

    selectedGoalForTransactions?.let { goal ->
        val goalRange = analyticsGoalRange(goal.cadence, System.currentTimeMillis())
        CategoryTransactionsDialog(
            categoryName = "${goal.category} · ${goal.cadence} goal",
            transactions = items.filter { transaction ->
                transaction.transactionType.equals("EXPENSE", true) &&
                        transaction.category.equals(goal.category, ignoreCase = true) &&
                        transaction.transactionDate >= goalRange.first &&
                        transaction.transactionDate < goalRange.second
            },
            onDismiss = { selectedGoalForTransactions = null }
        )
    }

    selectedCategoryForTransactions?.let { categoryName ->
        CategoryTransactionsDialog(
            categoryName = categoryName,
            transactions = visibleItems.filter {
                it.category.equals(categoryName, ignoreCase = true)
            },
            onDismiss = { selectedCategoryForTransactions = null }
        )
    }

    if (showAddGoalDialog) {
        val matchingCategories = categories.filter { category ->
            goals.none { it.category == category && it.cadence == goalCadence }
        }
        LaunchedEffect(goalCadence, goals) {
            if (goalCategory !in matchingCategories && matchingCategories.isNotEmpty()) {
                goalCategory = matchingCategories.first()
            }
        }

        AlertDialog(
            onDismissRequest = { showAddGoalDialog = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            tonalElevation = 0.dp,
            titleContentColor = Ink,
            textContentColor = Ink,
            title = {
                Text(
                    text = "Add spending goal",
                    color = Ink,
                    fontFamily = LuxurySerif,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Set a limit for a category and choose how often it resets.",
                        color = Muted,
                        fontFamily = LuxurySerif,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )

                    // Frequency selector styled to match the Group Merchants popup.
                    Box {
                        OutlinedButton(
                            onClick = { goalCadenceMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFE8D8CC)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Ink
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = goalCadence,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                color = Ink,
                                fontFamily = Poppins,
                                fontSize = 12.sp
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Choose goal frequency",
                                tint = Muted
                            )
                        }
                        DropdownMenu(
                            expanded = goalCadenceMenu,
                            onDismissRequest = { goalCadenceMenu = false },
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .heightIn(max = 220.dp)
                                .widthIn(min = 190.dp),
                            containerColor = Color.White
                        ) {
                            listOf("Daily", "Weekly", "Monthly").forEach { cadence ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            cadence,
                                            color = Ink,
                                            fontFamily = Poppins,
                                            fontSize = 12.sp
                                        )
                                    },
                                    onClick = {
                                        goalCadence = cadence
                                        goalCadenceMenu = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Category selector only offers categories without a goal
                    // for the currently selected reset frequency.
                    Box {
                        OutlinedButton(
                            onClick = { goalCategoryMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = matchingCategories.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFE8D8CC)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Ink,
                                disabledContainerColor = Color.White,
                                disabledContentColor = Muted
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (matchingCategories.isEmpty()) {
                                    "All categories already have a $goalCadence goal"
                                } else {
                                    goalCategory
                                },
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                color = if (matchingCategories.isEmpty()) Muted else Ink,
                                fontFamily = Poppins,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Choose category",
                                tint = Muted
                            )
                        }
                        DropdownMenu(
                            expanded = goalCategoryMenu,
                            onDismissRequest = { goalCategoryMenu = false },
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .heightIn(max = 250.dp)
                                .widthIn(min = 210.dp),
                            containerColor = Color.White
                        ) {
                            matchingCategories.forEach { category ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            category,
                                            color = Ink,
                                            fontFamily = Poppins,
                                            fontSize = 12.sp
                                        )
                                    },
                                    onClick = {
                                        goalCategory = category
                                        goalCategoryMenu = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = goalAmount,
                        onValueChange = { value ->
                            goalAmount = value.filter { it.isDigit() || it == '.' }.take(12)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = LuxurySerif,
                            fontSize = 13.sp,
                            color = Ink
                        ),
                        label = {
                            Text(
                                "Goal amount ₹",
                                fontFamily = Poppins,
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            disabledContainerColor = Color.White,
                            focusedBorderColor = Coral,
                            unfocusedBorderColor = Color(0xFFE8D8CC),
                            focusedLabelColor = Coral,
                            unfocusedLabelColor = Muted,
                            cursorColor = Coral,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = matchingCategories.isNotEmpty() &&
                            (goalAmount.toDoubleOrNull() ?: 0.0) > 0.0,
                    onClick = {
                        val amount = goalAmount.toDoubleOrNull() ?: 0.0
                        if (amount > 0.0 &&
                            goals.none { it.category == goalCategory && it.cadence == goalCadence }
                        ) {
                            goals = goals + AnalyticsGoal(
                                UUID.randomUUID().toString(),
                                goalCategory,
                                amount,
                                goalCadence
                            )
                            saveAnalyticsGoals(context, goals)
                            goalAmount = ""
                            showAddGoalDialog = false
                        }
                    }
                ) {
                    Text(
                        "Save goal",
                        color = Coral,
                        fontFamily = LuxurySerif,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddGoalDialog = false }) {
                    Text("Cancel", color = Muted, fontFamily = Poppins)
                }
            }
        )
    }
}


/** "This month so far" next to last month, each against the month before, with top categories. */
@Composable
private fun MonthSummaryCard(current: MonthSummary, last: MonthSummary) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("This month" to current, last.label.substringBefore(" ") to last).forEach { (title, summary) ->
                Column(Modifier.weight(1f)) {
                    Text(title, color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                    Text("₹${money(summary.spent)}", color = Ink, fontFamily = LuxurySerif, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    summary.changePercent?.let { change ->
                        Text(
                            (if (change >= 0) "▲ $change%" else "▼ ${-change}%") + " vs ${summary.previousLabel.substringBefore(" ")}",
                            color = if (change > 0) Coral else Green, fontFamily = LuxurySerif, fontSize = 11.sp
                        )
                    }
                    summary.topCategories.take(2).forEach { (category, amount) ->
                        Text("$category ₹${money(amount)}", color = Muted, fontFamily = LuxurySerif, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
