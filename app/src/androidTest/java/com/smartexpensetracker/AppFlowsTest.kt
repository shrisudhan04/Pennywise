package com.smartexpensetracker

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smartexpensetracker.data.ExpenseDatabase
import com.smartexpensetracker.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main flows on a real device, through the screens a person uses: add an expense, delete it
 * and undo, switch to dark mode. The app runs on its own test database ("ui-test.db"), so the
 * phone's real data is never read or changed; settings the tests touch are put back afterwards.
 */
@RunWith(AndroidJUnit4::class)
class AppFlowsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val savedSettings = mutableMapOf<String, Any?>()

    companion object {
        private const val TEST_DB = "ui-test.db"

        @BeforeClass @JvmStatic fun useTestDatabase() {
            ExpenseDatabase.databaseName = TEST_DB
            ApplicationProvider.getApplicationContext<Context>().deleteDatabase(TEST_DB)
        }
    }

    @Before fun start() {
        // No lock screen, no notification prompt, light theme: the starting point every test expects.
        val security = context.getSharedPreferences("security", 0)
        val settings = context.getSharedPreferences("settings", 0)
        savedSettings["app_lock"] = security.all["app_lock"]
        savedSettings["asked_notifications"] = settings.all["asked_notifications"]
        savedSettings["theme"] = settings.all["theme"]
        security.edit().putBoolean("app_lock", false).commit()
        settings.edit().putBoolean("asked_notifications", true).putString("theme", "Light").commit()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        find("Recent Transactions", timeout = 15_000)
    }

    @After fun finish() {
        scenario.close()
        val security = context.getSharedPreferences("security", 0).edit()
        val settings = context.getSharedPreferences("settings", 0).edit()
        (savedSettings["app_lock"] as? Boolean)?.let { security.putBoolean("app_lock", it) } ?: security.remove("app_lock")
        (savedSettings["asked_notifications"] as? Boolean)?.let { settings.putBoolean("asked_notifications", it) } ?: settings.remove("asked_notifications")
        (savedSettings["theme"] as? String)?.let { settings.putString("theme", it) } ?: settings.remove("theme")
        security.commit()
        settings.commit()
    }

    @Test fun addingAnExpenseShowsItInTransactions() {
        addExpense("UITest Cafe", "123.45")
        click("Transactions")
        find("UITest Cafe")
        find("123.45")
    }

    @Test fun deletedTransactionComesBackWithUndo() {
        addExpense("UITest Undo", "42")
        click("Transactions")
        longClick("UITest Undo")
        click("Delete selected")
        click("Delete")
        waitUntilGone("UITest Undo")
        click("Undo")
        find("UITest Undo")
    }

    @Test fun darkModeCanBeChosenInSettings() {
        click("More pages")
        click("Settings")
        click("Dark")
        waitUntil("the app to switch to dark") { onMain { AppTheme.dark } }
        click("Light")
        waitUntil("the app to switch back to light") { onMain { !AppTheme.dark } }
        assertFalse(onMain { AppTheme.dark })
    }

    // ---- Steps ------------------------------------------------------------------------------

    private fun addExpense(merchant: String, amount: String) {
        click("Expense")
        find("Add transaction")
        val fields = editableFields()
        assertTrue("the pop-up has amount and merchant fields", fields.size >= 2)
        setText(fields[0], amount)
        setText(editableFields()[1], merchant)
        click("Save")
        waitUntilGone("Add transaction")
    }

    // ---- Screen helpers (accessibility tree, so they work with Compose) ----------------------

    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun root(): AccessibilityNodeInfo? = instrumentation.uiAutomation.rootInActiveWindow

    private fun allNodes(): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            out += n
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root())
        return out
    }

    /** A node whose text or description is exactly [text] (falling back to one that contains it). */
    private fun lookup(text: String): AccessibilityNodeInfo? {
        val nodes = allNodes()
        return nodes.firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }
            ?: nodes.firstOrNull { it.text?.toString()?.contains(text) == true || it.contentDescription?.toString()?.contains(text) == true }
    }

    private fun find(text: String, timeout: Long = 8_000): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + timeout
        while (true) {
            lookup(text)?.let { return it }
            if (SystemClock.uptimeMillis() > end) throw AssertionError("\"$text\" did not appear on screen")
            SystemClock.sleep(200)
        }
    }

    private fun waitUntilGone(text: String, timeout: Long = 8_000) {
        val end = SystemClock.uptimeMillis() + timeout
        while (lookup(text) != null) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError("\"$text\" is still on screen")
            SystemClock.sleep(200)
        }
    }

    private fun waitUntil(what: String, timeout: Long = 8_000, check: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeout
        while (!check()) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError("Timed out waiting for $what")
            SystemClock.sleep(200)
        }
    }

    private fun actionable(text: String, action: Int): AccessibilityNodeInfo {
        var node: AccessibilityNodeInfo? = find(text)
        val wanted = if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK) { n: AccessibilityNodeInfo -> n.isLongClickable } else { n -> n.isClickable }
        while (node != null && !wanted(node)) node = node.parent
        return node ?: throw AssertionError("Nothing to press for \"$text\"")
    }

    private fun click(text: String) {
        assertTrue("pressed \"$text\"", actionable(text, AccessibilityNodeInfo.ACTION_CLICK).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
        SystemClock.sleep(300)
    }

    private fun longClick(text: String) {
        assertTrue("long-pressed \"$text\"", actionable(text, AccessibilityNodeInfo.ACTION_LONG_CLICK).performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
        instrumentation.waitForIdleSync()
        SystemClock.sleep(300)
    }

    private fun editableFields(): List<AccessibilityNodeInfo> = allNodes().filter { it.isEditable }

    private fun setText(node: AccessibilityNodeInfo, value: String) {
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        assertTrue("typed \"$value\"", node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
        instrumentation.waitForIdleSync()
    }
}
