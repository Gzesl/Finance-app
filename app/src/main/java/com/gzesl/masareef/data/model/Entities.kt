package com.gzesl.masareef.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "budget_settings")
data class BudgetSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val monthlySalary: Double = 0.0,
    val bankName: String = "",
    val paydayDay: Int = 25,
    val dailyAlertEnabled: Boolean = true,
    val billReminderEnabled: Boolean = true,
    val autoUpdateCheckEnabled: Boolean = true,
    val autoSaveParsedNotifications: Boolean = true,
    val githubRepoSlug: String = "Gzesl/Finance-app",
    val lastKnownRemoteVersion: String? = null,
    /** Monthly fuel allowance per payday cycle; 0 means the fuel tracker is off. */
    @ColumnInfo(defaultValue = "0")
    val fuelMonthlyBudget: Double = 0.0,
    /** A [com.gzesl.masareef.domain.FuelBudgetMode] name. */
    @ColumnInfo(defaultValue = "'TRACK'")
    val fuelBudgetMode: String = "TRACK"
)

@Serializable
@Entity(tableName = "cycle_salary_overrides")
data class CycleSalaryOverrideEntity(
    @PrimaryKey val cycleKey: String,
    val salaryAmount: Double
)

@Serializable
@Entity(tableName = "fixed_obligations")
data class FixedObligationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val defaultAmount: Double,
    val minRangeAmount: Double? = null,
    val maxRangeAmount: Double? = null,
    val isActive: Boolean = true,
    val sortOrder: Int = 0
)

@Serializable
@Entity(
    tableName = "obligation_cycle_status",
    primaryKeys = ["obligationId", "cycleKey"],
    foreignKeys = [
        ForeignKey(
            entity = FixedObligationEntity::class,
            parentColumns = ["id"],
            childColumns = ["obligationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cycleKey"), Index("obligationId")]
)
data class ObligationCycleStatusEntity(
    val obligationId: Long,
    val cycleKey: String,
    val amount: Double,
    val isPaid: Boolean = false,
    val paidAtMillis: Long? = null
)

@Serializable
@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val initialBalance: Double,
    val remainingBalance: Double,
    val monthlyInstallment: Double,
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "debt_payments",
    foreignKeys = [
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("debtId"), Index("cycleKey")]
)
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amount: Double,
    val cycleKey: String,
    val note: String = "",
    val paidAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "expenses",
    indices = [Index("cycleKey"), Index("timestampMillis"), Index("notificationKey")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val category: String,
    val merchant: String = "",
    val note: String = "",
    val cycleKey: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val source: String = "MANUAL",
    /** Full body of the original bank notification or pasted message. */
    val rawMessage: String? = null,
    /** Title of the original notification (usually the bank or sender name). */
    val notificationTitle: String? = null,
    /** Package name of the app that posted the notification. */
    val sourcePackage: String? = null,
    /** Content signature used to detect re-posted notifications. */
    val notificationKey: String? = null
)

@Serializable
@Entity(tableName = "pending_alerts", indices = [Index("notificationKey")])
data class PendingAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String,
    val rawText: String,
    val parsedAmount: Double,
    val parsedMerchant: String,
    val suggestedCategory: String,
    val receivedAtMillis: Long = System.currentTimeMillis(),
    val status: String = "PENDING",
    val notificationKey: String? = null
)

/** Category the user chose for a merchant; applied to that merchant's future bank alerts. */
@Serializable
@Entity(tableName = "merchant_category_rules")
data class MerchantCategoryRuleEntity(
    @PrimaryKey val merchantKey: String,
    val category: String,
    val displayName: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Money received during a cycle on top of the salary (gift, transfer, loan, reimbursement…).
 * Kept apart from expenses so spending totals never change when funds are added.
 */
@Serializable
@Entity(tableName = "cycle_incomes", indices = [Index("cycleKey"), Index("messageKey")])
data class CycleIncomeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val note: String = "",
    val cycleKey: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    /** [com.gzesl.masareef.domain.IncomeKind] name: EXTRA, PER_DIEM or SALARY (salary is not added). */
    @ColumnInfo(defaultValue = "'EXTRA'") val kind: String = "EXTRA",
    /** MANUAL (entered with "جاتني فلوس") or SMS (an incoming bank credit message). */
    @ColumnInfo(defaultValue = "'MANUAL'") val source: String = "MANUAL",
    /** Who sent the money, when the bank message names them. */
    @ColumnInfo(defaultValue = "''") val payer: String = "",
    /** Full original SMS body for credits recorded from messages. */
    val rawMessage: String? = null,
    /** SMS sender address (bank name or short code). */
    val sender: String? = null,
    /** Content signature used to ignore the same message arriving twice. */
    val messageKey: String? = null
)
