package com.gzesl.masareef.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface MizanDao {

    // Settings
    @Query("SELECT * FROM budget_settings WHERE id = 1")
    fun observeSettings(): Flow<BudgetSettingsEntity?>

    @Query("SELECT * FROM budget_settings WHERE id = 1")
    suspend fun getSettingsOnce(): BudgetSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: BudgetSettingsEntity)

    // Cycle Salary Overrides
    @Query("SELECT * FROM cycle_salary_overrides WHERE cycleKey = :cycleKey")
    fun observeCycleSalaryOverride(cycleKey: String): Flow<CycleSalaryOverrideEntity?>

    @Query("SELECT * FROM cycle_salary_overrides")
    suspend fun getAllCycleSalaryOverridesOnce(): List<CycleSalaryOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCycleSalaryOverride(override: CycleSalaryOverrideEntity)

    @Query("DELETE FROM cycle_salary_overrides WHERE cycleKey = :cycleKey")
    suspend fun deleteCycleSalaryOverride(cycleKey: String)

    // Fixed Obligations
    @Query("SELECT * FROM fixed_obligations WHERE isActive = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveObligations(): Flow<List<FixedObligationEntity>>

    @Query("SELECT * FROM fixed_obligations ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllObligationsOnce(): List<FixedObligationEntity>

    @Query("SELECT COUNT(*) FROM fixed_obligations")
    suspend fun countObligations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObligation(obligation: FixedObligationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObligations(obligations: List<FixedObligationEntity>)

    @Update
    suspend fun updateObligation(obligation: FixedObligationEntity)

    @Query("DELETE FROM fixed_obligations WHERE id = :id")
    suspend fun deleteObligationById(id: Long)

    // Obligation Cycle Statuses
    @Query("SELECT * FROM obligation_cycle_status WHERE cycleKey = :cycleKey")
    fun observeObligationStatusesForCycle(cycleKey: String): Flow<List<ObligationCycleStatusEntity>>

    @Query("SELECT * FROM obligation_cycle_status WHERE cycleKey = :cycleKey")
    suspend fun getObligationStatusesForCycleOnce(cycleKey: String): List<ObligationCycleStatusEntity>

    @Query("SELECT * FROM obligation_cycle_status")
    suspend fun getAllObligationStatusesOnce(): List<ObligationCycleStatusEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObligationStatus(status: ObligationCycleStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObligationStatuses(statuses: List<ObligationCycleStatusEntity>)

    // Debts
    @Query("SELECT * FROM debts ORDER BY isActive DESC, remainingBalance DESC, id ASC")
    fun observeAllDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts")
    suspend fun getAllDebtsOnce(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :debtId")
    suspend fun getDebtById(debtId: Long): DebtEntity?

    @Query("SELECT COUNT(*) FROM debts")
    suspend fun countDebts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebtById(id: Long)

    // Debt Payments
    @Query("SELECT * FROM debt_payments ORDER BY paidAtMillis DESC")
    fun observeAllDebtPayments(): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payments WHERE cycleKey = :cycleKey")
    fun observeDebtPaymentsForCycle(cycleKey: String): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payments")
    suspend fun getAllDebtPaymentsOnce(): List<DebtPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtPayment(payment: DebtPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtPayments(payments: List<DebtPaymentEntity>)

    // Incoming funds
    @Query("SELECT * FROM cycle_incomes WHERE cycleKey = :cycleKey ORDER BY timestampMillis DESC")
    fun observeIncomesForCycle(cycleKey: String): Flow<List<CycleIncomeEntity>>

    @Query("SELECT * FROM cycle_incomes WHERE cycleKey = :cycleKey")
    suspend fun getIncomesForCycleOnce(cycleKey: String): List<CycleIncomeEntity>

    @Query("SELECT * FROM cycle_incomes ORDER BY timestampMillis DESC")
    suspend fun getAllIncomesOnce(): List<CycleIncomeEntity>

    @Insert
    suspend fun insertIncome(income: CycleIncomeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncomes(incomes: List<CycleIncomeEntity>)

    @Update
    suspend fun updateIncome(income: CycleIncomeEntity)

    @Query("SELECT * FROM cycle_incomes WHERE id = :id")
    suspend fun getIncomeById(id: Long): CycleIncomeEntity?

    @Query("SELECT COUNT(*) FROM cycle_incomes WHERE messageKey = :key AND timestampMillis >= :sinceMillis")
    suspend fun countIncomesWithKeySince(key: String, sinceMillis: Long): Int

    @Query("SELECT * FROM cycle_incomes WHERE timestampMillis BETWEEN :fromMillis AND :toMillis")
    suspend fun getIncomesBetween(fromMillis: Long, toMillis: Long): List<CycleIncomeEntity>

    @Query("SELECT amount FROM cycle_incomes WHERE kind = 'SALARY' ORDER BY timestampMillis DESC LIMIT 3")
    suspend fun recentSalaryAmounts(): List<Double>

    @Query("DELETE FROM cycle_incomes WHERE id = :id")
    suspend fun deleteIncomeById(id: Long)

    @Query("DELETE FROM cycle_incomes")
    suspend fun clearIncomes()

    // Expenses
    @Query("SELECT * FROM expenses WHERE cycleKey = :cycleKey ORDER BY timestampMillis DESC")
    fun observeExpensesForCycle(cycleKey: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY timestampMillis DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE cycleKey = :cycleKey ORDER BY timestampMillis DESC")
    suspend fun getExpensesForCycleOnce(cycleKey: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses ORDER BY timestampMillis DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getExpenseById(id: Long): ExpenseEntity?

    @Query("SELECT COUNT(*) FROM expenses WHERE notificationKey = :key AND timestampMillis >= :sinceMillis")
    suspend fun countExpensesWithKeySince(key: String, sinceMillis: Long): Int

    @Query("SELECT * FROM expenses WHERE timestampMillis BETWEEN :fromMillis AND :toMillis ORDER BY timestampMillis")
    suspend fun getExpensesBetween(fromMillis: Long, toMillis: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE notificationKey = :key LIMIT 1")
    suspend fun getExpenseByKey(key: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE source = 'NOTIFICATION' AND timestampMillis >= :sinceMillis")
    suspend fun getNotificationExpensesSince(sinceMillis: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE source = 'NOTIFICATION'")
    suspend fun getAllNotificationExpensesOnce(): List<ExpenseEntity>

    @Query(DUPLICATE_NOTIFICATION_EXPENSES_DELETE_SQL)
    suspend fun deleteDuplicateNotificationExpenses(): Int

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    // Pending Bank Notification Alerts
    @Query("SELECT * FROM pending_alerts WHERE status = 'PENDING' ORDER BY receivedAtMillis DESC")
    fun observePendingAlerts(): Flow<List<PendingAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingAlert(alert: PendingAlertEntity): Long

    @Query("UPDATE pending_alerts SET status = :status WHERE id = :id")
    suspend fun updatePendingAlertStatus(id: Long, status: String)

    @Query("SELECT COUNT(*) FROM pending_alerts WHERE notificationKey = :key AND receivedAtMillis >= :sinceMillis")
    suspend fun countAlertsWithKeySince(key: String, sinceMillis: Long): Int

    @Query("SELECT * FROM pending_alerts WHERE receivedAtMillis >= :sinceMillis")
    suspend fun getAlertsSince(sinceMillis: Long): List<PendingAlertEntity>

    @Query("SELECT * FROM pending_alerts WHERE status = 'PENDING'")
    suspend fun getPendingAlertsOnce(): List<PendingAlertEntity>

    @Query(DUPLICATE_PENDING_ALERTS_DISMISS_SQL)
    suspend fun dismissDuplicatePendingAlerts(): Int

    // Learned merchant -> category rules
    @Query("SELECT * FROM merchant_category_rules")
    fun observeMerchantRules(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_category_rules")
    suspend fun getAllMerchantRulesOnce(): List<MerchantCategoryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantCategoryRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantRules(rules: List<MerchantCategoryRuleEntity>)

    @Query("DELETE FROM merchant_category_rules")
    suspend fun clearMerchantRules()

    // Clear all for JSON restore
    @Query("DELETE FROM pending_alerts")
    suspend fun clearPendingAlerts()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM debt_payments")
    suspend fun clearDebtPayments()

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("DELETE FROM obligation_cycle_status")
    suspend fun clearObligationStatuses()

    @Query("DELETE FROM fixed_obligations")
    suspend fun clearObligations()

    @Query("DELETE FROM cycle_salary_overrides")
    suspend fun clearCycleSalaryOverrides()

    @Transaction
    suspend fun logDebtPaymentTransaction(debtId: Long, amount: Double, cycleKey: String, note: String, nowMillis: Long) {
        val debt = getDebtById(debtId) ?: return
        val newRemaining = (debt.remainingBalance - amount).coerceAtLeast(0.0)
        val stillActive = newRemaining > 0.01
        updateDebt(
            debt.copy(
                remainingBalance = newRemaining,
                isActive = stillActive
            )
        )
        insertDebtPayment(
            DebtPaymentEntity(
                debtId = debtId,
                amount = amount,
                cycleKey = cycleKey,
                note = note,
                paidAtMillis = nowMillis
            )
        )
    }

    @Transaction
    suspend fun replaceAllDataForRestore(
        settings: BudgetSettingsEntity,
        overrides: List<CycleSalaryOverrideEntity>,
        obligations: List<FixedObligationEntity>,
        statuses: List<ObligationCycleStatusEntity>,
        debts: List<DebtEntity>,
        debtPayments: List<DebtPaymentEntity>,
        expenses: List<ExpenseEntity>,
        merchantRules: List<MerchantCategoryRuleEntity>,
        incomes: List<CycleIncomeEntity> = emptyList()
    ) {
        clearPendingAlerts()
        clearIncomes()
        clearExpenses()
        clearDebtPayments()
        clearDebts()
        clearObligationStatuses()
        clearObligations()
        clearCycleSalaryOverrides()
        clearMerchantRules()

        upsertSettings(settings.copy(id = 1))
        overrides.forEach { upsertCycleSalaryOverride(it) }
        if (obligations.isNotEmpty()) insertObligations(obligations)
        if (statuses.isNotEmpty()) insertObligationStatuses(statuses)
        if (debts.isNotEmpty()) insertDebts(debts)
        if (debtPayments.isNotEmpty()) insertDebtPayments(debtPayments)
        if (expenses.isNotEmpty()) insertExpenses(expenses)
        if (merchantRules.isNotEmpty()) insertMerchantRules(merchantRules)
        if (incomes.isNotEmpty()) insertIncomes(incomes)
    }
}

/**
 * Removes notification-sourced expenses that repeat an earlier one: same amount and the same
 * message text (or same merchant) within five minutes. The oldest entry is kept.
 */
const val DUPLICATE_NOTIFICATION_EXPENSES_DELETE_SQL = """
DELETE FROM expenses
WHERE source = 'NOTIFICATION' AND EXISTS (
    SELECT 1 FROM expenses AS earlier
    WHERE earlier.source = 'NOTIFICATION'
      AND earlier.id < expenses.id
      AND ABS(earlier.amount - expenses.amount) < 0.01
      AND ABS(earlier.timestampMillis - expenses.timestampMillis) <= 300000
      AND (
        (earlier.rawMessage IS NOT NULL AND earlier.rawMessage = expenses.rawMessage)
        OR (earlier.merchant <> '' AND earlier.merchant = expenses.merchant)
      )
)
"""

/** Dismisses pending alerts that repeat an earlier alert with the same text and amount. */
const val DUPLICATE_PENDING_ALERTS_DISMISS_SQL = """
UPDATE pending_alerts SET status = 'DUPLICATE'
WHERE status = 'PENDING' AND EXISTS (
    SELECT 1 FROM pending_alerts AS earlier
    WHERE earlier.id < pending_alerts.id
      AND ABS(earlier.parsedAmount - pending_alerts.parsedAmount) < 0.01
      AND earlier.rawText = pending_alerts.rawText
      AND ABS(earlier.receivedAtMillis - pending_alerts.receivedAtMillis) <= 43200000
)
"""
