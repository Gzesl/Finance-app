package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.BudgetSettingsEntity
import com.example.data.model.CycleSalaryOverrideEntity
import com.example.data.model.DebtEntity
import com.example.data.model.DebtPaymentEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.FixedObligationEntity
import com.example.data.model.ObligationCycleStatusEntity
import com.example.data.model.PendingAlertEntity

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
                    "mizan25_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
