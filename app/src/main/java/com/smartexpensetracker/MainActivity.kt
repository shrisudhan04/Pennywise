package com.smartexpensetracker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.smartexpensetracker.automation.Automation
import com.smartexpensetracker.data.DataFixes
import com.smartexpensetracker.security.AppLock
import com.smartexpensetracker.ui.AppViewModel
import com.smartexpensetracker.ui.TrackerApp
import com.smartexpensetracker.ui.theme.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel
    private var locked by mutableStateOf(false)
    private var authInProgress = false
    private var backgroundSince = 0L
    private var pendingAuth: ((Boolean) -> Unit)? = null

    // Screen-lock confirmation on Android 10 and older.
    private val credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        finishAuth(result.resultCode == Activity.RESULT_OK)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.load(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[AppViewModel::class.java]
        if (savedInstanceState == null) {
            locked = AppLock.isEnabled(this)
            openRequestedPage(intent)
        }
        Automation.schedule(applicationContext)
        lifecycleScope.launch {
            DataFixes.run(applicationContext, vm.db)
            Automation.runAll(applicationContext, vm.db)
        }
        setContent {
            // Status and navigation bar icons follow the app's light or dark choice.
            val dark = AppTheme.dark
            androidx.compose.runtime.LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(transparent) else androidx.activity.SystemBarStyle.light(transparent, transparent),
                    navigationBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(transparent) else androidx.activity.SystemBarStyle.light(transparent, transparent)
                )
            }
            PennywiseTheme {
                CompositionLocalProvider(LocalRippleConfiguration provides null) {
                    if (locked) LockScreen(onUnlock = ::unlock) else TrackerApp(vm, this)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.isEnabled(this) && !authInProgress && backgroundSince > 0 &&
            SystemClock.elapsedRealtime() - backgroundSince > AppLock.RELOCK_AFTER_MS
        ) locked = true
        backgroundSince = 0
        if (locked && !authInProgress) unlock()
    }

    override fun onStop() {
        super.onStop()
        if (!authInProgress) backgroundSince = SystemClock.elapsedRealtime()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequestedPage(intent)
    }

    /** Notifications open a page (Budgets, Analytics…) through this extra. */
    private fun openRequestedPage(intent: Intent?) {
        intent?.getStringExtra(EXTRA_PAGE)?.let { vm.page = it }
    }

    private fun unlock() = confirmIdentity { ok -> if (ok) locked = false }

    /** Asks for the phone's biometrics or screen lock; used to unlock and to turn the lock on or off. */
    fun confirmIdentity(onResult: (Boolean) -> Unit) {
        if (authInProgress) return
        authInProgress = true
        pendingAuth = onResult
        try {
            AppLock.authenticate(this, credentialLauncher, ::finishAuth)
        } catch (e: RuntimeException) {
            // Never leave the flag set: the next tap (or Unlock) must be able to try again.
            finishAuth(false)
        }
    }

    private fun finishAuth(ok: Boolean) {
        authInProgress = false
        pendingAuth?.invoke(ok)
        pendingAuth = null
    }

    companion object {
        const val EXTRA_PAGE = "com.smartexpensetracker.PAGE"
    }
}

@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Navy).systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = Coral, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Pennywise is locked", color = Ink, fontFamily = LuxurySerif, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("Unlock with your fingerprint, face or screen lock.", color = Muted, fontFamily = LuxurySerif)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, colors = ButtonDefaults.buttonColors(containerColor = Coral)) { Text("Unlock") }
    }
}
