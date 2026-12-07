@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.sms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
internal fun SmsPage(
    enabled: Boolean,
    onScan: () -> Unit,
    onTestNotification: () -> Unit,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Scan bank and UPI SMS from a selected date range. Processing stays on this device.",
            color = Muted,
            fontFamily = LuxurySerif,
            fontSize = 13.sp,
            lineHeight = 17.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (enabled) "SMS permission enabled" else "SMS permission disabled",
                modifier = Modifier.weight(1f),
                color = if (enabled) Green else Coral,
                fontFamily = LuxurySerif,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Switch(checked = enabled, onCheckedChange = { onToggle() })
        }
        Button(
            onClick = onScan,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(50.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
            Text("Choose Period & Scan SMS", fontFamily = LuxurySerif, fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = onTestNotification,
            modifier = Modifier.fillMaxWidth().height(40.dp),
            shape = RoundedCornerShape(50.dp),
            border = BorderStroke(1.dp, Purple),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Purple),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text("Test Notification", fontFamily = LuxurySerif, fontSize = 13.sp)
        }
        Text(
            "Detected transactions are shown for review before they are saved. OTP, promotional, failed and reversed messages are filtered.",
            color = Muted,
            fontFamily = LuxurySerif,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
    }
}

