package com.gzesl.masareef.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gzesl.masareef.BuildConfig
import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.DebtPaymentEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.data.model.ObligationCycleStatusEntity
import com.gzesl.masareef.data.model.PendingAlertEntity
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.BudgetSummary
import com.gzesl.masareef.domain.DebtProjection
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.domain.IncomeKind
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.domain.PaydayCycleInfo
import com.gzesl.masareef.domain.ReceiptScan
import com.gzesl.masareef.network.GitHubUpdateChecker
import com.gzesl.masareef.network.UpdateCheckResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ObligationItemUi(
    val obligation: FixedObligationEntity,
    val cycleAmount: Double,
    val isPaid: Boolean,
    val paidAtMillis: Long?
)

data class DebtItemUi(
    val debt: DebtEntity,
    val projection: DebtProjection,
    val payments: List<DebtPaymentEntity>
)

data class CategorySpendUi(
    val category: ExpenseCategory,
    val totalAmount: Double,
    val ratio: Float
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Result(val result: UpdateCheckResult) : UpdateUiState
}

data class MizanUiState(
    val isLoading: Boolean = true,
    val settings: BudgetSettingsEntity = BudgetSettingsEntity(),
    val cycleInfo: PaydayCycleInfo = PaydayCycleEngine.cycleForTimestamp(),
    val effectiveSalary: Double = 0.0,
    val hasSalaryOverrideForCycle: Boolean = false,
    val budgetSummary: BudgetSummary = PaydayCycleEngine.calculateBudgetSummary(
        cycle = PaydayCycleEngine.cycleForTimestamp(),
        salary = 0.0,
        obligations = emptyList(),
        statuses = emptyList(),
        debts = emptyList(),
        expensesInCycle = emptyList()
    ),
    val obligations: List<ObligationItemUi> = emptyList(),
    val debts: List<DebtItemUi> = emptyList(),
    val expensesInCycle: List<ExpenseEntity> = emptyList(),
    /** Funds received this cycle ("جاتني فلوس"), newest first. */
    val incomesInCycle: List<CycleIncomeEntity> = emptyList(),
    val categoryBreakdown: List<CategorySpendUi> = emptyList(),
    val pendingAlerts: List<PendingAlertEntity> = emptyList(),
    val updateState: UpdateUiState = UpdateUiState.Idle,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MizanViewModel(
    private val repository: MizanRepository
) : ViewModel() {

    private val updateStateFlow = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    /** A receipt image shared to the app from another app, waiting to be scanned. */
    private val sharedReceiptFlow = MutableStateFlow<String?>(null)
    val sharedReceiptUri: StateFlow<String?> = sharedReceiptFlow

    fun onReceiptShared(uri: String) {
        sharedReceiptFlow.value = uri
    }

    fun consumeSharedReceipt() {
        sharedReceiptFlow.value = null
    }

    private data class CycleBundle(
        val settings: BudgetSettingsEntity,
        val cycle: PaydayCycleInfo,
        val overrideAmount: Double?,
        val obligations: List<FixedObligationEntity>,
        val statuses: List<ObligationCycleStatusEntity>,
        val expenses: List<ExpenseEntity>,
        val incomes: List<CycleIncomeEntity>
    )

    private val cycleBundleFlow = repository.settingsFlow.flatMapLatest { settings ->
        val cycle = PaydayCycleEngine.cycleForTimestamp(paydayDay = settings.paydayDay)
        combine(
            repository.observeCycleSalaryOverride(cycle.cycleKey),
            repository.activeObligationsFlow,
            repository.observeObligationStatusesForCycle(cycle.cycleKey),
            repository.observeExpensesForCycle(cycle.cycleKey),
            repository.observeIncomesForCycle(cycle.cycleKey)
        ) { salaryOverride, obligations, statuses, expenses, incomes ->
            CycleBundle(
                settings = settings,
                cycle = cycle,
                overrideAmount = salaryOverride?.salaryAmount,
                obligations = obligations,
                statuses = statuses,
                expenses = expenses,
                incomes = incomes
            )
        }
    }

    val uiState: StateFlow<MizanUiState> = combine(
        cycleBundleFlow,
        repository.allDebtsFlow,
        repository.allDebtPaymentsFlow,
        repository.pendingAlertsFlow,
        combine(updateStateFlow, statusMessageFlow) { u, m -> u to m }
    ) { bundle, debts, debtPayments, pendingAlerts, (updateState, statusMsg) ->
        val effectiveSalary = bundle.overrideAmount ?: bundle.settings.monthlySalary
        val summary = PaydayCycleEngine.calculateBudgetSummary(
            cycle = bundle.cycle,
            salary = effectiveSalary,
            obligations = bundle.obligations,
            statuses = bundle.statuses,
            debts = debts,
            expensesInCycle = bundle.expenses,
            fuelMonthlyBudget = bundle.settings.fuelMonthlyBudget,
            fuelBudgetMode = FuelBudgetMode.fromName(bundle.settings.fuelBudgetMode),
            extraIncome = bundle.incomes.filter { IncomeKind.fromName(it.kind).addsToBalance }.sumOf { it.amount }
        )

        val statusMap = bundle.statuses.associateBy { it.obligationId }
        val obligationItems = bundle.obligations.map { obligation ->
            val status = statusMap[obligation.id]
            ObligationItemUi(
                obligation = obligation,
                cycleAmount = status?.amount ?: obligation.defaultAmount,
                isPaid = status?.isPaid == true,
                paidAtMillis = status?.paidAtMillis
            )
        }

        val paymentsByDebt = debtPayments.groupBy { it.debtId }
        val debtItems = debts.map { debt ->
            DebtItemUi(
                debt = debt,
                projection = PaydayCycleEngine.projectDebt(
                    debt = debt,
                    paydayDay = bundle.settings.paydayDay
                ),
                payments = paymentsByDebt[debt.id].orEmpty()
            )
        }

        val totalCatSpend = bundle.expenses.sumOf { it.amount }.coerceAtLeast(1.0)
        val categories = bundle.expenses
            .groupBy { ExpenseCategory.fromNameOrLabel(it.category) }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                CategorySpendUi(
                    category = cat,
                    totalAmount = sum,
                    ratio = (sum / totalCatSpend).toFloat().coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.totalAmount }

        MizanUiState(
            isLoading = false,
            settings = bundle.settings,
            cycleInfo = bundle.cycle,
            effectiveSalary = effectiveSalary,
            hasSalaryOverrideForCycle = bundle.overrideAmount != null,
            budgetSummary = summary,
            obligations = obligationItems,
            debts = debtItems,
            expensesInCycle = bundle.expenses,
            incomesInCycle = bundle.incomes,
            categoryBreakdown = categories,
            pendingAlerts = pendingAlerts,
            updateState = updateState,
            statusMessage = statusMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MizanUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    suspend fun scanReceiptText(text: String): ReceiptScan = repository.scanReceiptText(text)

    suspend fun findSavedReceipt(text: String): ExpenseEntity? = repository.findSavedReceipt(text)

    suspend fun findMatchingExpense(amount: Double, timestampMillis: Long, hasTime: Boolean): ExpenseEntity? =
        repository.findMatchingExpense(amount, timestampMillis, hasTime)

    fun saveReceiptExpense(
        amount: Double,
        category: ExpenseCategory,
        merchant: String,
        note: String,
        timestampMillis: Long,
        receiptText: String
    ) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.addReceiptExpense(amount, category, merchant, note, timestampMillis, receiptText)
            statusMessageFlow.value = "تم تسجيل الفاتورة (${PaydayCycleEngine.formatSar(amount)})"
        }
    }

    fun addExpense(
        amount: Double,
        category: ExpenseCategory,
        merchant: String,
        note: String,
        source: String = "MANUAL",
        rawMessage: String? = null
    ) {
        viewModelScope.launch {
            repository.addExpense(
                amount = amount,
                category = category,
                merchant = merchant,
                note = note,
                source = source,
                rawMessage = rawMessage
            )
            statusMessageFlow.value = "تم تسجيل المصروف (${PaydayCycleEngine.formatSar(amount)})"
        }
    }

    fun updateExpenseCategory(expense: ExpenseEntity, category: ExpenseCategory) {
        if (ExpenseCategory.fromNameOrLabel(expense.category) == category) return
        viewModelScope.launch {
            repository.updateExpenseCategory(expense, category, rememberForMerchant = true)
            statusMessageFlow.value = if (BankMessageParser.isGenericMerchant(expense.merchant)) {
                "تم تغيير التصنيف إلى ${category.arabicLabel}"
            } else {
                "تم تغيير التصنيف إلى ${category.arabicLabel}، وستُصنَّف عمليات ${expense.merchant} القادمة تلقائياً"
            }
        }
    }

    fun addIncome(amount: Double, note: String, kind: IncomeKind = IncomeKind.EXTRA) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.addIncome(amount = amount, note = note, kind = kind)
            statusMessageFlow.value = if (kind.addsToBalance) {
                "تمت إضافة ${PaydayCycleEngine.formatSar(amount)} إلى رصيد الدورة"
            } else {
                "تم تسجيل الراتب (لا يُضاف مرة ثانية للرصيد)"
            }
        }
    }

    fun updateIncome(incomeId: Long, amount: Double, note: String, kind: IncomeKind? = null) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.updateIncome(incomeId = incomeId, amount = amount, note = note, kind = kind)
            statusMessageFlow.value = "تم تعديل المبلغ المضاف"
        }
    }

    fun setIncomeKind(incomeId: Long, kind: IncomeKind) {
        viewModelScope.launch {
            repository.setIncomeKind(incomeId, kind)
            statusMessageFlow.value = when (kind) {
                IncomeKind.PER_DIEM -> "نُقل المبلغ إلى الانتدابات"
                IncomeKind.EXTRA -> "نُقل المبلغ إلى الدخل الإضافي"
                IncomeKind.SALARY -> "عُلّم المبلغ كراتب ولن يُضاف للرصيد مرة ثانية"
            }
        }
    }

    fun deleteIncome(incomeId: Long) {
        viewModelScope.launch {
            repository.deleteIncome(incomeId)
            statusMessageFlow.value = "تم حذف المبلغ المضاف"
        }
    }

    fun deleteExpense(expenseId: Long) {
        viewModelScope.launch {
            repository.deleteExpense(expenseId)
            statusMessageFlow.value = "تم حذف المصروف"
        }
    }

    fun toggleObligationPaid(item: ObligationItemUi) {
        val cycleKey = uiState.value.cycleInfo.cycleKey
        viewModelScope.launch {
            repository.toggleObligationPaid(
                obligation = item.obligation,
                cycleKey = cycleKey,
                currentStatus = ObligationCycleStatusEntity(
                    obligationId = item.obligation.id,
                    cycleKey = cycleKey,
                    amount = item.cycleAmount,
                    isPaid = item.isPaid,
                    paidAtMillis = item.paidAtMillis
                )
            )
        }
    }

    fun updateObligationAmount(
        item: ObligationItemUi,
        newAmount: Double,
        alsoUpdateDefault: Boolean
    ) {
        val cycleKey = uiState.value.cycleInfo.cycleKey
        viewModelScope.launch {
            repository.updateObligationCycleAmount(
                obligation = item.obligation,
                cycleKey = cycleKey,
                newAmount = newAmount,
                alsoUpdateDefault = alsoUpdateDefault,
                currentStatus = ObligationCycleStatusEntity(
                    obligationId = item.obligation.id,
                    cycleKey = cycleKey,
                    amount = item.cycleAmount,
                    isPaid = item.isPaid,
                    paidAtMillis = item.paidAtMillis
                )
            )
            statusMessageFlow.value = "تم تحديث مبلغ ${item.obligation.name}"
        }
    }

    fun addObligation(name: String, amount: Double, minRange: Double? = null, maxRange: Double? = null) {
        viewModelScope.launch {
            repository.addObligation(name, amount, minRange, maxRange)
            statusMessageFlow.value = "تمت إضافة الالتزام: $name"
        }
    }

    fun deleteObligation(id: Long) {
        viewModelScope.launch {
            repository.deleteObligation(id)
            statusMessageFlow.value = "تم حذف الالتزام"
        }
    }

    fun addDebt(name: String, totalBalance: Double, monthlyInstallment: Double) {
        viewModelScope.launch {
            repository.addDebt(name, totalBalance, monthlyInstallment)
            statusMessageFlow.value = "تمت إضافة الدين: $name"
        }
    }

    fun updateDebtInstallment(debt: DebtEntity, newInstallment: Double) {
        viewModelScope.launch {
            repository.updateDebtInstallment(debt, newInstallment)
            statusMessageFlow.value = "تم تحديث القسط الشهري"
        }
    }

    fun logDebtPayment(debt: DebtEntity, amount: Double, note: String) {
        val cycleKey = uiState.value.cycleInfo.cycleKey
        viewModelScope.launch {
            repository.logDebtPayment(debt.id, amount, cycleKey, note)
            statusMessageFlow.value = "تم تسجيل سداد ${PaydayCycleEngine.formatSar(amount)} لـ ${debt.name}"
        }
    }

    fun deleteDebt(debtId: Long) {
        viewModelScope.launch {
            repository.deleteDebt(debtId)
            statusMessageFlow.value = "تم حذف الدين"
        }
    }

    fun acceptPendingAlert(alert: PendingAlertEntity, categoryOverride: ExpenseCategory? = null) {
        viewModelScope.launch {
            repository.acceptPendingAlert(alert, categoryOverride)
            statusMessageFlow.value = "تم اعتماد إشعار ${alert.parsedMerchant}"
        }
    }

    fun dismissPendingAlert(alertId: Long) {
        viewModelScope.launch {
            repository.dismissPendingAlert(alertId)
        }
    }

    fun updateSalaryAndPayday(
        defaultSalary: Double,
        bankName: String,
        paydayDay: Int,
        cycleSalaryOverride: Double?
    ) {
        val cycleKey = uiState.value.cycleInfo.cycleKey
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    monthlySalary = defaultSalary,
                    bankName = bankName.trim(),
                    paydayDay = paydayDay.coerceIn(1, 28)
                )
            }
            repository.setCycleSalaryOverride(cycleKey, cycleSalaryOverride)
            statusMessageFlow.value = "تم حفظ إعدادات الراتب والدورة"
        }
    }

    fun updateFuelBudget(monthlyAmount: Double, mode: FuelBudgetMode) {
        val amount = monthlyAmount.coerceAtLeast(0.0)
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(fuelMonthlyBudget = amount, fuelBudgetMode = mode.name)
            }
            statusMessageFlow.value = if (amount <= 0.0) {
                "تم إيقاف خانة البنزين"
            } else {
                "تم حفظ مخصص البنزين: ${PaydayCycleEngine.formatSar(amount)} شهرياً (${mode.arabicLabel})"
            }
        }
    }

    fun updateAlertSettings(
        dailyAlert: Boolean,
        billReminder: Boolean,
        autoUpdateCheck: Boolean,
        autoSaveNotifications: Boolean
    ) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    dailyAlertEnabled = dailyAlert,
                    billReminderEnabled = billReminder,
                    autoUpdateCheckEnabled = autoUpdateCheck,
                    autoSaveParsedNotifications = autoSaveNotifications
                )
            }
        }
    }

    fun checkForUpdates() {
        updateStateFlow.value = UpdateUiState.Checking
        viewModelScope.launch {
            val result = GitHubUpdateChecker.checkLatestRelease(
                currentVersionName = BuildConfig.VERSION_NAME
            )
            updateStateFlow.value = UpdateUiState.Result(result)
        }
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val result = repository.importBackupJson(rawJson)
            statusMessageFlow.value = if (result.isSuccess) {
                "تم استيراد النسخة الاحتياطية بنجاح"
            } else {
                "فشل استيراد الملف: تأكد من صحة تنسيق JSON"
            }
        }
    }
}

class MizanViewModelFactory(
    private val repository: MizanRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MizanViewModel(repository) as T
    }
}
