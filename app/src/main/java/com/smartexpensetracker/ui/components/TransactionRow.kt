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
    val visual = categoryVisual(item.category, isIncome)
    val accent = visual.tint
    val icon = visual.icon
    val timeLabel = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(item.transactionDate))
    val merchant = item.receiver.ifBlank { item.merchant.ifBlank { item.bankName.ifBlank { "Transaction" } } }
    val detail = buildString {
        append(timeLabel)
        if (item.category.isNotBlank()) append("  ·  ").append(item.category)
        if (!tag.isNullOrBlank()) append("  ·  ").append(tag)
    }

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
                fontWeight = FontWeight.SemiBold, color = if (struckOut) Color(0xFF9A9A9A) else Color(0xFF171717),
                textDecoration = strike,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                detail,
                fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Normal, color = Color(0xFF858585),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Text(
            text = (if (isIncome) "+ " else "− ") + "₹${money(item.amount)}",
            fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (struckOut) Color(0xFF9A9A9A) else if (isIncome) Green else Coral,
            textDecoration = strike,
            maxLines = 1
        )
    }
}

