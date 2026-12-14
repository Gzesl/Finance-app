package com.gzesl.masareef.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.data.model.CycleSalaryOverrideEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.DebtPaymentEntity
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.data.model.MerchantCategoryRuleEntity
import com.gzesl.masareef.data.model.ObligationCycleStatusEntity
import com.gzesl.masareef.data.model.PendingAlertEntity

@Database(
    entities = [
        BudgetSettingsEntity::class,
        CycleSalaryOverrideEntity::class,
        FixedObligationEntity::class,
        ObligationCycleStatusEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        ExpenseEntity::class,
        PendingAlertEntity::class,
        MerchantCategoryRuleEntity::class,
        CycleIncomeEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class MizanDatabase : RoomDatabase() {
    abstract fun mizanDao(): MizanDao

    companion object {
        @Volatile
        private var INSTANCE: MizanDatabase? = null

        // Keep this file name: renaming it would orphan existing user data.
        const val DATABASE_NAME = "mizan25_database"

        fun getInstance(context: Context): MizanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context, DATABASE_NAME).also { INSTANCE = it }
            }
        }

        fun build(context: Context, name: String): MizanDatabase =
            Room.databaseBuilder(context.applicationContext, MizanDatabase::class.java, name)
                .addMigrations(*ALL_MIGRATIONS)
                // Schema upgrades must ship an explicit Migration so financial data is
                // never wiped. Only a downgrade (installing an older build) resets the DB.
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()

        /** v2: original notification details on expenses, alert signatures, learned merchant rules. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `notificationTitle` TEXT")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `sourcePackage` TEXT")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `notificationKey` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_notificationKey` ON `expenses` (`notificationKey`)")
                db.execSQL("ALTER TABLE `pending_alerts` ADD COLUMN `notificationKey` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_alerts_notificationKey` ON `pending_alerts` (`notificationKey`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `merchant_category_rules` (" +
                        "`merchantKey` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`displayName` TEXT NOT NULL, `updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`merchantKey`))"
                )
                // Clean up duplicates recorded by earlier versions.
                db.execSQL(DUPLICATE_NOTIFICATION_EXPENSES_DELETE_SQL)
                db.execSQL(DUPLICATE_PENDING_ALERTS_DISMISS_SQL)
            }
        }

        /** v3: monthly fuel allowance and how it is applied to the budget. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `budget_settings` ADD COLUMN `fuelMonthlyBudget` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `budget_settings` ADD COLUMN `fuelBudgetMode` TEXT NOT NULL DEFAULT 'TRACK'")
            }
        }

        /**
         * v4: bank notifications are recorded as expenses automatically. Earlier versions queued
         * them for approval by default, so purchases silently stayed out of the totals.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE `budget_settings` SET `autoSaveParsedNotifications` = 1")
            }
        }

        /** v5: money received during a cycle, stored apart from expenses. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cycle_incomes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` REAL NOT NULL, " +
                        "`note` TEXT NOT NULL, `cycleKey` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_incomes_cycleKey` ON `cycle_incomes` (`cycleKey`)")
            }
        }

        /** v6: received money is tagged as extra, per-diem (الانتدابات) or salary, and can come from SMS. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'EXTRA'")
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `payer` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `rawMessage` TEXT")
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `sender` TEXT")
                db.execSQL("ALTER TABLE `cycle_incomes` ADD COLUMN `messageKey` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_incomes_messageKey` ON `cycle_incomes` (`messageKey`)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> =
            arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
    }
}
