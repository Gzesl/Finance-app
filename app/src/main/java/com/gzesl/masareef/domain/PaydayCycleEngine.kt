package com.gzesl.masareef.domain

import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.data.model.ObligationCycleStatusEntity
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

data class PaydayCycleInfo(
    val cycleKey: String,
    val startMillis: Long,
    val endMillis: Long,
    val nextPaydayMillis: Long,
    val totalDays: Int,
    val elapsedDays: Int,
    val remainingDays: Int,
    val dateRangeArabic: String,
    val nextPaydayArabic: String
)

data class BudgetSummary(
    val cycle: PaydayCycleInfo,
    val salary: Double,
    /** Money received this cycle on top of the salary ("جاتني فلوس"). */
    val extraIncomeInCycle: Double = 0.0,
    val totalFixedObligations: Double,
    val paidFixedObligations: Double,
    val unpaidFixedObligations: Double,
    val totalActiveDebtInstallments: Double,
    val spendablePool: Double,
    /** Everything actually spent this cycle, fuel included. */
    val totalExpensesInCycle: Double,
    /** Spending that reduced the free balance (fuel paid from a reserved envelope is excluded). */
    val expensesChargedToBalance: Double,
    /** Today's spending counted against the safe daily limit. */
    val todayExpenses: Double,
    /** Today's fuel purchases paid from the reserved fuel envelope (not in [todayExpenses]). */
    val todayFuelFromReserve: Double,
    val remainingSpendableBalance: Double,
    val safeDailySpend: Double,
    val todayRemainingSafe: Double,
    val isOverspendingToday: Boolean,
    val isCycleDeficit: Boolean,
    val fuel: FuelBudgetStatus
)

data class DebtProjection(
    val paidAmount: Double,
    val paidRatio: Float,
    val monthsRemaining: Int,
    val projectedPayoffLabel: String
)

object PaydayCycleEngine {

    private val arabicMonths = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun cycleForTimestamp(
        nowMillis: Long = System.currentTimeMillis(),
        paydayDay: Int = 25
    ): PaydayCycleInfo {
        val safePayday = paydayDay.coerceIn(1, 28)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val startCal = (cal.clone() as Calendar).apply {
            if (currentDay < safePayday) {
                add(Calendar.MONTH, -1)
            }
            set(Calendar.DAY_OF_MONTH, safePayday.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        }

        val nextPaydayCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, safePayday.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        }

        val endCal = (nextPaydayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val startDayFloor = startCal.timeInMillis
        val todayFloor = cal.timeInMillis
        val nextPaydayFloor = nextPaydayCal.timeInMillis

        val millisPerDay = 86_400_000L
        val totalDays = (((nextPaydayFloor - startDayFloor) + 43_200_000L) / millisPerDay)
            .toInt()
            .coerceAtLeast(1)
        val elapsedDays = ((((todayFloor - startDayFloor) + 43_200_000L) / millisPerDay).toInt() + 1)
            .coerceIn(1, totalDays)
        val remainingDays = (((nextPaydayFloor - todayFloor) + 43_200_000L) / millisPerDay)
            .toInt()
            .coerceAtLeast(1)

        val startYear = startCal.get(Calendar.YEAR)
        val startMonth = startCal.get(Calendar.MONTH) + 1
        val startDay = startCal.get(Calendar.DAY_OF_MONTH)
        val cycleKey = String.format(Locale.US, "%04d-%02d-%02d", startYear, startMonth, startDay)

        val endDay = endCal.get(Calendar.DAY_OF_MONTH)
        val endMonthName = arabicMonths[endCal.get(Calendar.MONTH)]
        val startMonthName = arabicMonths[startCal.get(Calendar.MONTH)]
        val nextMonthName = arabicMonths[nextPaydayCal.get(Calendar.MONTH)]
        val nextDay = nextPaydayCal.get(Calendar.DAY_OF_MONTH)

        val dateRangeArabic = "$startDay $startMonthName – $endDay $endMonthName"
        val nextPaydayArabic = "$nextDay $nextMonthName"

        return PaydayCycleInfo(
            cycleKey = cycleKey,
            startMillis = startCal.timeInMillis,
            endMillis = endCal.timeInMillis,
            nextPaydayMillis = nextPaydayCal.timeInMillis,
            totalDays = totalDays,
            elapsedDays = elapsedDays,
            remainingDays = remainingDays,
            dateRangeArabic = dateRangeArabic,
            nextPaydayArabic = nextPaydayArabic
        )
    }

    fun calculateBudgetSummary(
        cycle: PaydayCycleInfo,
        salary: Double,
        obligations: List<FixedObligationEntity>,
        statuses: List<ObligationCycleStatusEntity>,
        debts: List<DebtEntity>,
        expensesInCycle: List<ExpenseEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        fuelMonthlyBudget: Double = 0.0,
        fuelBudgetMode: FuelBudgetMode = FuelBudgetMode.TRACK,
        extraIncome: Double = 0.0
    ): BudgetSummary {
        val statusMap = statuses.associateBy { it.obligationId }

        var totalFixed = 0.0
        var paidFixed = 0.0
        var unpaidFixed = 0.0

        obligations.filter { it.isActive }.forEach { obligation ->
            val st = statusMap[obligation.id]
            val amount = st?.amount ?: obligation.defaultAmount
            totalFixed += amount
            if (st?.isPaid == true) {
                paidFixed += amount
            } else {
                unpaidFixed += amount
            }
        }

        val activeDebtInstallments = debts
            .filter { it.isActive && it.remainingBalance > 0.01 }
            .sumOf { minOf(it.monthlyInstallment, it.remainingBalance) }

        val fuelBudget = fuelMonthlyBudget.coerceAtLeast(0.0)
        val reserveFuel = fuelBudgetMode == FuelBudgetMode.RESERVE && fuelBudget > 0.0
        val fuelReserved = if (reserveFuel) fuelBudget else 0.0

        val todayBounds = dayBoundsMillis(nowMillis)
        val (fuelExpenses, otherExpenses) = expensesInCycle.partition { isFuelExpense(it) }
        val fuelSpent = fuelExpenses.sumOf { it.amount }
        val totalExpenses = expensesInCycle.sumOf { it.amount }

        // In RESERVE mode fuel is paid from the envelope; only the part above it touches the free balance.
        val fuelCharged = if (reserveFuel) (fuelSpent - fuelBudget).coerceAtLeast(0.0) else fuelSpent
        val chargedExpenses = otherExpenses.sumOf { it.amount } + fuelCharged

        fun isToday(e: ExpenseEntity) = e.timestampMillis in todayBounds.first..todayBounds.second
        val todayOther = otherExpenses.filter(::isToday).sumOf { it.amount }
        val todayFuel = fuelExpenses.filter(::isToday).sumOf { it.amount }
        val todayFuelCharged = if (reserveFuel) {
            val fuelBeforeToday = fuelExpenses.filter { it.timestampMillis < todayBounds.first }.sumOf { it.amount }
            val overBefore = (fuelBeforeToday - fuelBudget).coerceAtLeast(0.0)
            val overAfter = (fuelBeforeToday + todayFuel - fuelBudget).coerceAtLeast(0.0)
            overAfter - overBefore
        } else {
            todayFuel
        }
        val todayExpenses = todayOther + todayFuelCharged

        // Funds received during the cycle add to the free balance only; expenses stay untouched.
        val addedFunds = extraIncome.coerceAtLeast(0.0)
        val spendablePool = salary + addedFunds - totalFixed - activeDebtInstallments - fuelReserved
        val remainingSpendable = spendablePool - chargedExpenses
        val safeDaily = (remainingSpendable / cycle.remainingDays.coerceAtLeast(1)).coerceAtLeast(0.0)
        val todayRemaining = safeDaily - todayExpenses

        return BudgetSummary(
            cycle = cycle,
            salary = salary,
            extraIncomeInCycle = addedFunds,
            totalFixedObligations = totalFixed,
            paidFixedObligations = paidFixed,
            unpaidFixedObligations = unpaidFixed,
            totalActiveDebtInstallments = activeDebtInstallments,
            spendablePool = spendablePool,
            totalExpensesInCycle = totalExpenses,
            expensesChargedToBalance = chargedExpenses,
            todayExpenses = todayExpenses,
            todayFuelFromReserve = todayFuel - todayFuelCharged,
            remainingSpendableBalance = remainingSpendable,
            safeDailySpend = safeDaily,
            todayRemainingSafe = todayRemaining,
            isOverspendingToday = todayExpenses > 0 && todayRemaining < -0.01,
            isCycleDeficit = remainingSpendable < -0.01,
            fuel = FuelBudgetStatus(
                monthlyBudget = fuelBudget,
                mode = fuelBudgetMode,
                spent = fuelSpent,
                purchaseCount = fuelExpenses.size,
                reservedFromSalary = fuelReserved,
                chargedToBalance = fuelCharged
            )
        )
    }

    fun isFuelExpense(expense: ExpenseEntity): Boolean =
        ExpenseCategory.fromNameOrLabel(expense.category) == ExpenseCategory.FUEL_CAR

    fun projectDebt(
        debt: DebtEntity,
        nowMillis: Long = System.currentTimeMillis(),
        paydayDay: Int = 25
    ): DebtProjection {
        val initial = debt.initialBalance.coerceAtLeast(debt.remainingBalance).coerceAtLeast(1.0)
        val remaining = debt.remainingBalance.coerceAtLeast(0.0)
        val paid = (initial - remaining).coerceAtLeast(0.0)
        val ratio = (paid / initial).toFloat().coerceIn(0f, 1f)

        if (remaining <= 0.01) {
            return DebtProjection(
                paidAmount = paid,
                paidRatio = 1f,
                monthsRemaining = 0,
                projectedPayoffLabel = "مسدد بالكامل"
            )
        }

        val installment = debt.monthlyInstallment.coerceAtLeast(1.0)
        val months = ceil(remaining / installment).toInt().coerceAtLeast(1)

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            val currentDay = get(Calendar.DAY_OF_MONTH)
            if (currentDay >= paydayDay.coerceIn(1, 28)) {
                add(Calendar.MONTH, months)
            } else {
                add(Calendar.MONTH, (months - 1).coerceAtLeast(0))
            }
        }
        val label = "${paydayDay.coerceIn(1, 28)} ${arabicMonths[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"

        return DebtProjection(
            paidAmount = paid,
            paidRatio = ratio,
            monthsRemaining = months,
            projectedPayoffLabel = label
        )
    }

    fun dayBoundsMillis(timestampMillis: Long): Pair<Long, Long> {
        val start = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return start.timeInMillis to end.timeInMillis
    }

    fun formatSar(amount: Double, includeCurrency: Boolean = true): String {
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            maximumFractionDigits = 2
        }
        val formatted = nf.format(amount)
        return if (includeCurrency) "$formatted ر.س" else formatted
    }
}
