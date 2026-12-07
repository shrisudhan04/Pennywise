package com.smartexpensetracker.export

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.smartexpensetracker.data.*
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun exportCsv(activity: ComponentActivity, items: List<ExpenseEntity>) {
    try {
        val file = File(activity.cacheDir, "transactions.csv")
        FileWriter(file).use { writer ->
            writer.append("Date,Amount,Merchant,Receiver,Category,Transaction Type,Payment Method,Bank,Notes\n")
            items.forEach { item ->
                val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(item.transactionDate))
                val fields = listOf(
                    date, item.amount.toString(), item.merchant, item.receiver,
                    item.category, item.transactionType, item.paymentMethod,
                    item.bankName, item.notes
                )
                writer.append(fields.joinToString(",") { field ->
                    "\"" + field.replace("\"", "\"\"") + "\""
                }.plus("\n"))
            }
        }
        Toast.makeText(activity, "CSV file created: ${file.name}", Toast.LENGTH_LONG).show()
    } catch (error: Exception) {
        Toast.makeText(activity, "CSV export failed: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
    }
}

