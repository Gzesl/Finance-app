package com.gzesl.masareef.data.repository

import com.gzesl.masareef.data.local.MizanDao
import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.CycleSalaryOverrideEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.DebtPaymentEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.data.model.ObligationCycleStatusEntity
import com.gzesl.masareef.data.model.PendingAlertEntity
import com.gzesl.masareef.domain.PaydayCycleEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val settings: BudgetSettingsEntity,
    val cycleSalaryOverrides: List<CycleSalaryOverrideEntity> = emptyList(),
    val fixedObligations: List<FixedObligationEntity> = emptyList(),
    val obligationCycleStatuses: List<ObligationCycleStatusEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val debtPayments: List<DebtPaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList()
)

class MizanRepository(
    private val dao: MizanDao
) {
    private val seedMutex = Mutex()
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val settingsFlow: Flow<BudgetSettingsEntity> =
        dao.observeSettings().map { it ?: BudgetSettingsEntity() }

    val activeObligationsFlow: Flow<List<FixedObligationEntity>> =
        dao.observeActiveObligations()

    val allDebtsFlow: Flow<List<DebtEntity>> =
        dao.observeAllDebts()

    val allDebtPaymentsFlow: Flow<List<DebtPaymentEntity>> =
        dao.observeAllDebtPayments()

    val allExpensesFlow: Flow<List<ExpenseEntity>> =
        dao.observeAllExpenses()

    val pendingAlertsFlow: Flow<List<PendingAlertEntity>> =
        dao.observePendingAlerts()

    fun observeCycleSalaryOverride(cycleKey: String): Flow<CycleSalaryOverrideEntity?> =
        dao.observeCycleSalaryOverride(cycleKey)

    fun observeObligationStatusesForCycle(cycleKey: String): Flow<List<ObligationCycleStatusEntity>> =
        dao.observeObligationStatusesForCycle(cycleKey)

    fun observeExpensesForCycle(cycleKey: String): Flow<List<ExpenseEntity>> =
        dao.observeExpensesForCycle(cycleKey)

    fun observeDebtPaymentsForCycle(cycleKey: String): Flow<List<DebtPaymentEntity>> =
        dao.observeDebtPaymentsForCycle(cycleKey)

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            if (dao.getSettingsOnce() == null) {
                dao.upsertSettings(BudgetSettingsEntity())
            }
            if (dao.countObligations() == 0) {
                dao.insertObligations(
                    listOf(
                        FixedObligationEntity(
                            name = "تحويل لطفية",
                            defaultAmount = 1800.0,
                            minRangeAmount = 1300.0,
                            maxRangeAmount = 2300.0,
                            sortOrder = 1
                        ),
                        FixedObligationEntity(
                            name = "دواء فوندايو",
                            defaultAmount = 815.0,
                            sortOrder = 2
                        ),
                        FixedObligationEntity(
                            name = "فواتير سداد",
                            defaultAmount = 301.0,
                            sortOrder = 3
                        ),
                        FixedObligationEntity(
                            name = "تحويل لمجدي",
                            defaultAmount = 200.0,
                            sortOrder = 4
                        )
                    )
                )
            }
            if (dao.countDebts() == 0) {
                dao.insertDebt(
                    DebtEntity(
                        name = "البطاقة الائتمانية",
                        initialBalance = 2700.0,
                        remainingBalance = 2700.0,
                        monthlyInstallment = 500.0
                    )
                )
            }
        }
    }

    suspend fun getSettingsOnce(): BudgetSettingsEntity {
        ensureSeeded()
        return dao.getSettingsOnce() ?: BudgetSettingsEntity()
    }

    suspend fun updateSettings(transform: (BudgetSettingsEntity) -> BudgetSettingsEntity) {
        val current = getSettingsOnce()
        dao.upsertSettings(transform(current).copy(id = 1))
    }

    suspend fun setCycleSalaryOverride(cycleKey: String, amount: Double?) {
        if (amount == null) {
            dao.deleteCycleSalaryOverride(cycleKey)
        } else {
            dao.upsertCycleSalaryOverride(CycleSalaryOverrideEntity(cycleKey, amount))
        }
    }

    suspend fun toggleObligationPaid(
        obligation: FixedObligationEntity,
        cycleKey: String,
        currentStatus: ObligationCycleStatusEntity?
    ) {
        val newPaid = !(currentStatus?.isPaid ?: false)
        val amount = currentStatus?.amount ?: obligation.defaultAmount
        dao.upsertObligationStatus(
            ObligationCycleStatusEntity(
                obligationId = obligation.id,
                cycleKey = cycleKey,
                amount = amount,
                isPaid = newPaid,
                paidAtMillis = if (newPaid) System.currentTimeMillis() else null
            )
        )
    }

    suspend fun updateObligationCycleAmount(
        obligation: FixedObligationEntity,
        cycleKey: String,
        newAmount: Double,
        alsoUpdateDefault: Boolean,
        currentStatus: ObligationCycleStatusEntity?
    ) {
        dao.upsertObligationStatus(
            ObligationCycleStatusEntity(
                obligationId = obligation.id,
                cycleKey = cycleKey,
                amount = newAmount,
                isPaid = currentStatus?.isPaid ?: false,
                paidAtMillis = currentStatus?.paidAtMillis
            )
        )
        if (alsoUpdateDefault) {
            dao.updateObligation(obligation.copy(defaultAmount = newAmount))
        }
    }

    suspend fun addObligation(
        name: String,
        defaultAmount: Double,
        minRange: Double? = null,
        maxRange: Double? = null
    ) {
        val count = dao.countObligations()
        dao.insertObligation(
            FixedObligationEntity(
                name = name.trim(),
                defaultAmount = defaultAmount,
                minRangeAmount = minRange,
                maxRangeAmount = maxRange,
                sortOrder = count + 1
            )
        )
    }

    suspend fun deleteObligation(obligationId: Long) {
        dao.deleteObligationById(obligationId)
    }

    suspend fun addDebt(name: String, totalBalance: Double, monthlyInstallment: Double) {
        dao.insertDebt(
            DebtEntity(
                name = name.trim(),
                initialBalance = totalBalance,
                remainingBalance = totalBalance,
                monthlyInstallment = monthlyInstallment,
                isActive = totalBalance > 0.0
            )
        )
    }

    suspend fun updateDebtInstallment(debt: DebtEntity, newInstallment: Double) {
        dao.updateDebt(debt.copy(monthlyInstallment = newInstallment.coerceAtLeast(1.0)))
    }

    suspend fun logDebtPayment(debtId: Long, amount: Double, cycleKey: String, note: String) {
        if (amount <= 0.0) return
        dao.logDebtPaymentTransaction(
            debtId = debtId,
            amount = amount,
            cycleKey = cycleKey,
            note = note.trim(),
            nowMillis = System.currentTimeMillis()
        )
    }

    suspend fun deleteDebt(debtId: Long) {
        dao.deleteDebtById(debtId)
    }

    suspend fun addExpense(
        amount: Double,
        category: ExpenseCategory,
        merchant: String,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        source: String = "MANUAL",
        rawMessage: String? = null
    ) {
        val settings = getSettingsOnce()
        val cycleKey = PaydayCycleEngine.cycleForTimestamp(timestampMillis, settings.paydayDay).cycleKey
        dao.insertExpense(
            ExpenseEntity(
                amount = amount,
                category = category.name,
                merchant = merchant.trim(),
                note = note.trim(),
                cycleKey = cycleKey,
                timestampMillis = timestampMillis,
                source = source,
                rawMessage = rawMessage
            )
        )
    }

    suspend fun deleteExpense(expenseId: Long) {
        dao.deleteExpenseById(expenseId)
    }

    suspend fun recordIncomingBankAlert(
        packageName: String,
        title: String,
        rawText: String,
        parsedAmount: Double,
        parsedMerchant: String,
        suggestedCategory: ExpenseCategory
    ) {
        val settings = getSettingsOnce()
        if (settings.autoSaveParsedNotifications) {
            addExpense(
                amount = parsedAmount,
                category = suggestedCategory,
                merchant = parsedMerchant,
                note = "تسجيل تلقائي من إشعار البنك",
                source = "NOTIFICATION",
                rawMessage = rawText
            )
        } else {
            dao.insertPendingAlert(
                PendingAlertEntity(
                    packageName = packageName,
                    title = title,
                    rawText = rawText,
                    parsedAmount = parsedAmount,
                    parsedMerchant = parsedMerchant,
                    suggestedCategory = suggestedCategory.name
                )
            )
        }
    }

    suspend fun acceptPendingAlert(alert: PendingAlertEntity, categoryOverride: ExpenseCategory? = null) {
        val category = categoryOverride ?: ExpenseCategory.fromNameOrLabel(alert.suggestedCategory)
        addExpense(
            amount = alert.parsedAmount,
            category = category,
            merchant = alert.parsedMerchant,
            note = "من إشعار: ${alert.title}",
            timestampMillis = alert.receivedAtMillis,
            source = "NOTIFICATION",
            rawMessage = alert.rawText
        )
        dao.updatePendingAlertStatus(alert.id, "ACCEPTED")
    }

    suspend fun dismissPendingAlert(alertId: Long) {
        dao.updatePendingAlertStatus(alertId, "DISMISSED")
    }

    suspend fun exportBackupJson(): String {
        ensureSeeded()
        val snapshot = BackupSnapshot(
            settings = dao.getSettingsOnce() ?: BudgetSettingsEntity(),
            cycleSalaryOverrides = dao.getAllCycleSalaryOverridesOnce(),
            fixedObligations = dao.getAllObligationsOnce(),
            obligationCycleStatuses = dao.getAllObligationStatusesOnce(),
            debts = dao.getAllDebtsOnce(),
            debtPayments = dao.getAllDebtPaymentsOnce(),
            expenses = dao.getAllExpensesOnce()
        )
        return json.encodeToString(snapshot)
    }

    suspend fun importBackupJson(rawJson: String): Result<BackupSnapshot> {
        return runCatching {
            val snapshot = json.decodeFromString<BackupSnapshot>(rawJson)
            dao.replaceAllDataForRestore(
                settings = snapshot.settings,
                overrides = snapshot.cycleSalaryOverrides,
                obligations = snapshot.fixedObligations,
                statuses = snapshot.obligationCycleStatuses,
                debts = snapshot.debts,
                debtPayments = snapshot.debtPayments,
                expenses = snapshot.expenses
            )
            snapshot
        }
    }
}
