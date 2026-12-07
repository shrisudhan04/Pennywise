@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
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
internal fun PennywiseDonutChart(values: List<Double>, colors: List<Color>, animationKey: String) {
    val chartAnimation = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(animationKey, values) {
        chartAnimation.snapTo(0f)
        chartAnimation.animateTo(
            1f,
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 1100,
                easing = androidx.compose.animation.core.FastOutSlowInEasing
            )
        )
    }
    val chartProgress = chartAnimation.value
    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val stroke = 28.dp.toPx()
            val total = values.sum().coerceAtLeast(0.01)
            var angle = -90f
            values.forEachIndexed { index, value ->
                val fullSweep = (value / total * 360.0).toFloat().coerceAtLeast(0f)
                val animatedSweep = fullSweep * chartProgress
                drawArc(color = colors[index], startAngle = angle + 2.5f, sweepAngle = (animatedSweep - 5f).coerceAtLeast(0f), useCenter = false, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Butt))
                angle += fullSweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("CATEGORIES", color = Muted, fontFamily = Poppins, fontSize = 9.sp, letterSpacing = 1.sp)
            AnimatedAnalyticsCount(values.size, animationKey)
            Text("tracked", color = Muted, fontFamily = Poppins, fontSize = 10.sp)
        }
    }
}

@Composable
internal fun AnimatedAnalyticsAmount(
    value: Double,
    animationKey: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    val animated = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(animationKey, value) {
        animated.snapTo(0f)
        animated.animateTo(
            value.toFloat(),
            androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        )
    }
    Text(
        text = "₹${money(animated.value.toDouble())}",
        modifier = modifier,
        color = color,
        fontFamily = LuxurySerif,
        fontSize = fontSize,
        fontWeight = FontWeight.Medium,
        maxLines = 1
    )
}

@Composable
internal fun AnimatedAnalyticsCount(value: Int, animationKey: String) {
    val animated = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(animationKey, value) {
        animated.snapTo(0f)
        animated.animateTo(value.toFloat(), androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Text("${animated.value.toInt()}", color = Ink, fontFamily = LuxurySerif, fontSize = 30.sp)
}

@Composable
internal fun AnimatedAnalyticsPercent(value: Double, animationKey: String) {
    val animated = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(animationKey, value) {
        animated.snapTo(0f)
        animated.animateTo(value.toFloat(), androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Text("${animated.value.toInt()}%", color = Muted, fontFamily = Poppins, fontSize = 11.sp)
}

@Composable
internal fun AnimatedAnalyticsCompactNumber(value: Double, animationKey: String, color: Color) {
    val animated = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(animationKey, value) {
        animated.snapTo(0f)
        animated.animateTo(value.toFloat(), androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Text(
        if (value > 0) "${String.format(Locale.US, "%.1f", animated.value)}k" else "–",
        color = color,
        fontFamily = Poppins,
        fontSize = 8.sp,
        maxLines = 1
    )
}

@Composable
internal fun AnalyticsSummaryCard(label1: String, value1: Double, label2: String, value2: Double, label3: String, value3: Double, isRate: Boolean = false) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(Triple(label1, value1, Green), Triple(label2, value2, Coral), Triple(label3, value3, Purple)).forEach { (label, value, color) ->
                Column(Modifier.weight(1f)) {
                    Text(label, color = Muted, fontFamily = Poppins, fontSize = 10.sp)
                    val animated = remember(label) { androidx.compose.animation.core.Animatable(0f) }
                    androidx.compose.runtime.LaunchedEffect(label, value) {
                        animated.snapTo(0f)
                        animated.animateTo(value.toFloat(), androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    }
                    Text(if (isRate && label == label3) "${String.format(Locale.US, "%.1f", animated.value)}%" else "₹${money(animated.value.toDouble())}", color = color, fontFamily = LuxurySerif, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsTrendChart(items: List<ExpenseEntity>, animationKey: String) {
    val days = (6 downTo 0).map { offset ->
        val day = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -offset) }
        val start = java.util.Calendar.getInstance().apply { timeInMillis = day.timeInMillis; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
        val end = start + 86_400_000L
        val value = items.filter { it.transactionDate >= start && it.transactionDate < end }.sumOf { it.amount }
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(start)) to value
    }
    val max = days.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { (label, value) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val targetBarHeight = (100f * (value / max).toFloat()).coerceAtLeast(if (value > 0) 7f else 3f)
                val barAnimation = remember(label) { androidx.compose.animation.core.Animatable(0f) }
                androidx.compose.runtime.LaunchedEffect(animationKey, targetBarHeight) {
                    barAnimation.snapTo(0f)
                    barAnimation.animateTo(targetBarHeight, androidx.compose.animation.core.tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                }
                val animatedBarHeight = barAnimation.value.dp
                AnimatedAnalyticsCompactNumber(value / 1000.0, animationKey, color = Muted)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth(0.68f).height(animatedBarHeight).clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)).background(if (value > 0) Purple else Color(0xFFF0E9E3)))
                Spacer(Modifier.height(7.dp)); Text(label, color = Muted, fontFamily = Poppins, fontSize = 9.sp)
            }
        }
    }
}

internal fun analyticsCategoryIcon(category: String): androidx.compose.ui.graphics.vector.ImageVector {
    val value = category.lowercase(Locale.getDefault())
    return when {
        "food" in value || "dining" in value || "restaurant" in value -> Icons.Default.Restaurant
        "transport" in value || "travel" in value -> Icons.Default.DirectionsCar
        "shop" in value -> Icons.Default.ShoppingBag
        "bill" in value || "utilit" in value || "rent" in value -> Icons.AutoMirrored.Filled.ReceiptLong
        "health" in value || "medical" in value -> Icons.Default.MedicalServices
        "education" in value -> Icons.Default.School
        "income" in value || "salary" in value -> Icons.Default.AccountBalanceWallet
        else -> Icons.AutoMirrored.Filled.ReceiptLong
    }
}

