package com.gzesl.masareef

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.data.model.MerchantCategoryRuleEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Builds a database in the version 1 layout, then opens it with the current code so Room runs
 * all migrations and validates the result against the entities.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseMigrationTest {

    @Test
    fun `upgrading from version 1 keeps data and removes duplicate notification expenses`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)

        // Let Room create the current schema, then strip it back to the version 1 layout.
        MizanDatabase.build(context, name).apply { openHelper.writableDatabase; close() }
        val path = context.getDatabasePath(name).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP INDEX `index_expenses_notificationKey`")
            db.execSQL("ALTER TABLE `expenses` DROP COLUMN `notificationTitle`")
            db.execSQL("ALTER TABLE `expenses` DROP COLUMN `sourcePackage`")
            db.execSQL("ALTER TABLE `expenses` DROP COLUMN `notificationKey`")
            db.execSQL("DROP INDEX `index_pending_alerts_notificationKey`")
            db.execSQL("ALTER TABLE `pending_alerts` DROP COLUMN `notificationKey`")
            db.execSQL("DROP TABLE `merchant_category_rules`")
            db.execSQL("DROP TABLE `cycle_incomes`")
            db.execSQL("ALTER TABLE `budget_settings` DROP COLUMN `fuelMonthlyBudget`")
            db.execSQL("ALTER TABLE `budget_settings` DROP COLUMN `fuelBudgetMode`")
            db.execSQL("INSERT INTO budget_settings (id, monthlySalary, bankName, paydayDay, dailyAlertEnabled, billReminderEnabled, autoUpdateCheckEnabled, autoSaveParsedNotifications, githubRepoSlug) VALUES (1, 5000.0, '', 25, 1, 1, 1, 0, '')")
            db.execSQL("UPDATE room_master_table SET identity_hash = 'version-1'")
            db.version = 1

            val insert = "INSERT INTO expenses (amount, category, merchant, note, cycleKey, timestampMillis, source, rawMessage) VALUES (?, ?, ?, '', '2026-11-25', ?, ?, ?)"
            db.execSQL(insert, arrayOf<Any?>(18.0, "DINING_COFFEE", "Starbucks", 1_000_000L, "NOTIFICATION", "msg A"))
            db.execSQL(insert, arrayOf<Any?>(18.0, "DINING_COFFEE", "Starbucks", 1_060_000L, "NOTIFICATION", "msg A"))
            db.execSQL(insert, arrayOf<Any?>(18.0, "DINING_COFFEE", "Starbucks", 9_000_000L, "NOTIFICATION", "msg B"))
            db.execSQL(insert, arrayOf<Any?>(70.0, "GROCERIES", "", 1_000_000L, "MANUAL", null))
        }

        val migrated = MizanDatabase.build(context, name)
        try {
            val dao = migrated.mizanDao()
            val expenses = dao.getAllExpensesOnce()
            assertEquals(3, expenses.size)
            assertNull(expenses.first().notificationKey)
            dao.upsertMerchantRule(MerchantCategoryRuleEntity("starbucks", "DINING_COFFEE", "Starbucks"))
            assertEquals(1, dao.getAllMerchantRulesOnce().size)
            val settings = dao.getSettingsOnce()!!
            assertEquals(5000.0, settings.monthlySalary, 0.01)
            assertEquals(0.0, settings.fuelMonthlyBudget, 0.01)
            assertEquals("TRACK", settings.fuelBudgetMode)
            // v4 turns on automatic recording of bank notifications.
            assertTrue(settings.autoSaveParsedNotifications)
            // v5 adds the table for funds received during a cycle.
            assertTrue(dao.getAllIncomesOnce().isEmpty())
            dao.insertIncome(CycleIncomeEntity(amount = 200.0, note = "هدية", cycleKey = "2026-11-25"))
            assertEquals(200.0, dao.getIncomesForCycleOnce("2026-11-25").single().amount, 0.01)
            // v6 tags received money; older rows count as extra money entered by hand.
            val income = dao.getIncomesForCycleOnce("2026-11-25").single()
            assertEquals("EXTRA", income.kind)
            assertEquals("MANUAL", income.source)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
