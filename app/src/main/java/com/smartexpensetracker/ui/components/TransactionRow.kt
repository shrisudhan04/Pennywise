@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.smartexpensetracker.ui.theme.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun TransactionRow(
    item: ExpenseEntity,
    inGroupedCard: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    // Struck out: a repayment linked to a split, not counted in totals.
    struckOut: Boolean = false,
    tag: String? = null
) {
    val strike = if (struckOut) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
    val isIncome = item.transactionType == "INCOME"
    val visual = remember(item.category, isIncome) { categoryVisual(item.category, isIncome) }
    val accent = visual.tint
    val icon = visual.icon
    // Text is built once per row and kept while it scrolls, not rebuilt on every frame it is drawn.
    val merchant = remember(item.receiver, item.merchant, item.bankName) {
        item.receiver.ifBlank { item.merchant.ifBlank { item.bankName.ifBlank { "Transaction" } } }
    }
    val detail = remember(item.transactionDate, item.category, tag) {
        buildString {
            append(RowTimeFormat.format(Date(item.transactionDate)))
            if (item.category.isNotBlank()) append("  ·  ").append(item.category)
            if (!tag.isNullOrBlank()) append("  ·  ").append(tag)
        }
    }
    val amountText = remember(item.amount, isIncome) { (if (isIncome) "+ " else "− ") + "₹${money(item.amount)}" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(50),
            color = accent.copy(alpha = 0.12f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = item.category, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                merchant,
                fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, color = if (struckOut) Muted else Ink,
                textDecoration = strike,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                detail,
                fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Normal, color = Muted,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Text(
            text = amountText,
            fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (struckOut) Muted else if (isIncome) Green else Coral,
            textDecoration = strike,
            maxLines = 1
        )
    }
}


/** One formatter for every row (rows are composed on the main thread only). */
private val RowTimeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
