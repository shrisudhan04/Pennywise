package com.smartexpensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import com.smartexpensetracker.data.DataFixes
import com.smartexpensetracker.data.ExpenseDatabase
import com.smartexpensetracker.ui.TrackerApp
import com.smartexpensetracker.ui.theme.PennywiseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = ExpenseDatabase.get(this)
        lifecycleScope.launch { DataFixes.run(applicationContext, database) }
        setContent {
            PennywiseTheme {
                CompositionLocalProvider(LocalRippleConfiguration provides null) {
                    TrackerApp(database, this)
                }
            }
        }
    }
}
