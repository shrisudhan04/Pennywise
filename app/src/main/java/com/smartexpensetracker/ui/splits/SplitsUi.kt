@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.splits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.data.ExpenseEntity
import com.smartexpensetracker.data.SplitDao
import com.smartexpensetracker.data.SplitPaymentEntity
import com.smartexpensetracker.data.SplitSummary
import com.smartexpensetracker.data.shareOf
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

private val FieldAccent = Color(0xFFE85D32)

/** White-filled outlined field colours, the same as the transaction editor's amount field. */
@Composable
internal fun whiteFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    disabledContainerColor = Color.White,
    focusedBorderColor = FieldAccent,
    unfocusedBorderColor = Color(0xFFF0CDB4),
    disabledBorderColor = Color(0xFFF3E2D6),
    focusedLabelColor = FieldAccent,
    unfocusedLabelColor = Color(0xFF7A8495),
    focusedTextColor = Color(0xFF182338),
    unfocusedTextColor = Color(0xFF182338),
    cursorColor = FieldAccent
)

/** Dropdown of the unclosed (not fully paid) splits. Shows a hint instead when there are none. */
@Composable
internal fun SplitDropdown(
    splits: List<SplitSummary>,
    chosen: SplitSummary?,
    onChoose: (SplitSummary) -> Unit,
    enabled: Boolean = true,
    label: String = "Split"
) {
    val unclosed = splits.filterNot { it.isSettled }
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = chosen?.let { "${it.split.name} · ${it.paidPeople} of ${it.split.peopleCount} paid" } ?: "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            placeholder = { Text(if (unclosed.isEmpty()) "No unclosed splits" else "Choose a split") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier.menuAnchor(type = MenuAnchorType.PrimaryNotEditable, enabled = enabled).fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = whiteFieldColors()
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(Color.White).heightIn(max = 300.dp)
        ) {
            if (unclosed.isEmpty()) {
                DropdownMenuItem(text = { Text("No unclosed splits", color = Muted) }, onClick = { expanded = false }, enabled = false)
            }
            unclosed.forEach { summary ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(summary.split.name, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("₹${money(summary.split.totalAmount)} · ${summary.paidPeople} of ${summary.split.peopleCount} paid",
                                color = Muted, fontSize = 11.sp)
                        }
                    },
                    onClick = { onChoose(summary); expanded = false }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Transaction editor: "Split this expense"
// ---------------------------------------------------------------------------------------------

/** Split checkbox, split name and people count. The fields are enabled only while Split is ticked. */
@Composable
internal fun SplitEditorSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    countText: String,
    onCountChange: (String) -> Unit,
    totalAmount: Double?
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
            Text("Split this expense", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            enabled = enabled,
            singleLine = true,
            label = { Text("Split name") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = whiteFieldColors()
        )
        OutlinedTextField(
            value = countText,
            onValueChange = onCountChange,
            enabled = enabled,
            singleLine = true,
            label = { Text("Number of people, including you") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = whiteFieldColors()
        )
        if (enabled) {
            val people = countText.toIntOrNull()
            val text = when {
                people == null || people < 2 -> "Enter 2 or more people."
                totalAmount == null || totalAmount <= 0 -> "Enter the total bill above."
                else -> "Your share: ₹${money(shareOf(totalAmount, people))} of ₹${money(totalAmount)} " +
                        "(1 of $people). The transaction will show your share."
            }
            Text(text, color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp, lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

/** For an income: "Payment for a split" and the unclosed split it pays into. */
@Composable
internal fun SplitPaymentEditorSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    splits: List<SplitSummary>,
    chosenSplitId: Long?,
    onChoose: (SplitSummary) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
            Text("Payment for a split", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        SplitDropdown(
            splits = splits,
            chosen = splits.firstOrNull { it.split.id == chosenSplitId },
            onChoose = onChoose,
            enabled = enabled
        )
        if (enabled) {
            Text("Counts as one more person paid, and not as income or net flow.", color = Muted,
                fontFamily = LuxurySerif, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Linking selected transactions to a split
// ---------------------------------------------------------------------------------------------

/**
 * Links each selected transaction to [split] as a repayment. Skips the split source transactions
 * and transactions already linked to a split. Returns a message for the user.
 */
internal suspend fun addTransactionsToSplit(
    splitDao: SplitDao,
    split: SplitSummary,
    selected: List<ExpenseEntity>,
    allSplits: List<SplitSummary>
): String {
    val sourceIds = allSplits.map { it.split.transactionId }.toSet()
    var added = 0
    var skipped = 0
    selected.forEach { transaction ->
        if (transaction.id in sourceIds) {
            skipped++
            return@forEach
        }
        val id = splitDao.insertPayment(
            SplitPaymentEntity(
                splitId = split.split.id,
                transactionId = transaction.id,
                amount = transaction.amount,
                note = transaction.receiver.ifBlank { transaction.merchant }
            )
        )
        if (id == -1L) skipped++ else added++
    }
    return buildString {
        append("$added transaction(s) added to ${split.split.name}")
        if (skipped > 0) append(" · $skipped skipped (already in a split, or a split bill itself)")
    }
}

/** Pick an ongoing split for the transactions selected in the Transactions tab. */
@Composable
internal fun ChooseSplitDialog(
    splits: List<SplitSummary>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onChoose: (SplitSummary) -> Unit
) {
    val ongoing = splits.filterNot { it.isSettled }
    var chosenId by remember { mutableStateOf(ongoing.firstOrNull()?.split?.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.White,
        title = { Text("Add to split", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            if (ongoing.isEmpty()) {
                Text(
                    "No ongoing splits. Open an expense, tick \"Split this expense\" and save it first.",
                    color = Muted, fontFamily = LuxurySerif
                )
            } else {
                Column {
                    Text(
                        "$selectedCount selected transaction(s) will count as payments for the split and " +
                                "will not count in income or net flow.",
                        color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    SplitDropdown(
                        splits = ongoing,
                        chosen = ongoing.firstOrNull { it.split.id == chosenId },
                        onChoose = { chosenId = it.split.id }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ongoing.isNotEmpty() && chosenId != null,
                onClick = { ongoing.firstOrNull { it.split.id == chosenId }?.let(onChoose) }
            ) { Text("Add split", color = Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------------------------------------
// Analytics: Splits section
// ---------------------------------------------------------------------------------------------

/** "Splits" header with the Add Split button, then one card per split. */
internal fun LazyListScope.splitsSection(
    splits: List<SplitSummary>,
    onAddSplit: () -> Unit,
    onOpenSplit: (SplitSummary) -> Unit
) {
    item(key = "splits_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Splits", color = Ink, fontFamily = LuxurySerif, fontSize = 21.sp)
            Button(
                onClick = onAddSplit,
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Coral)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Add Split", fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (splits.isEmpty()) {
        item(key = "splits_empty") {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Text(
                    "To share a bill, open an expense in Transactions and tick \"Split this expense\".",
                    color = Muted, fontFamily = Poppins, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }
    items(splits, key = { "split-${it.split.id}" }) { summary ->
        SplitCard(summary, onClick = { onOpenSplit(summary) })
    }
}

@Composable
private fun SplitCard(summary: SplitSummary, onClick: () -> Unit) {
    val split = summary.split
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = Coral, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(split.name, color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("₹${money(split.totalAmount)} total · your share ₹${money(summary.myShare)}",
                        color = Muted, fontFamily = LuxurySerif, fontSize = 10.sp)
                }
                Text("${summary.paidPeople} of ${split.peopleCount}", color = Ink, fontFamily = LuxurySerif,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { summary.progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                color = if (summary.isSettled) Green else Coral,
                trackColor = Color(0xFFF0E9E3)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (summary.isSettled) "Settled · ₹${money(summary.collected)} collected"
                else "₹${money(summary.collected)} of ₹${money(split.totalAmount)} collected",
                color = if (summary.isSettled) Green else Muted, fontFamily = LuxurySerif, fontSize = 10.sp
            )
        }
    }
}

/** Analytics "Add Split": record a payment (e.g. cash) against a split. */
@Composable
internal fun AddSplitPaymentDialog(
    splits: List<SplitSummary>,
    onDismiss: () -> Unit,
    onSave: (SplitSummary, Double) -> Unit
) {
    val ongoing = splits.filterNot { it.isSettled }
    var chosen by remember { mutableStateOf(ongoing.firstOrNull()) }
    var amountText by remember(chosen) {
        // Suggest one person's share.
        mutableStateOf(chosen?.myShare?.let { money(it).replace(",", "") } ?: "")
    }
    val amount = amountText.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.White,
        title = { Text("Add split payment", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            if (ongoing.isEmpty()) {
                Text(
                    "No ongoing splits. Open an expense in Transactions, tick \"Split this expense\" and save it first.",
                    color = Muted, fontFamily = LuxurySerif
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SplitDropdown(splits = ongoing, chosen = chosen, onChoose = { chosen = it })
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        singleLine = true,
                        label = { Text("Amount received ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = whiteFieldColors()
                    )
                    Text("Counts as one more person paid.", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen != null && amount != null && amount > 0,
                onClick = { onSave(chosen!!, amount!!) }
            ) { Text("Add", color = Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Payments received for one split, searchable. */
@Composable
internal fun SplitDetailsDialog(
    summary: SplitSummary,
    allTransactions: List<ExpenseEntity>,
    onDismiss: () -> Unit,
    onRemovePayment: (SplitPaymentEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val byId = remember(allTransactions) { allTransactions.associateBy { it.id } }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    data class PaymentLine(val payment: SplitPaymentEntity, val title: String, val amount: Double, val date: Long, val detail: String)

    val rows = summary.payments.map { payment ->
        val linked = payment.transactionId?.let { byId[it] }
        PaymentLine(
            payment = payment,
            title = linked?.let { it.receiver.ifBlank { it.merchant } } ?: payment.note.ifBlank { "Payment" },
            amount = linked?.amount ?: payment.amount,
            date = linked?.transactionDate ?: payment.createdAt,
            detail = if (linked != null) linked.paymentMethod.ifBlank { "Transaction" } else "Recorded manually"
        )
    }
    val needle = query.trim()
    val shown = if (needle.isEmpty()) rows else rows.filter {
        it.title.contains(needle, true) || it.detail.contains(needle, true) ||
                money(it.amount).contains(needle) || dateFormat.format(Date(it.date)).contains(needle, true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.White,
        title = {
            Column {
                Text(summary.split.name, fontFamily = LuxurySerif, fontWeight = FontWeight.Bold)
                Text(
                    "₹${money(summary.split.totalAmount)} · ${summary.paidPeople} of ${summary.split.peopleCount} paid · " +
                            "₹${money(summary.collected)} collected",
                    color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    progress = { summary.progress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                    color = if (summary.isSettled) Green else Coral,
                    trackColor = Color(0xFFF0E9E3)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search payments") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = whiteFieldColors()
                )
                if (shown.isEmpty()) {
                    Text(
                        if (rows.isEmpty()) "No payments yet. In Transactions, select the payments you received " +
                                "and tap \"Add split\", or use Add Split here for cash."
                        else "No payments match \"$needle\".",
                        color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 340.dp)) {
                        items(shown, key = { it.payment.id }) { row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.title, color = Ink, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${dateFormat.format(Date(row.date))} · ${row.detail}", color = Muted,
                                        fontFamily = LuxurySerif, fontSize = 11.sp)
                                }
                                Text("₹${money(row.amount)}", color = Green, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold)
                                IconButton(onClick = { onRemovePayment(row.payment) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove payment from split", tint = Muted,
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                            HorizontalDivider(color = Muted.copy(alpha = 0.15f))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Coral) } }
    )
}
