@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.smartexpensetracker.ui.editor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.smartexpensetracker.data.*
import com.smartexpensetracker.ui.splits.*
import com.smartexpensetracker.ui.theme.*
import kotlin.math.abs

/**
 * Everything the Add / Edit transaction pop-up holds while it is open. Lives in the ViewModel, so
 * a half-typed transaction survives rotation.
 */
internal class TransactionEditorState {
    var visible by mutableStateOf(false)
    var editingId by mutableStateOf<Long?>(null)
    var amountText by mutableStateOf("")
    var merchantText by mutableStateOf("")
    var category by mutableStateOf("Other")
    var transactionType by mutableStateOf("EXPENSE")
    var rememberMerchantRule by mutableStateOf(false)
    var applyCategoryToAll by mutableStateOf(false)
    var originalMerchantForRule by mutableStateOf("")
    var originalCategoryForRule by mutableStateOf("Other")
    var originalBankForRule by mutableStateOf("")
    var originalAccountForRule by mutableStateOf("")
    var originalSenderForRule by mutableStateOf("")
    var isMerchant by mutableStateOf(true)
    /** Once the user ticks or unticks "Is merchant", typing a name no longer changes it. */
    var isMerchantTouched by mutableStateOf(false)
    var splitEnabled by mutableStateOf(false)
    var splitName by mutableStateOf("")
    var splitCountText by mutableStateOf("2")
    var splitUnequal by mutableStateOf(false)
    var memberNames by mutableStateOf(listOf("You", ""))
    var memberShares by mutableStateOf(listOf("", ""))
    var splitPaymentEnabled by mutableStateOf(false)
    var splitPaymentSplitId by mutableStateOf<Long?>(null)
    var splitPaymentMemberId by mutableStateOf<Long?>(null)
    /** Date of the transaction (now for a new one): goals are measured for its period. */
    var transactionDate by mutableStateOf(System.currentTimeMillis())
    /** Part of a split with several spends: the split is managed from the Transactions tab. */
    var splitLocked by mutableStateOf(false)
    var lockedSplitName by mutableStateOf("")
    var lockedSpendCount by mutableStateOf(0)
    var lockedFullAmount by mutableStateOf(0.0)

    fun openAdd(type: String = "EXPENSE") {
        editingId = null
        amountText = ""
        merchantText = ""
        category = if (type == "INCOME") "Income" else "Other"
        transactionType = type
        rememberMerchantRule = false
        applyCategoryToAll = false
        originalMerchantForRule = ""
        originalCategoryForRule = "Other"
        originalBankForRule = ""
        originalAccountForRule = ""
        originalSenderForRule = ""
        isMerchant = true
        isMerchantTouched = false
        resetSplit(null, emptyList())
        splitPaymentEnabled = false
        splitPaymentSplitId = null
        splitPaymentMemberId = null
        transactionDate = System.currentTimeMillis()
        splitLocked = false
        visible = true
    }

    fun openEdit(
        item: ExpenseEntity,
        split: SplitEntity?,
        members: List<SplitMemberEntity>,
        linked: SplitPaymentEntity?,
        spendsInSplit: Int = if (split != null) 1 else 0,
        fullAmount: Double? = null
    ) {
        editingId = item.id
        transactionDate = item.transactionDate
        splitLocked = split != null && spendsInSplit > 1
        lockedSplitName = split?.name.orEmpty()
        lockedSpendCount = spendsInSplit
        lockedFullAmount = fullAmount ?: item.amount
        // A split transaction stores only the user's share; the editor shows the full bill
        // (for a split of several spends, the user's share, which cannot be changed here).
        amountText = (if (splitLocked) item.amount else fullAmount ?: split?.totalAmount ?: item.amount).toString()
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
        isMerchant = item.isMerchant
        isMerchantTouched = true
        resetSplit(split, members)
        if (split == null) splitName = item.receiver.ifBlank { item.merchant }
        splitPaymentEnabled = linked != null
        splitPaymentSplitId = linked?.splitId
        splitPaymentMemberId = linked?.memberId
        visible = true
    }

    private fun resetSplit(split: SplitEntity?, members: List<SplitMemberEntity>) {
        splitEnabled = split != null
        splitName = split?.name.orEmpty()
        val people = split?.peopleCount ?: 2
        splitCountText = people.toString()
        val saved = members.sortedBy { it.position }
        memberNames = List(people) { i -> saved.getOrNull(i)?.name ?: if (i == 0) "You" else "" }
        memberShares = List(people) { i -> saved.getOrNull(i)?.share?.let(::plainAmount) ?: "" }
        // Unequal when the saved shares differ by more than rounding.
        splitUnequal = saved.size >= 2 && saved.maxOf { it.share } - saved.minOf { it.share } > 0.011
    }

    /** Changes the number of people, keeping the names and shares already typed. */
    fun setPeopleCount(text: String) {
        splitCountText = text.filter(Char::isDigit).take(2)
        val n = splitCountText.toIntOrNull()?.coerceIn(1, 50) ?: return
        memberNames = List(n) { i -> memberNames.getOrNull(i) ?: if (i == 0) "You" else "" }
        memberShares = List(n) { i -> memberShares.getOrNull(i) ?: "" }
    }

    fun setMemberName(index: Int, name: String) {
        memberNames = memberNames.toMutableList().also { it[index] = name }
    }

    fun setMemberShare(index: Int, share: String) {
        memberShares = memberShares.toMutableList().also { it[index] = share.filter { c -> c.isDigit() || c == '.' } }
    }

    /**
     * The people and shares to save, or an error message. Equal shares are worked out from the
     * total; unequal ones must add up to it.
     */
    fun memberDrafts(total: Double): Pair<List<MemberDraft>?, String?> {
        val people = splitCountText.toIntOrNull() ?: return null to "Enter how many people share this bill (2 or more)"
        if (people < 2) return null to "Enter how many people share this bill (2 or more)"
        if (!splitUnequal) return equalMemberDrafts(total, people, memberNames) to null
        val shares = memberShares.take(people).map { it.toDoubleOrNull() }
        if (shares.any { it == null || it < 0 }) return null to "Enter each person's share"
        val sum = shares.sumOf { it!! }
        if (abs(sum - total) > 0.01) return null to "Shares add up to ₹${plainAmount(sum)}, not the bill of ₹${plainAmount(total)}"
        return equalMemberDrafts(total, people, memberNames).mapIndexed { i, d -> d.copy(share = shares[i]!!) } to null
    }
}

/** What this transaction will count as for the user: their share when it is split. */
internal fun TransactionEditorState.previewMyAmount(): Double {
    val amount = amountText.toDoubleOrNull() ?: return 0.0
    if (splitLocked || !splitEnabled || transactionType != "EXPENSE") return amount
    return memberDrafts(amount).first?.firstOrNull()?.share ?: amount
}

/** A spending goal and where it stands with this transaction included. */
internal data class GoalProgress(val title: String, val spent: Double, val limit: Double)

@Composable
internal fun GoalProgressSection(goals: List<GoalProgress>) {
    goals.forEach { goal ->
        val over = goal.spent > goal.limit
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = Coral, modifier = Modifier.size(15.dp))
                Text(goal.title, color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 6.dp))
                Text("₹${com.smartexpensetracker.util.money(goal.spent)} / ₹${com.smartexpensetracker.util.money(goal.limit)}",
                    color = Ink, fontFamily = LuxurySerif, fontSize = 11.sp)
            }
            LinearProgressIndicator(
                progress = { (goal.spent / goal.limit).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                color = if (over) Coral else Green,
                trackColor = Color(0xFFF0E9E3)
            )
            Text(
                if (over) "Over the goal by ₹${com.smartexpensetracker.util.money(goal.spent - goal.limit)} with this spend"
                else "₹${com.smartexpensetracker.util.money(goal.limit - goal.spent)} remaining with this spend",
                color = if (over) Coral else Muted, fontFamily = LuxurySerif, fontSize = 11.sp
            )
        }
    }
}

internal fun plainAmount(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else "%.2f".format(java.util.Locale.US, value)

/** What happened when the editor was saved: an error keeps the pop-up open. */
internal data class EditorSaveResult(val error: String? = null, val messages: List<String> = emptyList())

/** Saves the editor's transaction, its split or split payment, and any category or merchant rules. */
internal suspend fun TransactionEditorState.save(context: Context, db: ExpenseDatabase): EditorSaveResult {
    val dao = db.expenseDao()
    val splitDao = db.splitDao()
    val parsedAmount = amountText.toDoubleOrNull()
    if (parsedAmount == null || parsedAmount <= 0 || merchantText.isBlank()) {
        return EditorSaveResult("Enter a valid amount and merchant")
    }
    val editing = editingId
    val linked = editing?.let { id -> splitDao.getPayments().firstOrNull { it.transactionId == id } }
    val wantsSplit = !splitLocked && splitEnabled && transactionType == "EXPENSE" && linked == null
    val wantsPayment = transactionType == "INCOME" && splitPaymentEnabled
    val drafts = if (wantsSplit) memberDrafts(parsedAmount).also { (_, error) -> if (error != null) return EditorSaveResult(error) }.first else null
    if (wantsPayment && splitPaymentSplitId == null) return EditorSaveResult("Choose the split this payment is for")

    // Save exactly what the category field shows: match a list name ignoring case, keep a
    // custom name as typed, and fall back to "Other" when it was cleared.
    val typedCategory = category.trim()
    val finalCategory = categories.firstOrNull { it.equals(typedCategory, ignoreCase = true) } ?: typedCategory.ifBlank { "Other" }
    category = finalCategory
    // A split keeps only the user's share on the transaction (e.g. 210 / 3 = 70).
    val storedAmount = drafts?.first()?.share ?: parsedAmount
    val merchant = merchantText.trim()

    val savedId: Long = if (editing == null) {
        dao.insert(
            ExpenseEntity(
                amount = storedAmount, merchant = merchant, receiver = merchant, category = finalCategory,
                transactionType = transactionType, smsHash = newManualTransactionKey(), manuallyAdded = true,
                isMerchant = isMerchant
            )
        )
    } else {
        dao.getById(editing)?.let {
            dao.update(
                it.copy(
                    amount = storedAmount, merchant = merchant, receiver = merchant, category = finalCategory,
                    transactionType = transactionType, isMerchant = isMerchant
                )
            )
        }
        editing
    }
    val messages = mutableListOf<String>()
    if (savedId > 0 && !splitLocked) {
        if (drafts != null) {
            splitDao.saveSplit(savedId, splitName.trim().ifBlank { merchant }, parsedAmount, drafts)
        } else {
            // Split unticked: the transaction now holds the full amount again.
            splitDao.splitForTransaction(savedId)?.let {
                splitDao.deleteSplit(it.id)
                splitDao.setTransactionAmount(savedId, storedAmount)
            }
        }
        if (transactionType == "INCOME") {
            val chosen = splitPaymentSplitId
            val keep = wantsPayment && linked?.splitId == chosen && linked?.memberId == splitPaymentMemberId
            if (linked != null && !keep) splitDao.deletePayment(linked.id)
            if (wantsPayment && chosen != null && !keep) {
                splitDao.insertPayment(
                    SplitPaymentEntity(splitId = chosen, transactionId = savedId, amount = storedAmount, note = merchant, memberId = splitPaymentMemberId)
                )
            }
        }
    }
    if (applyCategoryToAll && editing != null) {
        // Apply the category to every transaction from this receiver. Fresh rows, not the on-screen
        // list: that can still hold the pre-edit copy, and writing it back would undo the edit.
        val edited = dao.getById(editing)
        val target = (edited?.receiver?.takeIf { it.isNotBlank() } ?: edited?.merchant.orEmpty()).trim()
        if (target.isNotBlank()) {
            MerchantRules.saveCategory(context, target, finalCategory)
            dao.getAll().forEach { t ->
                val receiver = (t.receiver.takeIf { it.isNotBlank() } ?: t.merchant).trim()
                if (receiver.equals(target, ignoreCase = true) && t.category != finalCategory) dao.update(t.copy(category = finalCategory))
            }
        }
    }
    if (rememberMerchantRule && originalMerchantForRule.isNotBlank()) {
        MerchantRules.saveLearning(
            context = context, bankName = originalBankForRule, accountReference = originalAccountForRule,
            smsSender = originalSenderForRule, originalDescriptor = originalMerchantForRule,
            learnedMerchant = merchant, learnedCategory = finalCategory
        )
        messages += "Merchant learning rule saved"
    }
    visible = false
    editingId = null
    return EditorSaveResult(messages = messages)
}

/** The Add / Edit transaction pop-up. */
@Composable
internal fun TransactionEditorDialog(
    state: TransactionEditorState,
    splitSummaries: List<SplitSummary>,
    splitPayments: List<SplitPaymentEntity>,
    onSave: () -> Unit,
    onRemoveLinkedPayment: (Long) -> Unit,
    goalProgress: List<GoalProgress> = emptyList(),
    onRemoveFromSplit: (Long) -> Unit = {}
) = with(state) {
        // Set when the transaction being edited is a repayment linked to a split.
        val editorLinkedPayment = editingId?.let { id -> splitPayments.firstOrNull { it.transactionId == id } }
        AlertDialog(
            onDismissRequest = { visible = false },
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
                        label = {
                            Text(
                                when {
                                    splitLocked -> "Your share ₹"
                                    splitEnabled && transactionType == "EXPENSE" -> "Total bill ₹"
                                    else -> "Amount ₹"
                                }
                            )
                        },
                        enabled = !splitLocked,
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
                        onValueChange = {
                            merchantText = it
                            // Follows the name until the user decides: people are not merchants.
                            if (!isMerchantTouched) isMerchant = !PartyKind.looksLikePerson(it)
                        },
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
                        Checkbox(checked = isMerchant, onCheckedChange = { isMerchant = it; isMerchantTouched = true })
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
                    LaunchedEffect(visible, editingId) {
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
                    GoalProgressSection(goalProgress)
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
                        // No split part on an income. Incomes are linked to a split from Transactions
                        // (select them, then "Add split"); an existing link is kept as it is on save.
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
                                onRemoveLinkedPayment(editorLinkedPayment.id)
                            }) { Text("Remove", color = Coral, fontFamily = LuxurySerif) }
                        }
                    } else if (splitLocked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2E8)).padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("In split \"$lockedSplitName\"", color = Ink, fontFamily = LuxurySerif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("One of $lockedSpendCount spends · full amount ₹${com.smartexpensetracker.util.money(lockedFullAmount)}",
                                    color = Muted, fontFamily = LuxurySerif, fontSize = 11.sp)
                            }
                            TextButton(onClick = { editingId?.let(onRemoveFromSplit) }) { Text("Remove", color = Coral, fontFamily = LuxurySerif) }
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
                            onCountChange = { setPeopleCount(it) },
                            totalAmount = amountText.toDoubleOrNull(),
                            unequal = splitUnequal,
                            onUnequalChange = { splitUnequal = it },
                            names = memberNames,
                            shares = memberShares,
                            onPersonNameChange = { i, v -> setMemberName(i, v) },
                            onPersonShareChange = { i, v -> setMemberShare(i, v) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onSave, shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)) {
                    Text("Save", fontFamily = LuxurySerif, fontWeight = FontWeight.SemiBold, color = Color(0xFFE85D32))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { visible = false },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", fontFamily = LuxurySerif, fontWeight = FontWeight.Medium, color = Color(0xFF806F63))
                }
            }
        )
}
