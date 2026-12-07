package com.gzesl.masareef.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.CycleSalaryOverrideEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.DebtPaymentEntity
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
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
        PendingAlertEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MizanDatabase : RoomDatabase() {
    abstract fun mizanDao(): MizanDao

    companion object {
        @Volatile
        private var INSTANCE: MizanDatabase? = null

        fun getInstance(context: Context): MizanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MizanDatabase::class.java,
                    // Keep this file name: renaming it would orphan existing user data.
                    "mizan25_database"
                )
                    // Schema upgrades must ship an explicit Migration so financial data is
                    // never wiped. Only a downgrade (installing an older build) resets the DB.
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
