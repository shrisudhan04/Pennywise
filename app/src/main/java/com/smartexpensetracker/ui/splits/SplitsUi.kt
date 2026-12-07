@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.splits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

private val FieldAccent: Color get() = Purple

/** White-filled outlined field colours, the same as the transaction editor's amount field. */
@Composable
internal fun whiteFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Panel,
    unfocusedContainerColor = Panel,
    disabledContainerColor = Panel,
    focusedBorderColor = FieldAccent,
    unfocusedBorderColor = Hairline,
    disabledBorderColor = Hairline,
    focusedLabelColor = FieldAccent,
    unfocusedLabelColor = Muted,
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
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
            modifier = Modifier.background(Panel).heightIn(max = 300.dp)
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

/**
 * Split checkbox, split name, people count, and each person's name and share. Shares are equal
 * unless "Unequal shares" is on. The fields are enabled only while Split is ticked.
 */
@Composable
internal fun SplitEditorSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    countText: String,
    onCountChange: (String) -> Unit,
    totalAmount: Double?,
    unequal: Boolean,
    onUnequalChange: (Boolean) -> Unit,
    names: List<String>,
    shares: List<String>,
    onPersonNameChange: (Int, String) -> Unit,
    onPersonShareChange: (Int, String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SoftTint)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
            Text("Split this expense", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = name, onValueChange = onNameChange, enabled = enabled, singleLine = true,
            label = { Text("Split name") }, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
        )
        OutlinedTextField(
            value = countText, onValueChange = onCountChange, enabled = enabled, singleLine = true,
            label = { Text("Number of people, including you") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
        )
        val people = countText.toIntOrNull()
        if (enabled && people != null && people >= 2) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                Text("People and shares", color = Ink, fontFamily = LuxurySerif, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Unequal", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                Switch(checked = unequal, onCheckedChange = onUnequalChange, modifier = Modifier.padding(start = 4.dp))
            }
            val equalShare = totalAmount?.takeIf { it > 0 }?.let { shareOf(it, people) }
            names.take(people).forEachIndexed { i, person ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = if (i == 0) "You" else person,
                        onValueChange = { onPersonNameChange(i, it) },
                        enabled = i != 0, singleLine = true,
                        placeholder = { Text("Person ${i + 1}") },
                        modifier = Modifier.weight(1.4f), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    OutlinedTextField(
                        value = if (unequal) shares.getOrElse(i) { "" } else equalShare?.let { money(it) } ?: "",
                        onValueChange = { onPersonShareChange(i, it) },
                        enabled = unequal, singleLine = true,
                        placeholder = { Text("₹") }, prefix = { Text("₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                }
            }
        }
        if (enabled) {
            val text = when {
                people == null || people < 2 -> "Enter 2 or more people."
                totalAmount == null || totalAmount <= 0 -> "Enter the total bill above."
                unequal -> {
                    val sum = shares.take(people).sumOf { it.toDoubleOrNull() ?: 0.0 }
                    val mine = shares.firstOrNull()?.toDoubleOrNull() ?: 0.0
                    if (kotlin.math.abs(sum - totalAmount) <= 0.01) "Your share: ₹${money(mine)} of ₹${money(totalAmount)}. The transaction will show your share."
                    else "Shares add up to ₹${money(sum)}; the bill is ₹${money(totalAmount)}."
                }
                else -> "Your share: ₹${money(shareOf(totalAmount, people))} of ₹${money(totalAmount)} " +
                        "(1 of $people). The transaction will show your share."
            }
            Text(text, color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp, lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

/** "Paid by": the people of a split, unpaid first. Null = not specified. */
@Composable
internal fun MemberDropdown(
    members: List<MemberStatus>,
    chosenId: Long?,
    onChoose: (Long?) -> Unit,
    enabled: Boolean = true
) {
    val options = members.filter { !it.member.isMe && it.member.id > 0 }.sortedBy { it.paid }
    if (options.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val chosen = options.firstOrNull { it.member.id == chosenId }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = chosen?.let { "${it.member.name} · ₹${money(it.member.share)}" } ?: "Not specified",
            onValueChange = {}, readOnly = true, enabled = enabled, singleLine = true,
            label = { Text("Paid by") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier.menuAnchor(type = MenuAnchorType.PrimaryNotEditable, enabled = enabled).fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
        )
        ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false },
            modifier = Modifier.background(Panel)) {
            DropdownMenuItem(text = { Text("Not specified", color = Muted) }, onClick = { onChoose(null); expanded = false })
            options.forEach { status ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(status.member.name, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, color = Ink)
                            Text(
                                (if (status.paid) "Paid · " else "Owes · ") + "₹${money(status.member.share)}",
                                color = if (status.paid) Green else Muted, fontSize = 11.sp
                            )
                        }
                    },
                    onClick = { onChoose(status.member.id); expanded = false }
                )
            }
        }
    }
}

/** For an income: "Payment for a split", the unclosed split it pays into, and who paid. */
@Composable
internal fun SplitPaymentEditorSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    splits: List<SplitSummary>,
    chosenSplitId: Long?,
    onChoose: (SplitSummary) -> Unit,
    chosenMemberId: Long? = null,
    onChooseMember: (Long?) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SoftTint)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
            Text("Payment for a split", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        val chosen = splits.firstOrNull { it.split.id == chosenSplitId }
        SplitDropdown(splits = splits, chosen = chosen, onChoose = onChoose, enabled = enabled)
        if (enabled && chosen != null) MemberDropdown(chosen.members, chosenMemberId, onChooseMember)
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
 * and transactions already linked to a split. [memberId] says who paid (single selection only).
 * Returns a message for the user.
 */
internal suspend fun addTransactionsToSplit(
    splitDao: SplitDao,
    split: SplitSummary,
    selected: List<ExpenseEntity>,
    allSplits: List<SplitSummary>,
    memberId: Long? = null
): String {
    val sourceIds = allSplits.flatMap { it.billTransactionIds }.toSet()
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
                note = transaction.receiver.ifBlank { transaction.merchant },
                memberId = memberId.takeIf { selected.size == 1 }
            )
        )
        if (id == -1L) skipped++ else added++
    }
    return buildString {
        append("$added transaction(s) added to ${split.split.name}")
        if (skipped > 0) append(" · $skipped skipped (already in a split, or a split bill itself)")
    }
}

/** Pick an ongoing split (and, for one transaction, who paid) for the selected transactions. */
@Composable
internal fun ChooseSplitDialog(
    splits: List<SplitSummary>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onChoose: (SplitSummary, Long?) -> Unit
) {
    val ongoing = splits.filterNot { it.isSettled }
    var chosenId by remember { mutableStateOf(ongoing.firstOrNull()?.split?.id) }
    var memberId by remember { mutableStateOf<Long?>(null) }
    val chosen = ongoing.firstOrNull { it.split.id == chosenId }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Panel,
        title = { Text("Add to split", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            if (ongoing.isEmpty()) {
                Text("No ongoing splits. Open an expense, tick \"Split this expense\" and save it first.",
                    color = Muted, fontFamily = LuxurySerif)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "$selectedCount selected transaction(s) will count as payments for the split and " +
                                "will not count in income or net flow.",
                        color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp
                    )
                    SplitDropdown(splits = ongoing, chosen = chosen, onChoose = { chosenId = it.split.id; memberId = null })
                    if (selectedCount == 1 && chosen != null) MemberDropdown(chosen.members, memberId, { memberId = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen != null, onClick = { chosen?.let { onChoose(it, memberId) } }) {
                Text("Add split", color = Coral)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------------------------------------
// Analytics: Splits section
// ---------------------------------------------------------------------------------------------

/** "Splits" header with the Add Split button, suggested payments, then one card per split. */
internal fun LazyListScope.splitsSection(
    splits: List<SplitSummary>,
    suggestions: List<SplitSuggestion>,
    onAddSplit: () -> Unit,
    onOpenSplit: (SplitSummary) -> Unit,
    onAcceptSuggestion: (SplitSuggestion) -> Unit,
    onDismissSuggestion: (SplitSuggestion) -> Unit,
    settleUp: List<PersonBalance> = emptyList(),
    onDeleteSplit: (SplitSummary) -> Unit = {}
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
                Text("Add Split", fontFamily = LuxurySerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (settleUp.isNotEmpty()) item(key = "settle_up") { SettleUpCard(settleUp) }
    items(suggestions, key = { "split-suggestion-${it.transaction.id}" }) { suggestion ->
        SuggestionCard(suggestion, onAccept = { onAcceptSuggestion(suggestion) }, onDismiss = { onDismissSuggestion(suggestion) })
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
        SplitCard(summary, onClick = { onOpenSplit(summary) }, onDelete = { onDeleteSplit(summary) })
    }
}

@Composable
private fun SuggestionCard(suggestion: SplitSuggestion, onAccept: () -> Unit, onDismiss: () -> Unit) {
    val tx = suggestion.transaction
    val who = suggestion.member?.name ?: tx.receiver.ifBlank { tx.merchant }
    Card(colors = CardDefaults.cardColors(containerColor = Green.copy(alpha = 0.12f)), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text("₹${money(tx.amount)} from $who", color = Ink, fontFamily = LuxurySerif, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Looks like a share of ${suggestion.split.split.name}", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
            }
            TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("No", color = Muted, fontSize = 12.sp) }
            TextButton(onClick = onAccept, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Add", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SplitCard(summary: SplitSummary, onClick: () -> Unit, onDelete: () -> Unit) {
    val split = summary.split
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Panel,
            title = { Text("Delete \"${split.name}\"?", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "The split, its people and its recorded payments are removed. Each spend in it gets its full " +
                            "amount back, and linked payments count as income again.",
                    color = Muted, fontFamily = LuxurySerif
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = Coral) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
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
                        color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                }
                Text("${summary.paidPeople} of ${split.peopleCount}", color = Ink, fontFamily = LuxurySerif,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete split ${split.name}", tint = Coral, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { summary.progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                color = if (summary.isSettled) Green else Coral,
                trackColor = Hairline
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (summary.isSettled) "Settled · ₹${money(summary.collected)} collected"
                else "₹${money(summary.collected)} of ₹${money(split.totalAmount)} collected",
                color = if (summary.isSettled) Green else Muted, fontFamily = LuxurySerif, fontSize = 11.sp
            )
            val waiting = summary.unpaid.map { it.member.name }
            if (waiting.isNotEmpty()) {
                Text("Waiting on ${waiting.joinToString(", ")}", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Analytics "Add Split": record a payment (e.g. cash) against a split, and who paid it. */
@Composable
internal fun AddSplitPaymentDialog(
    splits: List<SplitSummary>,
    onDismiss: () -> Unit,
    onSave: (SplitSummary, Long?, Double) -> Unit
) {
    val ongoing = splits.filterNot { it.isSettled }
    var chosen by remember { mutableStateOf(ongoing.firstOrNull()) }
    var memberId by remember { mutableStateOf<Long?>(null) }
    var amountText by remember(chosen, memberId) {
        // Suggest the chosen person's share, or an equal share.
        val share = chosen?.members?.firstOrNull { it.member.id == memberId }?.member?.share ?: chosen?.myShare
        mutableStateOf(share?.let { money(it).replace(",", "") } ?: "")
    }
    val amount = amountText.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Panel,
        title = { Text("Add split payment", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            if (ongoing.isEmpty()) {
                Text("No ongoing splits. Open an expense in Transactions, tick \"Split this expense\" and save it first.",
                    color = Muted, fontFamily = LuxurySerif)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SplitDropdown(splits = ongoing, chosen = chosen, onChoose = { chosen = it; memberId = null })
                    chosen?.let { MemberDropdown(it.members, memberId, { id -> memberId = id }) }
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it }, singleLine = true,
                        label = { Text("Amount received ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    Text("Counts as one more person paid.", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen != null && amount != null && amount > 0,
                onClick = { onSave(chosen!!, memberId, amount!!) }
            ) { Text("Add", color = Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Opens the share sheet (WhatsApp, SMS…) with a friendly reminder for one person. */
internal fun shareReminder(context: android.content.Context, summary: SplitSummary, member: SplitMemberEntity) {
    val first = member.name.substringBefore(' ').takeIf { !member.name.startsWith("Person ") }
    val text = buildString {
        append(if (first != null) "Hi $first, " else "Hi, ")
        append("a reminder for ${summary.split.name}: your share is ₹${money(member.share)}")
        append(" (bill ₹${money(summary.split.totalAmount)}, split ${summary.split.peopleCount} ways). Thanks!")
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Send reminder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** One split: who still owes (with Remind and Mark paid), then its payments, searchable. */
@Composable
internal fun SplitDetailsDialog(
    summary: SplitSummary,
    allTransactions: List<ExpenseEntity>,
    onDismiss: () -> Unit,
    onRemovePayment: (SplitPaymentEntity) -> Unit,
    onMarkPaid: (SplitMemberEntity) -> Unit,
    onEditPeople: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val byId = remember(allTransactions) { allTransactions.associateBy { it.id } }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val memberNames = summary.members.associate { it.member.id to it.member.name }

    data class PaymentLine(val payment: SplitPaymentEntity, val title: String, val amount: Double, val date: Long, val detail: String)

    val rows = summary.payments.map { payment ->
        val linked = payment.transactionId?.let { byId[it] }
        val who = payment.memberId?.let { memberNames[it] }
        PaymentLine(
            payment = payment,
            title = who ?: linked?.let { it.receiver.ifBlank { it.merchant } } ?: payment.note.ifBlank { "Payment" },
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
        containerColor = Panel,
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
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    LinearProgressIndicator(
                        progress = { summary.progress },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                        color = if (summary.isSettled) Green else Coral,
                        trackColor = Hairline
                    )
                }
                item { Text("People", color = Ink, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                items(summary.members, key = { "m-${it.member.id}" }) { status ->
                    val m = status.member
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (status.paid) Icons.Default.CheckCircle else Icons.Default.Schedule, contentDescription = null,
                            tint = if (status.paid) Green else Muted, modifier = Modifier.size(16.dp)
                        )
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(m.name, color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when {
                                    m.isMe -> "Your share ₹${money(m.share)}"
                                    status.paid -> "Paid ₹${money(status.paidAmount)} of ₹${money(m.share)}"
                                    else -> "Owes ₹${money(m.share)}"
                                },
                                color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp
                            )
                        }
                        if (!m.isMe && !status.paid && !summary.isSettled) {
                            IconButton(onClick = { shareReminder(context, summary, m) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Send, contentDescription = "Send ${m.name} a reminder", tint = Coral, modifier = Modifier.size(18.dp))
                            }
                            if (m.id > 0) {
                                TextButton(onClick = { onMarkPaid(m) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Text("Paid", color = Green, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text("Payments", color = Ink, fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                item {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("Search payments") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            if (rows.isEmpty()) "No payments yet. In Transactions, select the payments you received " +
                                    "and tap \"Add split\", or use Add Split here for cash."
                            else "No payments match \"$needle\".",
                            color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
                items(shown, key = { "p-${it.payment.id}" }) { row ->
                    Column {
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
        },
        dismissButton = { if (onEditPeople != null) TextButton(onClick = onEditPeople) { Text("Edit people") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Coral) } }
    )
}

// ---------------------------------------------------------------------------------------------
// Transactions: split selected spends
// ---------------------------------------------------------------------------------------------

/**
 * For spends selected in Transactions: start a new split from them (their total is the bill,
 * shared equally), or add them to an ongoing split. Each spend then keeps only the user's part.
 */
@Composable
internal fun SplitSpendsDialog(
    spends: List<ExpenseEntity>,
    splits: List<SplitSummary>,
    onDismiss: () -> Unit,
    onCreate: (name: String, people: Int, names: List<String>) -> Unit,
    onAddTo: (SplitSummary) -> Unit
) {
    val ongoing = splits.filterNot { it.isSettled }
    val total = spends.sumOf { it.amount }
    var newSplit by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf(spends.firstOrNull()?.let { it.receiver.ifBlank { it.merchant } }.orEmpty()) }
    var countText by remember { mutableStateOf("2") }
    var names by remember { mutableStateOf(listOf("You", "")) }
    var chosen by remember { mutableStateOf(ongoing.firstOrNull()) }
    val people = countText.toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Panel,
        title = { Text("Split ${spends.size} spend${if (spends.size == 1) "" else "s"}", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScrollIfLong(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Total ₹${money(total)}", color = Ink, fontFamily = LuxurySerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = newSplit, onClick = { newSplit = true }, label = { Text("New split", fontFamily = LuxurySerif) })
                    FilterChip(
                        selected = !newSplit, enabled = ongoing.isNotEmpty(), onClick = { newSplit = false },
                        label = { Text("Add to a split", fontFamily = LuxurySerif) }
                    )
                }
                if (newSplit) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Split name") },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { typed ->
                            countText = typed.filter(Char::isDigit).take(2)
                            countText.toIntOrNull()?.coerceIn(1, 50)?.let { n ->
                                names = List(n) { i -> names.getOrNull(i) ?: if (i == 0) "You" else "" }
                            }
                        },
                        singleLine = true, label = { Text("Number of people, including you") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                    )
                    if (people != null && people >= 2) {
                        names.drop(1).take(people - 1).forEachIndexed { index, person ->
                            OutlinedTextField(
                                value = person,
                                onValueChange = { v -> names = names.toMutableList().also { it[index + 1] = v } },
                                singleLine = true, placeholder = { Text("Person ${index + 2}") },
                                label = { Text("Person ${index + 2} · ₹${money(shareOf(total, people))}") },
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                            )
                        }
                        Text(
                            "Shared equally: ₹${money(shareOf(total, people))} each. Each spend will show your part.",
                            color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp
                        )
                    } else {
                        Text("Enter 2 or more people.", color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                    }
                } else {
                    SplitDropdown(splits = ongoing, chosen = chosen, onChoose = { chosen = it })
                    chosen?.let { s ->
                        Text(
                            "The bill grows to ₹${money(s.split.totalAmount + total)}; everyone's share grows in proportion. " +
                                    "Each spend will show your part.",
                            color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = if (newSplit) people != null && people >= 2 && name.isNotBlank() else chosen != null,
                onClick = {
                    if (newSplit) onCreate(name.trim(), people!!, names.take(people)) else chosen?.let(onAddTo)
                }
            ) { Text(if (newSplit) "Create split" else "Add to split", color = Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Scrolls when a pop-up has many people listed. */
@Composable
private fun Modifier.verticalScrollIfLong(): Modifier =
    this.heightIn(max = 460.dp).verticalScroll(rememberScrollState())

/** A white outlined dropdown field with a floating label, the same look as the split dropdown. */
@Composable
internal fun <T> WhiteDropdownField(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onChoose: (T) -> Unit,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true, enabled = enabled, singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier.menuAnchor(type = MenuAnchorType.PrimaryNotEditable, enabled = enabled).fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled, onDismissRequest = { expanded = false },
            modifier = Modifier.background(Panel).heightIn(max = 300.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option), fontFamily = LuxurySerif, color = Ink) },
                    onClick = { onChoose(option); expanded = false }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Who owes you, across splits
// ---------------------------------------------------------------------------------------------

/** One line per person with what they owe across every unclosed split, and a reminder button. */
@Composable
private fun SettleUpCard(people: List<PersonBalance>) {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Who owes you", color = Ink, fontFamily = LuxurySerif, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Unpaid shares across all open splits", color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp)
            people.forEach { person ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(person.name, color = Ink, fontFamily = LuxurySerif, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            person.items.joinToString(", ") { it.first.split.name },
                            color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Text("₹${money(person.owed)}", color = Coral, fontFamily = LuxurySerif, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { shareSettleUpReminder(context, person) }) {
                        Icon(Icons.Default.Share, contentDescription = "Send a reminder to ${person.name}", tint = Purple)
                    }
                }
            }
        }
    }
}

/** One reminder covering every split the person still owes for. */
internal fun shareSettleUpReminder(context: android.content.Context, person: PersonBalance) {
    val first = person.name.substringBefore(' ').takeIf { !person.name.startsWith("Person ") && !person.name.contains(" · ") }
    val text = buildString {
        append(if (first != null) "Hi $first, " else "Hi, ")
        append("a quick reminder: you owe ₹${money(person.owed)}")
        if (person.items.size == 1) append(" for ${person.items.first().first.split.name}.")
        else {
            append(" across ${person.items.size} splits:")
            person.items.forEach { (s, m) -> append("\n• ${s.split.name}: ₹${money(m.member.share - m.paidAmount)}") }
        }
        append("\nThanks!")
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Send reminder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// ---------------------------------------------------------------------------------------------
// Editing who is in a split
// ---------------------------------------------------------------------------------------------

/**
 * Changes the people in a split and their shares; the bill stays the same. The shares must add up
 * to the bill. Equal shares are worked out for you unless "Unequal shares" is on.
 */
@Composable
internal fun EditSplitPeopleDialog(summary: SplitSummary, onDismiss: () -> Unit, onSave: (List<MemberDraft>) -> Unit) {
    val total = summary.split.totalAmount
    val start = summary.members.map { it.member }
    val names = remember { mutableStateListOf(*start.map { it.name }.toTypedArray()) }
    val shares = remember { mutableStateListOf(*start.map { plainMoney(it.share) }.toTypedArray()) }
    var unequal by remember { mutableStateOf(start.map { it.share }.distinct().size > 1) }

    fun resize(count: Int) {
        while (names.size < count) { names.add("Person ${names.size + 1}"); shares.add("") }
        while (names.size > count) { names.removeAt(names.lastIndex); shares.removeAt(shares.lastIndex) }
    }
    val equal = equalMemberDrafts(total, names.size)
    val drafts = names.mapIndexed { i, n ->
        MemberDraft(n.trim().ifBlank { if (i == 0) "You" else "Person ${i + 1}" }, if (unequal) shares[i].toDoubleOrNull() ?: -1.0 else equal[i].share)
    }
    val sum = drafts.sumOf { it.share }
    val valid = drafts.all { it.share >= 0 } && kotlin.math.abs(sum - total) <= 0.05

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Panel,
        title = { Text("People in ${summary.split.name}", fontFamily = LuxurySerif, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScrollIfLong(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bill ₹${money(total)}", color = Muted, fontFamily = LuxurySerif, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("People", color = Ink, fontFamily = LuxurySerif, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(enabled = names.size > 2, onClick = { resize(names.size - 1) }) {
                        Icon(Icons.Default.Remove, contentDescription = "One person fewer", tint = Purple)
                    }
                    Text(names.size.toString(), color = Ink, fontFamily = LuxurySerif, fontSize = 16.sp)
                    IconButton(enabled = names.size < 20, onClick = { resize(names.size + 1) }) {
                        Icon(Icons.Default.Add, contentDescription = "One person more", tint = Purple)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Unequal shares", color = Ink, fontFamily = LuxurySerif, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Switch(checked = unequal, onCheckedChange = { on ->
                        unequal = on
                        if (on) equal.forEachIndexed { i, d -> shares[i] = plainMoney(d.share) }
                    })
                }
                names.indices.forEach { i ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = names[i], onValueChange = { names[i] = it }, singleLine = true,
                            label = { Text(if (i == 0) "You" else "Person ${i + 1}") },
                            modifier = Modifier.weight(1.4f), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                        )
                        OutlinedTextField(
                            value = if (unequal) shares[i] else plainMoney(equal[i].share),
                            onValueChange = { shares[i] = it.filter { c -> c.isDigit() || c == '.' } },
                            enabled = unequal, singleLine = true, label = { Text("Share ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), colors = whiteFieldColors()
                        )
                    }
                }
                if (!valid) {
                    Text("Shares add up to ₹${money(sum.coerceAtLeast(0.0))}; they must add up to ₹${money(total)}.",
                        color = Coral, fontFamily = LuxurySerif, fontSize = 12.sp)
                }
                Text("Your share sets what each spend in this split counts for you. Someone removed keeps their payments, without a name.",
                    color = Muted, fontFamily = LuxurySerif, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(drafts) }) { Text("Save", color = Coral) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun plainMoney(value: Double): String = money(value).replace(",", "")
