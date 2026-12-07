package com.smartexpensetracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema history (exported to app/schemas, checked by MigrationTest):
 *  1  expenses, budgets, recurring
 *  2  + splits, split_payments
 *  3  + expenses.isMerchant
 *  4  + split_members, split_payments.memberId, recurring.autoAdd, index on expenses.transactionDate
 *  5  + split_bills (a split can hold several spends)
 *  6  + goals (moved from SharedPreferences), custom_categories
 */
@Database(
    entities = [
        ExpenseEntity::class, BudgetEntity::class, RecurringEntity::class,
        SplitEntity::class, SplitPaymentEntity::class, SplitMemberEntity::class, SplitBillEntity::class,
        GoalEntity::class, CustomCategoryEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun splitDao(): SplitDao
    abstract fun goalDao(): GoalDao
    abstract fun customCategoryDao(): CustomCategoryDao

    companion object {
        /** v1 → v2: adds the split tables. Existing tables are untouched. */
        internal val MIGRATION_1_2_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `splits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transactionId` INTEGER NOT NULL, `name` TEXT NOT NULL, `peopleCount` INTEGER NOT NULL, `totalAmount` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)",
            "CREATE TABLE IF NOT EXISTS `split_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `splitId` INTEGER NOT NULL, `transactionId` INTEGER, `amount` REAL NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_split_payments_splitId` ON `split_payments` (`splitId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_split_payments_transactionId` ON `split_payments` (`transactionId`)"
        )

        /** v2 → v3: adds expenses.isMerchant; every existing transaction stays a merchant (1). */
        internal val MIGRATION_2_3_SQL = listOf(
            "ALTER TABLE `expenses` ADD COLUMN `isMerchant` INTEGER NOT NULL DEFAULT 1"
        )

        /**
         * v3 → v4: people and shares for splits (existing splits get "You" and "Person 2…n" with
         * equal shares), who paid, auto-add for recurring payments, and a date index.
         */
        internal val MIGRATION_3_4_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `split_members` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `splitId` INTEGER NOT NULL, `name` TEXT NOT NULL, `share` REAL NOT NULL, `isMe` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_split_members_splitId` ON `split_members` (`splitId`)",
            "ALTER TABLE `split_payments` ADD COLUMN `memberId` INTEGER",
            "ALTER TABLE `recurring` ADD COLUMN `autoAdd` INTEGER NOT NULL DEFAULT 1",
            "CREATE INDEX IF NOT EXISTS `index_expenses_transactionDate` ON `expenses` (`transactionDate`)",
            """WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 100)
               INSERT INTO `split_members` (`splitId`, `name`, `share`, `isMe`, `position`)
               SELECT s.`id`, CASE WHEN seq.n = 1 THEN 'You' ELSE 'Person ' || seq.n END,
                      ROUND(s.`totalAmount` / s.`peopleCount`, 2), seq.n = 1, seq.n - 1
               FROM `splits` s JOIN seq ON seq.n <= s.`peopleCount`"""
        )

        /** v4 → v5: the spends of a split; each existing split gets its own transaction as its one spend. */
        internal val MIGRATION_4_5_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `split_bills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `splitId` INTEGER NOT NULL, `transactionId` INTEGER NOT NULL, `fullAmount` REAL NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_split_bills_splitId` ON `split_bills` (`splitId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_split_bills_transactionId` ON `split_bills` (`transactionId`)",
            "INSERT INTO `split_bills` (`splitId`, `transactionId`, `fullAmount`) SELECT `id`, `transactionId`, `totalAmount` FROM `splits`"
        )

        /** v5 → v6: goals move into the database (copied from preferences by DataFixes); custom categories. */
        internal val MIGRATION_5_6_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `goals` (`id` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `cadence` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `custom_categories` (`name` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, PRIMARY KEY(`name`))"
        )

        private fun migration(from: Int, sql: List<String>) = object : Migration(from, from + 1) {
            override fun migrate(db: SupportSQLiteDatabase) = sql.forEach(db::execSQL)
        }

        val MIGRATION_1_2 = migration(1, MIGRATION_1_2_SQL)
        val MIGRATION_2_3 = migration(2, MIGRATION_2_3_SQL)
        val MIGRATION_3_4 = migration(3, MIGRATION_3_4_SQL)
        val MIGRATION_4_5 = migration(4, MIGRATION_4_5_SQL)
        val MIGRATION_5_6 = migration(5, MIGRATION_5_6_SQL)

        @Volatile private var instance: ExpenseDatabase? = null
        fun get(context: Context): ExpenseDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ExpenseDatabase::class.java, databaseName)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                // Only a downgrade (older app over newer data) may reset the database. A missing
                // upgrade migration fails loudly instead of silently deleting users' data.
                .fallbackToDestructiveMigrationOnDowngrade()
                .build().also { instance = it }
        }

        const val DATABASE_NAME = "smart-expense.db"

        /** On-device UI tests set this before the app starts, so they never touch real data. */
        @Volatile var databaseName: String = DATABASE_NAME
    }
}
