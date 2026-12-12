package com.gzesl.masareef

import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.domain.PaydayCycleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class FuelBudgetTest {

    private fun at(day: Int, hour: Int = 10): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, day, hour, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val now = at(6)
    private val cycle = PaydayCycleEngine.cycleForTimestamp(now, paydayDay = 25) // 19 days left

    private fun expense(amount: Double, category: ExpenseCategory, ts: Long, id: Long) = ExpenseEntity(
        id = id,
        amount = amount,
        category = category.name,
        cycleKey = cycle.cycleKey,
        timestampMillis = ts
    )

    private fun summarize(
        expenses: List<ExpenseEntity>,
        budget: Double,
        mode: FuelBudgetMode,
        extraIncome: Double = 0.0
    ) =
        PaydayCycleEngine.calculateBudgetSummary(
            cycle = cycle,
            salary = 2000.0,
            obligations = emptyList(),
            statuses = emptyList(),
            debts = emptyList(),
            expensesInCycle = expenses,
            nowMillis = now,
            fuelMonthlyBudget = budget,
            fuelBudgetMode = mode,
            extraIncome = extraIncome
        )

    @Test
    fun `track mode counts fuel once against the balance and reports the remaining allowance`() {
        val expenses = listOf(
            expense(60.0, ExpenseCategory.FUEL_CAR, at(2), 1),
            expense(100.0, ExpenseCategory.GROCERIES, at(3), 2)
        )
        val s = summarize(expenses, 100.0, FuelBudgetMode.TRACK)

        assertEquals(2000.0, s.spendablePool, 0.01)
        assertEquals(2000.0 - 160.0, s.remainingSpendableBalance, 0.01)
        assertEquals(60.0, s.fuel.spent, 0.01)
        assertEquals(40.0, s.fuel.remaining, 0.01)
        assertEquals(0.0, s.fuel.reservedFromSalary, 0.01)
        assertFalse(s.fuel.isOverBudget)
    }

    @Test
    fun `reserve mode sets the allowance aside and does not deduct fuel purchases again`() {
        val expenses = listOf(
            expense(60.0, ExpenseCategory.FUEL_CAR, at(2), 1),
            expense(100.0, ExpenseCategory.GROCERIES, at(3), 2)
        )
        val s = summarize(expenses, 100.0, FuelBudgetMode.RESERVE)

        // 2000 - 100 reserved = 1900; fuel 60 comes from the envelope, groceries 100 from the balance.
        assertEquals(1900.0, s.spendablePool, 0.01)
        assertEquals(1800.0, s.remainingSpendableBalance, 0.01)
        assertEquals(100.0, s.expensesChargedToBalance, 0.01)
        assertEquals(160.0, s.totalExpensesInCycle, 0.01)
        assertEquals(40.0, s.fuel.remaining, 0.01)
        assertEquals(1800.0 / 19.0, s.safeDailySpend, 0.01)
    }

    @Test
    fun `reserve mode charges only the overspend to the balance`() {
        val expenses = listOf(
            expense(80.0, ExpenseCategory.FUEL_CAR, at(1), 1),
            expense(50.0, ExpenseCategory.FUEL_CAR, at(6, 9), 2) // today: 30 over the allowance
        )
        val s = summarize(expenses, 100.0, FuelBudgetMode.RESERVE)

        assertTrue(s.fuel.isOverBudget)
        assertEquals(30.0, s.fuel.overspent, 0.01)
        assertEquals(30.0, s.fuel.chargedToBalance, 0.01)
        assertEquals(1900.0 - 30.0, s.remainingSpendableBalance, 0.01)
        assertEquals(30.0, s.todayExpenses, 0.01)
        assertEquals(20.0, s.todayFuelFromReserve, 0.01)
    }

    @Test
    fun `whichever mode, the total left to spend is the same`() {
        val expenses = listOf(
            expense(70.0, ExpenseCategory.FUEL_CAR, at(2), 1),
            expense(40.0, ExpenseCategory.FUEL_CAR, at(4), 2),
            expense(300.0, ExpenseCategory.DINING_COFFEE, at(5), 3)
        )
        val track = summarize(expenses, 100.0, FuelBudgetMode.TRACK)
        val reserve = summarize(expenses, 100.0, FuelBudgetMode.RESERVE)

        assertEquals(
            track.remainingSpendableBalance,
            reserve.remainingSpendableBalance + reserve.fuel.remaining,
            0.01
        )
    }

    @Test
    fun `no allowance means fuel is an ordinary expense`() {
        val expenses = listOf(expense(60.0, ExpenseCategory.FUEL_CAR, at(2), 1))
        val s = summarize(expenses, 0.0, FuelBudgetMode.RESERVE)

        assertFalse(s.fuel.isEnabled)
        assertEquals(2000.0, s.spendablePool, 0.01)
        assertEquals(1940.0, s.remainingSpendableBalance, 0.01)
    }

    @Test
    fun `unknown stored mode falls back to tracking`() {
        assertEquals(FuelBudgetMode.TRACK, FuelBudgetMode.fromName("SOMETHING"))
        assertEquals(FuelBudgetMode.RESERVE, FuelBudgetMode.fromName("RESERVE"))
    }

    @Test
    fun `added funds raise the free balance and daily limits without touching spending totals`() {
        val expenses = listOf(
            expense(60.0, ExpenseCategory.FUEL_CAR, at(2), 1),
            expense(100.0, ExpenseCategory.GROCERIES, at(6), 2)
        )
        val before = summarize(expenses, 100.0, FuelBudgetMode.RESERVE)
        val after = summarize(expenses, 100.0, FuelBudgetMode.RESERVE, extraIncome = 190.0)

        assertEquals(190.0, after.extraIncomeInCycle, 0.01)
        assertEquals(before.remainingSpendableBalance + 190.0, after.remainingSpendableBalance, 0.01)
        assertEquals(before.safeDailySpend + 190.0 / cycle.remainingDays, after.safeDailySpend, 0.01)
        assertEquals(before.todayRemainingSafe + 190.0 / cycle.remainingDays, after.todayRemainingSafe, 0.01)
        // Spending figures are exactly the same.
        assertEquals(before.totalExpensesInCycle, after.totalExpensesInCycle, 0.001)
        assertEquals(before.expensesChargedToBalance, after.expensesChargedToBalance, 0.001)
        assertEquals(before.todayExpenses, after.todayExpenses, 0.001)
        assertEquals(before.fuel.spent, after.fuel.spent, 0.001)
        assertEquals(before.fuel.remaining, after.fuel.remaining, 0.001)
        // A negative value can never shrink the balance.
        assertEquals(0.0, summarize(expenses, 100.0, FuelBudgetMode.RESERVE, extraIncome = -50.0).extraIncomeInCycle, 0.001)
    }
}
