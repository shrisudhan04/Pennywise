@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.analytics.*
import com.smartexpensetracker.ui.components.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DashboardPage(
    items: List<ExpenseEntity>,
    income: Double,
    total: Double,
    budgets: List<BudgetEntity>,
    onNavigate: (String) -> Unit,
    onRefreshSms: () -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onAddTransaction: (String) -> Unit,
    onSetGoal: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val monthStart = remember(now) {
        java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
    }
    val monthStartMillis = monthStart.timeInMillis
    val nextMonthStartMillis = remember(monthStartMillis) {
        (monthStart.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.MONTH, 1)
        }.timeInMillis
    }
    val monthTransactions = remember(items, monthStartMillis, nextMonthStartMillis) {
        items.filter { it.transactionDate >= monthStartMillis && it.transactionDate < nextMonthStartMillis }
    }
    val monthIncome = monthTransactions.filter { it.transactionType.equals("INCOME", true) }.sumOf { it.amount }
    val monthSpent = monthTransactions.filter { it.transactionType.equals("EXPENSE", true) }.sumOf { it.amount }
    val monthNetFlow = monthIncome - monthSpent
    val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(now))
    val topCategories = monthTransactions
        .filter { it.transactionType.equals("EXPENSE", true) }
        .groupBy { it.category.ifBlank { "Other" } }
        .mapValues { (_, rows) -> rows.sumOf { it.amount } }
        .toList()
        .sortedByDescending { it.second }
        .take(4)
    val latestTransactions = items.sortedByDescending { it.transactionDate }.take(4)
    val primaryBudget = budgets.firstOrNull()
    val primaryBudgetSpent = primaryBudget?.let { budget ->
        monthTransactions.filter {
            it.transactionType.equals("EXPENSE", true) &&
                    (budget.category == "Overall" || it.category.equals(budget.category, true))
        }.sumOf { it.amount }
    } ?: 0.0
    val budgetProgress = if (primaryBudget != null && primaryBudget.amount > 0.0) {
        (primaryBudgetSpent / primaryBudget.amount).toFloat().coerceIn(0f, 1f)
    } else 0f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(17.dp),
        contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 5.dp, bottom = 104.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Good day 👋", color = Color(0xFF8A786D), fontFamily = LuxurySerif, fontSize = 15.sp)
                    Text(
                        "Your finances",
                        color = Ink,
                        fontFamily = LuxurySerif,
                        fontSize = 32.sp,
                        lineHeight = 37.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(monthLabel, color = Muted, fontFamily = LuxurySerif, fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Surface(
                        modifier = Modifier.size(42.dp).clickable { onNavigate("SMS Import") },
                        shape = RoundedCornerShape(15.dp),
                        color = Color.White
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = "Notifications", tint = Color(0xFF806F63))
                        }
                    }
                    Surface(
                        modifier = Modifier.size(42.dp).clickable { onRefreshSms() },
                        shape = RoundedCornerShape(15.dp),
                        color = Color(0xFFFFE9DC)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh SMS transactions", tint = Purple)
                        }
                    }
                    // Budgets, Recurring payments, Categories and Settings (app lock, backup).
                    var menuOpen by remember { mutableStateOf(false) }
                    Box {
                        Surface(
                            modifier = Modifier.size(42.dp).clickable { menuOpen = true },
                            shape = RoundedCornerShape(15.dp),
                            color = Color.White
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Menu, contentDescription = "More pages", tint = Color(0xFF806F63))
                            }
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.background(Color.White)) {
                            listOf(
                                "Budgets" to Icons.Default.Savings,
                                "Recurring" to Icons.Default.Autorenew,
                                "Categories" to Icons.Default.Category,
                                "Settings" to Icons.Default.Settings
                            ).forEach { (destination, icon) ->
                                DropdownMenuItem(
                                    text = { Text(if (destination == "Recurring") "Recurring payments" else destination, fontFamily = LuxurySerif, color = Ink) },
                                    leadingIcon = { Icon(icon, contentDescription = null, tint = Purple) },
                                    onClick = { menuOpen = false; onNavigate(destination) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(Color(0xFFEF8756), Color(0xFFD95725), Color(0xFFB8431D))
                        )
                    )
            ) {
                // Subtle decorative bars add depth without competing with the balance.
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    listOf(34.dp, 55.dp, 78.dp, 98.dp).forEachIndexed { index, height ->
                        Box(
                            Modifier
                                .width(28.dp)
                                .height(height)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                .background(Color.White.copy(alpha = 0.13f + index * 0.015f))
                        )
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 21.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "TOTAL SPENT THIS MONTH",
                        color = Color.White.copy(alpha = 0.88f),
                        fontFamily = Poppins,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        "₹${money(monthSpent)}",
                        color = Color.White,
                        fontFamily = LuxurySerif,
                        fontSize = 39.sp,
                        lineHeight = 47.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(7.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(monthLabel, color = Color.White, fontFamily = Poppins, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Green, modifier = Modifier.size(19.dp))
                        Text("Income", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                        Text("₹${money(monthIncome)}", color = Green, fontFamily = LuxurySerif, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Box(Modifier.width(1.dp).height(48.dp).background(Color(0xFFF0E3DA)))
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = Purple, modifier = Modifier.size(19.dp))
                        Text("Transactions", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                        Text("${monthTransactions.size}", color = Ink, fontFamily = LuxurySerif, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.width(1.dp).height(48.dp).background(Color(0xFFF0E3DA)))
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.BarChart, contentDescription = null, tint = Coral, modifier = Modifier.size(19.dp))
                        Text("Net flow", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                        Text(
                            (if (monthNetFlow < 0) "−" else "") + "₹${money(kotlin.math.abs(monthNetFlow))}",
                            color = if (monthNetFlow >= 0) Green else Coral,
                            fontFamily = LuxurySerif,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Quick Actions", color = Ink, fontFamily = LuxurySerif, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "View all  →",
                    color = Purple,
                    fontFamily = LuxurySerif,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onNavigate("Transactions") }
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Expense", Icons.Default.Add, Color(0xFFFFE9DC)),
                    Triple("Income", Icons.Default.AccountBalanceWallet, Color(0xFFE7F3EA)),
                    Triple("Scan SMS", Icons.Default.Sms, Color(0xFFFFEFE5)),
                    Triple("Set Goal", Icons.Default.Flag, Color(0xFFF0EAFE))
                ).forEach { (label, icon, tileColor) ->
                    Card(
                        modifier = Modifier.weight(1f).clickable {
                            when (label) {
                                "Expense" -> onAddTransaction("EXPENSE")
                                "Income" -> onAddTransaction("INCOME")
                                "Scan SMS" -> onNavigate("SMS Import")
                                else -> onSetGoal()
                            }
                        },
                        shape = RoundedCornerShape(17.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp, horizontal = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                Modifier.size(37.dp).clip(RoundedCornerShape(13.dp)).background(tileColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = null, tint = Purple, modifier = Modifier.size(20.dp))
                            }
                            Text(label, color = Ink, fontFamily = Poppins, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(21.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        "Spending Trend",
                        color = Ink,
                        fontFamily = LuxurySerif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Your expenses over time",
                        color = Muted,
                        fontFamily = LuxurySerif,
                        fontSize = 11.sp
                    )
                    DashboardMiniTrend(monthTransactions)
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Top Categories", color = Ink, fontFamily = LuxurySerif, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("See Analytics  →", color = Purple, fontFamily = LuxurySerif, fontSize = 13.sp, modifier = Modifier.clickable { onNavigate("Analytics") })
            }
            Spacer(Modifier.height(8.dp))
            if (topCategories.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                    Text("Your category insights will appear here.", color = Muted, fontFamily = Poppins, fontSize = 11.sp, modifier = Modifier.padding(14.dp))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    topCategories.forEachIndexed { index, (name, amount) ->
                        val color = listOf(Color(0xFFE85D32), Color(0xFFB77A2B), Color(0xFF3986C8), Color(0xFFCA6680))[index % 4]
                        Card(
                            modifier = Modifier.weight(1f).clickable { onNavigate("Analytics") },
                            colors = CardDefaults.cardColors(containerColor = if (index == 0) Color(0xFFFFF0E7) else Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = if (index == 0) BorderStroke(1.dp, Color(0xFFF4CDB8)) else null
                        ) {
                            Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(30.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                    Icon(analyticsCategoryIcon(name), contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
                                }
                                Text(name, color = Ink, fontFamily = LuxurySerif, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("₹${money(amount)}", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Recent Transactions", color = Ink, fontFamily = LuxurySerif, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("View All  →", color = Purple, fontFamily = LuxurySerif, fontSize = 13.sp, modifier = Modifier.clickable { onNavigate("Transactions") })
            }
        }
        if (latestTransactions.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(17.dp)) {
                    Text("No transactions yet. Add your first expense or income.", color = Muted, fontFamily = Poppins, fontSize = 11.sp, modifier = Modifier.padding(15.dp))
                }
            }
        } else {
            // One list item, so the page's wide spacing between sections does not apply between rows:
            // the same cards and padding as the Transactions page.
            item(key = "home-recent") {
                Column {
                    latestTransactions.forEach { transaction ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFF1EAE3)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                TransactionRow(transaction, inGroupedCard = true, onClick = { onEdit(transaction) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DashboardMiniTrend(items: List<ExpenseEntity>) {
    val days = (4 downTo 0).map { offset ->
        val dayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.DAY_OF_YEAR, -offset)
        }
        val start = dayStart.timeInMillis
        val end = (dayStart.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        val value = items.filter {
            it.transactionType.equals("EXPENSE", true) && it.transactionDate >= start && it.transactionDate < end
        }.sumOf { it.amount }
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(start)) to value
    }
    val maxValue = days.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    Row(
        modifier = Modifier.fillMaxWidth().height(126.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEach { (label, amount) ->
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.72f)
                        .height((76f * (amount / maxValue).toFloat()).coerceAtLeast(4f).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (amount > 0) Color(0xFFE97845) else Color(0xFFF2E7DF))
                )
                Spacer(Modifier.height(5.dp))
                Text(label.take(1), color = Muted, fontFamily = Poppins, fontSize = 9.sp)
            }
        }
    }
}


@Composable
internal fun FilteredSpendingDashboard(
    totalSpent: Double,
    totalIncome: Double,
    transactionCount: Int,
    expenseCount: Int,
    isCurrentMonth: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 3.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF171A20),
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOTAL SPENT",
                    fontFamily = LuxurySerif,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.1.sp,
                    color = Color(0xFFD5D5D5)
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF2A2D32)
                ) {
                    Text(
                        text = if (isCurrentMonth) "THIS MONTH" else "FILTERED LIST",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        fontFamily = LuxurySerif,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = Color(0xFFFFB36B)
                    )
                }
            }

            Text(
                text = "₹${money(totalSpent)}",
                fontFamily = LuxurySerif,
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )

            Text(
                text = "$expenseCount expense${if (expenseCount == 1) "" else "s"} · $transactionCount transaction${if (transactionCount == 1) "" else "s"} in filtered list",
                fontFamily = LuxurySerif,
                fontSize = 10.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFFB9BDC5)
            )

            HorizontalDivider(color = Color(0xFF3A3D43), thickness = 0.8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Income",
                        fontFamily = LuxurySerif,
                        fontSize = 10.sp,
                        color = Color(0xFFB9BDC5)
                    )
                    Text(
                        "+₹${money(totalIncome)}",
                        fontFamily = LuxurySerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF55D6A0)
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Transactions",
                        fontFamily = LuxurySerif,
                        fontSize = 10.sp,
                        color = Color(0xFFB9BDC5)
                    )
                    Text(
                        transactionCount.toString(),
                        fontFamily = LuxurySerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

