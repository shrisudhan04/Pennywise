@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.smartexpensetracker.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartexpensetracker.ui.theme.*

@Composable
internal fun SettingsPage(
    sms: Boolean,
    onSms: () -> Unit,
    onCsv: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    appLock: Boolean,
    onAppLock: (Boolean) -> Unit,
    theme: String = "System",
    onTheme: (String) -> Unit = {}
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance", color = Ink, fontWeight = FontWeight.Bold)
                Text("System follows your phone's dark mode setting.", color = Muted, fontSize = 12.sp)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    com.smartexpensetracker.ui.theme.AppTheme.modes.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = theme == mode,
                            onClick = { onTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, com.smartexpensetracker.ui.theme.AppTheme.modes.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = Purple, activeContentColor = androidx.compose.ui.graphics.Color.White,
                                inactiveContainerColor = Panel, inactiveContentColor = Ink
                            )
                        ) { Text(mode) }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Security", color = Ink, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("App lock", color = Ink)
                        Text("Ask for your fingerprint, face or screen lock when Pennywise opens.", color = Muted, fontSize = 12.sp)
                    }
                    Switch(checked = appLock, onCheckedChange = onAppLock)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Backup", color = Ink, fontWeight = FontWeight.Bold)
                Text(
                    "Everything is stored only on this phone. Save a backup file to Drive or another safe place, " +
                            "and restore it on a new phone. Android's own backup also copies the data when it is on.",
                    color = Muted, fontSize = 12.sp
                )
                Button(onClick = onBackup, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Back up to a file")
                }
                OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Restore, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Restore from a backup")
                }
            }
        }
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
