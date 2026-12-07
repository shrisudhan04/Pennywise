@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import java.util.Locale

internal data class CategoryVisual(
    val icon: ImageVector,
    val tint: Color
)

internal fun categoryVisual(category: String, isIncome: Boolean = false): CategoryVisual {
    val categoryLower = category.lowercase(Locale.getDefault())
    val tint = when {
        isIncome -> Color(0xFF258A55)
        "food" in categoryLower || "dining" in categoryLower -> Color(0xFFE66A3C)
        "transport" in categoryLower || "travel" in categoryLower -> Color(0xFF3979C8)
        "shopping" in categoryLower -> Color(0xFF8063C9)
        "bill" in categoryLower || "utility" in categoryLower -> Color(0xFF398AAB)
        "health" in categoryLower -> Color(0xFFD65C72)
        "education" in categoryLower -> Color(0xFF8A68B5)
        "grocer" in categoryLower -> Color(0xFF39966A)
        "rent" in categoryLower || "home" in categoryLower -> Color(0xFFB47A42)
        "entertain" in categoryLower -> Color(0xFFB05C9B)
        else -> Color(0xFF6D78A0)
    }
    val icon = when {
        isIncome -> Icons.Default.AccountBalanceWallet
        "food" in categoryLower || "dining" in categoryLower -> Icons.Default.Restaurant
        "transport" in categoryLower || "travel" in categoryLower -> Icons.Default.DirectionsCar
        "shopping" in categoryLower -> Icons.Default.ShoppingBag
        "bill" in categoryLower || "utility" in categoryLower -> Icons.AutoMirrored.Filled.ReceiptLong
        "health" in categoryLower -> Icons.Default.MedicalServices
        "education" in categoryLower -> Icons.Default.School
        "grocer" in categoryLower -> Icons.Default.LocalGroceryStore
        "rent" in categoryLower || "home" in categoryLower -> Icons.Default.Home
        "entertain" in categoryLower -> Icons.Default.Movie
        else -> Icons.AutoMirrored.Filled.ReceiptLong
    }
    return CategoryVisual(icon, tint)
}

@Composable
internal fun CategoryIconBadge(
    category: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 38.dp
) {
    val visual = categoryVisual(category)
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(50),
        color = visual.tint.copy(alpha = 0.12f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = visual.icon,
                contentDescription = category,
                tint = visual.tint,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

