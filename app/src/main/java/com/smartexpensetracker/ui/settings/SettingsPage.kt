@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.ui.theme.*

@Composable
internal fun SettingsPage(sms: Boolean, onSms: () -> Unit, onCsv: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Privacy & local data", color = Ink, fontWeight = FontWeight.Bold)
                Text("Expense records are stored in the local app database.", color = Muted)
                OutlinedButton(onClick = onSms, modifier = Modifier.fillMaxWidth()) {
                    Text(if (sms) "Manage SMS tracking" else "Enable SMS tracking")
                }
                Button(onClick = onCsv, modifier = Modifier.fillMaxWidth()) {
                    Icon(imageVector = Icons.Default.FileDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export transactions CSV")
                }
            }
        }
    }
}

