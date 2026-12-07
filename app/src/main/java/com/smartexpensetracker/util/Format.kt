package com.smartexpensetracker.util

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.util.Locale

internal fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)
