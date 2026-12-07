package com.smartexpensetracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExpenseEntity::class, BudgetEntity::class, RecurringEntity::class,
        SplitEntity::class, SplitPaymentEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun splitDao(): SplitDao

    companion object {
        /**
         * v1 → v2: adds the split tables. Existing tables are untouched. The SQL must match what
         * Room generates for SplitEntity / SplitPaymentEntity exactly, or Room rejects the database.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2_SQL.forEach(db::execSQL)
            }
        }

        internal val MIGRATION_1_2_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `splits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transactionId` INTEGER NOT NULL, `name` TEXT NOT NULL, `peopleCount` INTEGER NOT NULL, `totalAmount` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)",
            "CREATE TABLE IF NOT EXISTS `split_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `splitId` INTEGER NOT NULL, `transactionId` INTEGER, `amount` REAL NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_split_payments_splitId` ON `split_payments` (`splitId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_split_payments_transactionId` ON `split_payments` (`transactionId`)"
        )

        /** v2 → v3: adds expenses.isMerchant; every existing transaction stays a merchant (1). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_2_3_SQL)
            }
        }

        internal const val MIGRATION_2_3_SQL =
            "ALTER TABLE `expenses` ADD COLUMN `isMerchant` INTEGER NOT NULL DEFAULT 1"

        @Volatile private var instance: ExpenseDatabase? = null
        fun get(context: Context): ExpenseDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ExpenseDatabase::class.java, "smart-expense.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                // Only a downgrade (older app over newer data) may reset the database. A missing
                // upgrade migration now fails loudly instead of silently deleting users' data.
                .fallbackToDestructiveMigrationOnDowngrade()
                .build().also { instance = it }
        }
    }
}
