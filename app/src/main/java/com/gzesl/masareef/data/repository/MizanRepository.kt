package com.gzesl.masareef.data.repository

import com.gzesl.masareef.data.local.MizanDao
import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.data.model.CycleSalaryOverrideEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.DebtPaymentEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.data.model.MerchantCategoryRuleEntity
import com.gzesl.masareef.data.model.ObligationCycleStatusEntity
import com.gzesl.masareef.data.model.PendingAlertEntity
import com.gzesl.masareef.domain.BankAlertAnalysis
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.IgnoreReason
import com.gzesl.masareef.domain.IncomeClassifier
import com.gzesl.masareef.domain.IncomeKind
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.domain.ReceiptParser
import com.gzesl.masareef.domain.ReceiptScan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    val expenses: List<ExpenseEntity> = emptyList(),
    val merchantRules: List<MerchantCategoryRuleEntity> = emptyList(),
    val incomes: List<CycleIncomeEntity> = emptyList()
)

/** What happened to an incoming bank notification. */
sealed interface AlertIngestResult {
    data class Recorded(val expenseId: Long) : AlertIngestResult
    data class Queued(val alertId: Long) : AlertIngestResult
    data object Duplicate : AlertIngestResult
    data object NotAnExpense : AlertIngestResult
    /** An incoming credit (salary, per-diem or other money) stored apart from expenses. */
    data class IncomeRecorded(val incomeId: Long, val kind: IncomeKind) : AlertIngestResult
    data class Ignored(val reason: IgnoreReason) : AlertIngestResult
}

class MizanRepository(
    private val dao: MizanDao
) {
    companion object {
        /** Serializes notification ingestion across every repository instance in the process. */
        private val ingestMutex = Mutex()

        /** Identical notification text from the same app within this window is a re-post. */
        const val EXACT_DUPLICATE_WINDOW_MILLIS = 12 * 60 * 60 * 1000L

        /** Same amount and merchant within this window (e.g. bank app + SMS) is one transaction. */
        const val NEAR_DUPLICATE_WINDOW_MILLIS = 5 * 60 * 1000L
        const val UNKNOWN_MERCHANT_DUPLICATE_WINDOW_MILLIS = 2 * 60_000L

        /** Stored source of automatically captured bank SMS (kept as-is for existing data). */
        const val SOURCE_NOTIFICATION = "NOTIFICATION"
        /** Prefix of [ExpenseEntity.sourcePackage] for expenses captured from an SMS; the sender follows. */
        const val SMS_SOURCE_PREFIX = "sms:"
        const val INCOME_SOURCE_SMS = "SMS"
        const val SOURCE_RECEIPT = "RECEIPT"

        /** A bank SMS for the same amount this close to a saved receipt is the same purchase. */
        const val RECEIPT_SMS_MATCH_WINDOW_MILLIS = 30 * 60_000L

        /** How far a receipt's printed time may be from an existing expense of the same amount. */
        const val RECEIPT_MATCH_WINDOW_MILLIS = 3 * 60 * 60_000L

        /** Learned payer → income kind rules share the merchant rules table under this prefix. */
        const val INCOME_RULE_PREFIX = "income:"
    }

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

    fun observeIncomesForCycle(cycleKey: String): Flow<List<CycleIncomeEntity>> =
        dao.observeIncomesForCycle(cycleKey)

    fun observeDebtPaymentsForCycle(cycleKey: String): Flow<List<DebtPaymentEntity>> =
        dao.observeDebtPaymentsForCycle(cycleKey)

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            if (dao.getSettingsOnce() == null) {
                dao.upsertSettings(BudgetSettingsEntity())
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
        rawMessage: String? = null,
        notificationTitle: String? = null,
        sourcePackage: String? = null,
        notificationKey: String? = null
    ): Long {
        val settings = getSettingsOnce()
        val cycleKey = PaydayCycleEngine.cycleForTimestamp(timestampMillis, settings.paydayDay).cycleKey
        return dao.insertExpense(
            ExpenseEntity(
                amount = amount,
                category = category.name,
                merchant = merchant.trim(),
                note = note.trim(),
                cycleKey = cycleKey,
                timestampMillis = timestampMillis,
                source = source,
                rawMessage = rawMessage,
                notificationTitle = notificationTitle,
                sourcePackage = sourcePackage,
                notificationKey = notificationKey
            )
        )
    }

    /**
     * Changes an expense's category. When [rememberForMerchant] is set and the expense has a real
     * merchant, future bank alerts from that merchant are classified the same way.
     */
    suspend fun updateExpenseCategory(
        expense: ExpenseEntity,
        category: ExpenseCategory,
        rememberForMerchant: Boolean = true
    ) {
        dao.updateExpense(expense.copy(category = category.name))
        if (rememberForMerchant) learnMerchantCategory(expense.merchant, category)
    }

    suspend fun learnMerchantCategory(merchant: String, category: ExpenseCategory) {
        if (BankMessageParser.isGenericMerchant(merchant)) return
        val key = BankMessageParser.merchantKey(merchant)
        if (key.isBlank()) return
        dao.upsertMerchantRule(
            MerchantCategoryRuleEntity(
                merchantKey = key,
                category = category.name,
                displayName = merchant.trim()
            )
        )
    }

    suspend fun learnedRules(): Map<String, ExpenseCategory> =
        dao.getAllMerchantRulesOnce().filterNot { it.merchantKey.startsWith(INCOME_RULE_PREFIX) }.associate { it.merchantKey to ExpenseCategory.fromNameOrLabel(it.category) }

    /**
     * Records money received during the cycle (gift, transfer, loan…). It raises the free balance
     * of the cycle it falls in and never touches expenses or spending totals.
     */
    suspend fun addIncome(
        amount: Double,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        kind: IncomeKind = IncomeKind.EXTRA
    ): Long {
        require(amount > 0) { "amount must be positive" }
        val settings = getSettingsOnce()
        val cycleKey = PaydayCycleEngine.cycleForTimestamp(timestampMillis, settings.paydayDay).cycleKey
        return dao.insertIncome(
            CycleIncomeEntity(
                amount = amount,
                note = note.trim(),
                cycleKey = cycleKey,
                timestampMillis = timestampMillis,
                kind = kind.name
            )
        )
    }

    /** Corrects the amount or note of a recorded top-up; its date and cycle stay the same. */
    suspend fun updateIncome(incomeId: Long, amount: Double, note: String, kind: IncomeKind? = null) {
        require(amount > 0) { "amount must be positive" }
        val existing = dao.getIncomeById(incomeId) ?: return
        dao.updateIncome(existing.copy(amount = amount, note = note.trim(), kind = kind?.name ?: existing.kind))
        if (kind != null && kind.name != existing.kind) learnIncomeKind(existing.payer, kind)
    }

    /**
     * Moves a received amount between extra money, الانتدابات and salary. The choice is remembered
     * for the same payer, so their next transfer is classified the same way.
     */
    suspend fun setIncomeKind(incomeId: Long, kind: IncomeKind) {
        val existing = dao.getIncomeById(incomeId) ?: return
        if (existing.kind == kind.name) return
        dao.updateIncome(existing.copy(kind = kind.name))
        learnIncomeKind(existing.payer, kind)
    }

    private suspend fun learnIncomeKind(payer: String, kind: IncomeKind) {
        if (BankMessageParser.isGenericMerchant(payer)) return
        val key = BankMessageParser.merchantKey(payer)
        if (key.isBlank()) return
        dao.upsertMerchantRule(
            MerchantCategoryRuleEntity(
                merchantKey = INCOME_RULE_PREFIX + key,
                category = kind.name,
                displayName = payer.trim()
            )
        )
    }

    private suspend fun learnedIncomeKind(payer: String): IncomeKind? {
        if (BankMessageParser.isGenericMerchant(payer)) return null
        val key = BankMessageParser.merchantKey(payer)
        if (key.isBlank()) return null
        return dao.getAllMerchantRulesOnce()
            .firstOrNull { it.merchantKey == INCOME_RULE_PREFIX + key }
            ?.let { IncomeKind.fromName(it.category) }
    }

    suspend fun deleteIncome(incomeId: Long) {
        dao.deleteIncomeById(incomeId)
    }

    /** Received money that adds to the cycle's balance (salary credits are excluded). */
    suspend fun totalIncomeForCycle(cycleKey: String): Double =
        dao.getIncomesForCycleOnce(cycleKey)
            .filter { IncomeKind.fromName(it.kind).addsToBalance }
            .sumOf { it.amount }

    /** Reads the total, store, date and category from a receipt's recognised text. */
    suspend fun scanReceiptText(text: String): ReceiptScan = ReceiptParser.parse(text, learnedRules())

    fun receiptKey(text: String): String = BankMessageParser.notificationSignature(SOURCE_RECEIPT, text)

    /** The expense already saved from this exact receipt, if the same photo is scanned again. */
    suspend fun findSavedReceipt(text: String): ExpenseEntity? = dao.getExpenseByKey(receiptKey(text))

    /**
     * An expense that is probably the same purchase as a receipt: same amount, within three hours
     * of the printed time, or on the same day when the receipt shows no time.
     */
    suspend fun findMatchingExpense(amount: Double, timestampMillis: Long, hasTime: Boolean): ExpenseEntity? {
        val (from, to) = if (hasTime) {
            (timestampMillis - RECEIPT_MATCH_WINDOW_MILLIS) to (timestampMillis + RECEIPT_MATCH_WINDOW_MILLIS)
        } else {
            val day = java.util.Calendar.getInstance().apply {
                timeInMillis = timestampMillis
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            day to (day + 86_400_000L - 1)
        }
        return dao.getExpensesBetween(from, to).firstOrNull { kotlin.math.abs(it.amount - amount) < 0.01 }
    }

    /** Saves a reviewed receipt as an expense; the receipt text is kept as the original message. */
    suspend fun addReceiptExpense(
        amount: Double,
        category: ExpenseCategory,
        merchant: String,
        note: String,
        timestampMillis: Long,
        receiptText: String
    ): Long {
        val id = addExpense(
            amount = amount,
            category = category,
            merchant = merchant,
            note = note,
            timestampMillis = timestampMillis,
            source = SOURCE_RECEIPT,
            rawMessage = receiptText.trim().ifBlank { null },
            notificationKey = receiptText.takeIf { it.isNotBlank() }?.let { receiptKey(it) }
        )
        if (category != ExpenseCategory.OTHER) learnMerchantCategory(merchant, category)
        return id
    }

    suspend fun deleteExpense(expenseId: Long) {
        dao.deleteExpenseById(expenseId)
    }

    /**
     * Records a bank notification as an expense (or a pending alert awaiting approval).
     * Declined/failed/reversed alerts, OTPs, deposits and duplicates are skipped.
     */
    suspend fun recordIncomingBankAlert(
        packageName: String,
        title: String,
        body: String,
        extraText: String = "",
        postedAtMillis: Long = System.currentTimeMillis(),
        sender: String? = null
    ): AlertIngestResult {
        // Declined / failed wording can sit in the title or sub-text, not only in the body.
        if (BankMessageParser.isDeclinedOrFailed("$title\n$body\n$extraText")) {
            return AlertIngestResult.Ignored(IgnoreReason.DECLINED)
        }
        val messageText = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n")
        val parsed = when (val analysis = BankMessageParser.analyze(messageText, learnedRules(), sender)) {
            is BankAlertAnalysis.Ignored -> return AlertIngestResult.Ignored(analysis.reason)
            is BankAlertAnalysis.Parsed -> analysis.alert
        }
        if (!parsed.isExpenseTransaction) {
            return recordIncomingCredit(parsed.amount, parsed.merchant, body, messageText, packageName, sender, postedAtMillis)
        }

        val key = BankMessageParser.notificationSignature(packageName, messageText)
        return ingestMutex.withLock {
            if (isDuplicateAlert(key, parsed.amount, parsed.merchant, body, postedAtMillis)) {
                return@withLock AlertIngestResult.Duplicate
            }
            val settings = getSettingsOnce()
            if (settings.autoSaveParsedNotifications) {
                AlertIngestResult.Recorded(
                    addExpense(
                        amount = parsed.amount,
                        category = parsed.suggestedCategory,
                        merchant = parsed.merchant,
                        note = "",
                        timestampMillis = postedAtMillis,
                        source = SOURCE_NOTIFICATION,
                        rawMessage = body.trim(),
                        notificationTitle = title.trim().ifBlank { null },
                        sourcePackage = packageName,
                        notificationKey = key
                    )
                )
            } else {
                AlertIngestResult.Queued(
                    dao.insertPendingAlert(
                        PendingAlertEntity(
                            packageName = packageName,
                            title = title.trim(),
                            rawText = body.trim(),
                            parsedAmount = parsed.amount,
                            parsedMerchant = parsed.merchant,
                            suggestedCategory = parsed.suggestedCategory.name,
                            receivedAtMillis = postedAtMillis,
                            notificationKey = key
                        )
                    )
                )
            }
        }
    }

    /**
     * Stores a genuine incoming credit apart from expenses. Salary is recognised by wording or by a
     * salary-sized amount near payday and is not added again; per-diem and other transfers raise
     * the free balance. The same message arriving twice is stored once.
     */
    private suspend fun recordIncomingCredit(
        amount: Double,
        payerName: String,
        body: String,
        messageText: String,
        packageName: String,
        sender: String?,
        postedAtMillis: Long
    ): AlertIngestResult {
        val key = BankMessageParser.notificationSignature(packageName, messageText)
        return ingestMutex.withLock {
            if (dao.countIncomesWithKeySince(key, postedAtMillis - EXACT_DUPLICATE_WINDOW_MILLIS) > 0) {
                return@withLock AlertIngestResult.Duplicate
            }
            val payer = if (BankMessageParser.isGenericMerchant(payerName)) "" else payerName.trim()
            val nearby = dao.getIncomesBetween(
                postedAtMillis - UNKNOWN_MERCHANT_DUPLICATE_WINDOW_MILLIS,
                postedAtMillis + UNKNOWN_MERCHANT_DUPLICATE_WINDOW_MILLIS
            )
            if (nearby.any { it.source == INCOME_SOURCE_SMS && kotlin.math.abs(it.amount - amount) < 0.01 && it.payer == payer }) {
                return@withLock AlertIngestResult.Duplicate
            }
            val settings = getSettingsOnce()
            val cycle = PaydayCycleEngine.cycleForTimestamp(postedAtMillis, settings.paydayDay)
            val expectedSalaries = buildList {
                add(dao.observeCycleSalaryOverride(cycle.cycleKey).first()?.salaryAmount ?: settings.monthlySalary)
                add(settings.monthlySalary)
                addAll(dao.recentSalaryAmounts())
            }
            val kind = IncomeClassifier.classify(
                text = messageText,
                amount = amount,
                timestampMillis = postedAtMillis,
                paydayDay = settings.paydayDay,
                expectedSalaries = expectedSalaries,
                learnedKind = learnedIncomeKind(payer)
            )
            val id = dao.insertIncome(
                CycleIncomeEntity(
                    amount = amount,
                    note = payer,
                    cycleKey = cycle.cycleKey,
                    timestampMillis = postedAtMillis,
                    kind = kind.name,
                    source = INCOME_SOURCE_SMS,
                    payer = payer,
                    rawMessage = body.trim(),
                    sender = sender?.trim(),
                    messageKey = key
                )
            )
            AlertIngestResult.IncomeRecorded(id, kind)
        }
    }

    /**
     * Records an incoming SMS: a completed purchase or debit becomes an expense, a genuine incoming
     * credit becomes received money (salary, per-diem or extra). Everything else is ignored.
     */
    suspend fun recordIncomingSms(
        sender: String,
        body: String,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): AlertIngestResult = recordIncomingBankAlert(
        packageName = SMS_SOURCE_PREFIX + sender.trim(),
        title = "",
        body = body,
        postedAtMillis = receivedAtMillis,
        sender = sender
    )

    private suspend fun isDuplicateAlert(
        key: String,
        amount: Double,
        merchant: String,
        body: String,
        postedAtMillis: Long
    ): Boolean {
        val exactSince = postedAtMillis - EXACT_DUPLICATE_WINDOW_MILLIS
        if (dao.countExpensesWithKeySince(key, exactSince) > 0) return true
        if (dao.countAlertsWithKeySince(key, exactSince) > 0) return true

        val nearSince = postedAtMillis - NEAR_DUPLICATE_WINDOW_MILLIS
        val merchantKey = BankMessageParser.merchantKey(merchant)
        val normalizedBody = BankMessageParser.normalizeForMatch(body).trim()
        fun sameTransaction(otherAmount: Double, otherMerchant: String, otherBody: String?, otherAt: Long): Boolean {
            if (kotlin.math.abs(otherAmount - amount) >= 0.01) return false
            if (kotlin.math.abs(otherAt - postedAtMillis) > NEAR_DUPLICATE_WINDOW_MILLIS) return false
            if (otherBody != null && BankMessageParser.normalizeForMatch(otherBody).trim() == normalizedBody) return true
            val otherKey = BankMessageParser.merchantKey(otherMerchant)
            if (merchantKey.isNotBlank() && otherKey.isNotBlank()) return otherKey == merchantKey
            // One side has no merchant name (e.g. the SMS and the bank app worded it differently):
            // only treat it as the same purchase when the two alerts arrived almost together.
            return kotlin.math.abs(otherAt - postedAtMillis) <= UNKNOWN_MERCHANT_DUPLICATE_WINDOW_MILLIS
        }
        // A receipt photo already saved for this purchase: the bank SMS is the same spend.
        if (dao.getExpensesBetween(postedAtMillis - RECEIPT_SMS_MATCH_WINDOW_MILLIS, postedAtMillis + RECEIPT_SMS_MATCH_WINDOW_MILLIS)
                .any { it.source == SOURCE_RECEIPT && kotlin.math.abs(it.amount - amount) < 0.01 }
        ) return true
        if (dao.getNotificationExpensesSince(nearSince).any {
                sameTransaction(it.amount, it.merchant, it.rawMessage, it.timestampMillis)
            }
        ) return true
        return dao.getAlertsSince(nearSince).any {
            sameTransaction(it.parsedAmount, it.parsedMerchant, it.rawText, it.receivedAtMillis)
        }
    }

    /**
     * Cleans entries saved by earlier versions: removes duplicate notification expenses and
     * notification expenses whose original message reports a declined/failed/reversed transaction.
     * Returns the number of expenses removed.
     */
    suspend fun cleanUpNotificationEntries(): Int {
        var removed = dao.deleteDuplicateNotificationExpenses()
        dao.getAllNotificationExpensesOnce().forEach { expense ->
            val text = listOfNotNull(expense.notificationTitle, expense.rawMessage).joinToString("\n")
            if (text.isNotBlank() && isNotASpend(text)) {
                dao.deleteExpenseById(expense.id)
                removed++
            }
        }
        dao.dismissDuplicatePendingAlerts()
        dao.getPendingAlertsOnce().forEach { alert ->
            if (isNotASpend("${alert.title}\n${alert.rawText}")) {
                dao.updatePendingAlertStatus(alert.id, "DECLINED")
            }
        }
        return removed
    }

    /** Declined/failed messages, ads and payment reminders captured by older versions. */
    private fun isNotASpend(text: String): Boolean =
        BankMessageParser.isDeclinedOrFailed(text) ||
            BankMessageParser.isPromotional(text) ||
            BankMessageParser.isReminder(text)

    suspend fun acceptPendingAlert(alert: PendingAlertEntity, categoryOverride: ExpenseCategory? = null) {
        val category = categoryOverride ?: ExpenseCategory.fromNameOrLabel(alert.suggestedCategory)
        addExpense(
            amount = alert.parsedAmount,
            category = category,
            merchant = alert.parsedMerchant,
            note = "",
            timestampMillis = alert.receivedAtMillis,
            source = SOURCE_NOTIFICATION,
            rawMessage = alert.rawText,
            notificationTitle = alert.title.ifBlank { null },
            sourcePackage = alert.packageName,
            notificationKey = alert.notificationKey
        )
        if (categoryOverride != null) learnMerchantCategory(alert.parsedMerchant, categoryOverride)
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
            expenses = dao.getAllExpensesOnce(),
            merchantRules = dao.getAllMerchantRulesOnce(),
            incomes = dao.getAllIncomesOnce()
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
                expenses = snapshot.expenses,
                merchantRules = snapshot.merchantRules,
                incomes = snapshot.incomes
            )
            snapshot
        }
    }
}
