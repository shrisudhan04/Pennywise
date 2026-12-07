package com.smartexpensetracker.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smartexpensetracker.MainActivity
import com.smartexpensetracker.R

/** Notification channels for the app's own reminders (transaction alerts have their own). */
internal enum class Channel(val id: String, val title: String, val description: String) {
    Budgets("budget_alerts", "Budget alerts", "When a budget reaches 80% and 100%"),
    Recurring("recurring_reminders", "Recurring payments", "Due reminders and payments added automatically"),
    Summary("monthly_summary", "Monthly summary", "Your spending at the end of each month"),
    Splits("split_suggestions", "Split payments", "Money received that looks like a share of a split")
}

/** Shows a simple notification that opens the app. Does nothing without notification permission. */
internal fun notify(context: Context, channel: Channel, id: Int, title: String, text: String, page: String? = null) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(
        NotificationChannel(channel.id, channel.title, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = channel.description
        }
    )
    val open = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (page != null) putExtra(MainActivity.EXTRA_PAGE, page)
    }
    val pending = PendingIntent.getActivity(
        context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()
    try {
        NotificationManagerCompat.from(context).notify(id, notification)
    } catch (_: SecurityException) {
        // Permission revoked between the check and the call.
    }
}
