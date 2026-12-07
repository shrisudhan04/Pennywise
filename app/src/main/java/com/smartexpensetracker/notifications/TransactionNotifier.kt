package com.smartexpensetracker.notifications

import android.Manifest
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.widget.RemoteViews
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smartexpensetracker.R
import com.smartexpensetracker.data.*
import com.smartexpensetracker.util.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val TRANSACTION_NOTIFICATION_CHANNEL_ID = "transaction_alerts"
internal const val TRANSACTION_NOTIFICATION_CHANNEL_NAME = "Transaction Alerts"

internal fun showTransactionNotification(context: Context, item: ExpenseEntity) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) return

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = android.app.NotificationChannel(
            TRANSACTION_NOTIFICATION_CHANNEL_ID,
            TRANSACTION_NOTIFICATION_CHANNEL_NAME,
            android.app.NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when bank SMS transactions are automatically detected"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    val isCredit = item.transactionType.equals("INCOME", ignoreCase = true)
    val amountText = (if (isCredit) "+" else "−") + "₹" + money(item.amount)
    val title = if (isCredit) "CREDIT ALERT" else "DEBIT ALERT"
    val message = if (isCredit) "Money received in your account." else "Money spent from your account."
    val transactionName = item.receiver.ifBlank { item.merchant.ifBlank { item.category } }
    val dateText = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(item.transactionDate))
    val timeText = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(item.transactionDate))
    val details = "${item.paymentMethod.ifBlank { "Bank SMS" }} · $dateText"
    // A condensed technical sans-serif gives the merchant label a Nothing-inspired look.
    // It uses a bundled Android system typeface and does not require downloading fonts.
    val merchantLabel = SpannableString(transactionName).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isNotEmpty()) {
            setSpan(
                TypefaceSpan("sans-serif-condensed"),
                0,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }
    val amountColor = if (isCredit) android.graphics.Color.rgb(53, 217, 128) else android.graphics.Color.rgb(255, 107, 114)

    // Custom notification views provide the navy alert-card design from the reference.
    val compactView = RemoteViews(context.packageName, R.layout.notification_transaction).apply {
        setTextViewText(R.id.notification_title, title)
        setTextViewText(R.id.notification_message, message)
        setTextViewText(R.id.notification_transaction_name, merchantLabel)
        setTextViewText(R.id.notification_details, details)
        setTextViewText(R.id.notification_amount, amountText)
        setTextViewText(R.id.notification_time, timeText)
        setTextColor(R.id.notification_amount, amountColor)
        // Show the actual Pennywise launcher artwork in the notification's leading tile.
        setTextViewText(R.id.notification_symbol, "")
        setTextViewCompoundDrawables(
            R.id.notification_symbol,
            R.mipmap.ic_launcher,
            0,
            0,
            0
        )
    }

    val expandedView = RemoteViews(context.packageName, R.layout.notification_transaction_expanded).apply {
        setTextViewText(R.id.notification_title, title)
        setTextViewText(R.id.notification_message, message)
        setTextViewText(R.id.notification_transaction_name, merchantLabel)
        setTextViewText(R.id.notification_details, details)
        setTextViewText(R.id.notification_amount, amountText)
        setTextViewText(R.id.notification_time, timeText)
        setTextColor(R.id.notification_amount, amountColor)
        // Show the actual Pennywise launcher artwork in the notification's leading tile.
        setTextViewText(R.id.notification_symbol, "")
        setTextViewCompoundDrawables(
            R.id.notification_symbol,
            R.mipmap.ic_launcher,
            0,
            0,
            0
        )
    }

    val pennywiseLauncherIcon = BitmapFactory.decodeResource(
        context.resources,
        R.mipmap.ic_launcher
    )

    val notification = NotificationCompat.Builder(context, TRANSACTION_NOTIFICATION_CHANNEL_ID)
        // Pennywise launcher icon is used as the notification identity.
        .setSmallIcon(R.mipmap.ic_launcher)
        .setLargeIcon(pennywiseLauncherIcon)
        .setContentTitle(title)
        .setContentText("$message $transactionName $amountText")
        .setCustomContentView(compactView)
        .setCustomBigContentView(expandedView)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setColor(android.graphics.Color.parseColor("#0B1F3A"))
        .setColorized(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setShowWhen(true)
        .setWhen(item.transactionDate)
        .setOnlyAlertOnce(true)
        .setAutoCancel(true)
        .build()

    try {
        NotificationManagerCompat.from(context).notify(item.smsHash.hashCode(), notification)
    } catch (_: SecurityException) {
        // Notification permission is optional; transaction has already been saved.
    }
}

