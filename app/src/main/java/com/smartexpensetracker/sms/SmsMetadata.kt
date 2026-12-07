package com.smartexpensetracker.sms

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.util.Locale

internal fun detectBankName(sender: String, body: String): String {
    val text = (sender + " " + body).uppercase(Locale.ROOT)
    return when {
        "ICICI" in text || sender.uppercase(Locale.ROOT).contains("ICIC") -> "ICICI"
        "STATE BANK" in text || " SBI " in " $text " || sender.uppercase(Locale.ROOT).contains("SBI") -> "SBI"
        "HDFC" in text || sender.uppercase(Locale.ROOT).contains("HDFC") -> "HDFC"
        "AXIS" in text || sender.uppercase(Locale.ROOT).contains("AXIS") -> "AXIS"
        "KOTAK" in text || sender.uppercase(Locale.ROOT).contains("KOTAK") -> "KOTAK"
        "CANARA" in text -> "CANARA"
        "BANK OF BARODA" in text || "BOB" in sender.uppercase(Locale.ROOT) -> "BOB"
        else -> "OTHER"
    }
}

internal fun extractAccountReference(body: String): String {
    val patterns = listOf(
        Regex("""(?:a/c|acct|account)\s*(?:no\.?|number)?\s*[xX*\s-]*([0-9]{3,6})""", RegexOption.IGNORE_CASE),
        Regex("""(?:ending|xx|x{3,})\s*([0-9]{3,6})""", RegexOption.IGNORE_CASE)
    )
    return patterns.firstNotNullOfOrNull { regex -> regex.find(body)?.groupValues?.get(1) }.orEmpty()
}

internal fun extractTransactionReference(body: String): String {
    val patterns = listOf(
        Regex("""(?:UPI|info)\s*[:/ ]\s*([A-Z0-9-]{8,})""", RegexOption.IGNORE_CASE),
        Regex("""(?:ref(?:erence)?(?: no)?|txn id)\s*[:# ]\s*([A-Z0-9-]{6,})""", RegexOption.IGNORE_CASE)
    )
    return patterns.firstNotNullOfOrNull { regex -> regex.find(body)?.groupValues?.get(1) }.orEmpty()
}

