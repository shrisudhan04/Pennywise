package com.smartexpensetracker.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs every migration on a real SQLite database created with the version 1 schema, then checks
 * the result matches what Room expects for the current version (the schema it exports to
 * app/schemas). A mismatch here is what crashes the app for existing users after an update.
 */
class MigrationTest {
    private lateinit var migrated: Connection
    private lateinit var fresh: Connection

    /** Version 1, as Room created it (from the first release's generated code). */
    private val v1 = listOf(
        "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` REAL NOT NULL, `merchant` TEXT NOT NULL, `receiver` TEXT NOT NULL, `category` TEXT NOT NULL, `transactionType` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `bankName` TEXT NOT NULL, `accountReference` TEXT NOT NULL, `transactionReference` TEXT NOT NULL, `transactionDate` INTEGER NOT NULL, `smsSender` TEXT NOT NULL, `smsHash` TEXT NOT NULL, `notes` TEXT NOT NULL, `manuallyAdded` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_expenses_smsHash` ON `expenses` (`smsHash`)",
        "CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `monthKey` TEXT NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `recurring` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `frequency` TEXT NOT NULL, `nextDate` INTEGER NOT NULL, `reminderEnabled` INTEGER NOT NULL)"
    )

    @Before fun open() {
        migrated = DriverManager.getConnection("jdbc:sqlite::memory:")
        fresh = DriverManager.getConnection("jdbc:sqlite::memory:")
    }

    @After fun close() {
        migrated.close()
        fresh.close()
    }

    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }

    private fun Connection.rows(sql: String): List<List<String?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).map { rs.getString(it) }) }
        }
    }

    /** CREATE statements from the exported schema of the current version, with table names filled in. */
    private fun exportedSchema(version: Int): List<String> {
        val path = "com.smartexpensetracker.data.ExpenseDatabase/$version.json"
        val json = javaClass.classLoader!!.getResource(path)?.readText()
            ?: error("$path not found: build once so Room exports it to app/schemas")
        val out = mutableListOf<String>()
        var table = ""
        Regex(""""(tableName|createSql)"\s*:\s*"((?:[^"\\]|\\.)*)"""").findAll(json).forEach { m ->
            val value = m.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
            if (m.groupValues[1] == "tableName") table = value else out += value.replace("\${TABLE_NAME}", table)
        }
        return out
    }

    /** Everything Room checks: columns (type, not null, default, key) and indices, per table. */
    private fun Connection.describe(): Map<String, String> {
        val tables = rows("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' ORDER BY name")
            .map { it[0]!! }
        return tables.associateWith { t ->
            val columns = rows("PRAGMA table_info(`$t`)").map { "${it[1]} ${it[2]} notnull=${it[3]} default=${it[4]} pk=${it[5]}" }.sorted()
            val indices = rows("PRAGMA index_list(`$t`)").filter { it[3] == "c" }.map { idx ->
                "${idx[1]} unique=${idx[2]} on " + rows("PRAGMA index_info(`${idx[1]}`)").joinToString(",") { it[2]!! }
            }.sorted()
            (columns + indices).joinToString("\n")
        }
    }

    @Test fun `migrating from version 1 gives exactly the current schema`() {
        v1.forEach { migrated.exec(it) }
        migrated.exec("INSERT INTO expenses (amount, merchant, receiver, category, transactionType, paymentMethod, bankName, accountReference, transactionReference, transactionDate, smsSender, smsHash, notes, manuallyAdded, createdAt) VALUES (210, 'Cafe', 'Cafe', 'Food & Dining', 'EXPENSE', 'UPI', '', '', '', 1, '', 'h1', '', 1, 1)")
        migrated.exec("INSERT INTO recurring (title, amount, category, frequency, nextDate, reminderEnabled) VALUES ('Netflix', 199, 'Entertainment', 'Monthly', 1, 1)")
        ExpenseDatabase.MIGRATION_1_2_SQL.forEach { migrated.exec(it) }
        migrated.exec("INSERT INTO splits (transactionId, name, peopleCount, totalAmount, createdAt) VALUES (1, 'Dinner', 3, 210, 1)")
        ExpenseDatabase.MIGRATION_2_3_SQL.forEach { migrated.exec(it) }
        ExpenseDatabase.MIGRATION_3_4_SQL.forEach { migrated.exec(it) }
        ExpenseDatabase.MIGRATION_4_5_SQL.forEach { migrated.exec(it) }
        ExpenseDatabase.MIGRATION_5_6_SQL.forEach { migrated.exec(it) }

        exportedSchema(6).forEach { fresh.exec(it) }
        assertEquals(fresh.describe(), migrated.describe())

        // Existing data comes through: still a merchant, auto-add on, and the split's people.
        assertEquals(listOf(listOf("1")), migrated.rows("SELECT isMerchant FROM expenses"))
        assertEquals(listOf(listOf("1")), migrated.rows("SELECT autoAdd FROM recurring"))
        assertEquals(
            listOf(listOf("You", "70.0", "1", "0"), listOf("Person 2", "70.0", "0", "1"), listOf("Person 3", "70.0", "0", "2")),
            migrated.rows("SELECT name, share, isMe, position FROM split_members WHERE splitId = 1 ORDER BY position")
        )
        // The split's own transaction becomes its one spend, at the full bill.
        assertEquals(listOf(listOf("1", "1", "210.0")), migrated.rows("SELECT splitId, transactionId, fullAmount FROM split_bills"))
    }
}
