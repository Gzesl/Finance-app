package com.gzesl.masareef

import com.gzesl.masareef.data.model.BudgetSettingsEntity
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.FixedObligationEntity
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.network.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MizanEngineUnitTest {

    @Test
    fun `cycle on Dec 6 runs from Nov 25 to Dec 24`() {
        val dec6 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val cycle = PaydayCycleEngine.cycleForTimestamp(dec6, paydayDay = 25)
        assertEquals("2026-11-25", cycle.cycleKey)
        assertEquals(30, cycle.totalDays)
        assertEquals(12, cycle.elapsedDays)
        assertEquals(19, cycle.remainingDays)
    }

    @Test
    fun `cycle on Dec 25 starts new Dec 25 to Jan 24 cycle`() {
        val dec25 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val cycle = PaydayCycleEngine.cycleForTimestamp(dec25, paydayDay = 25)
        assertEquals("2026-12-25", cycle.cycleKey)
        assertEquals(31, cycle.totalDays)
        assertEquals(1, cycle.elapsedDays)
        assertEquals(31, cycle.remainingDays)
    }

    @Test
    fun `safe daily spend subtracts fixed obligations, debt installments, and expenses`() {
        val dec6 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val cycle = PaydayCycleEngine.cycleForTimestamp(dec6, paydayDay = 25)

        val obligations = listOf(
            FixedObligationEntity(id = 1, name = "تحويل للطفيه", defaultAmount = 1800.0),
            FixedObligationEntity(id = 2, name = "دواء فوندايو", defaultAmount = 815.0),
            FixedObligationEntity(id = 3, name = "فواتير سداد", defaultAmount = 301.0),
            FixedObligationEntity(id = 4, name = "تحويل لمجدي", defaultAmount = 200.0)
        )
        val debts = listOf(
            DebtEntity(
                id = 1,
                name = "البطاقة الائتمانية",
                initialBalance = 2700.0,
                remainingBalance = 2700.0,
                monthlyInstallment = 500.0
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                id = 1,
                amount = 270.0,
                category = ExpenseCategory.GROCERIES.name,
                cycleKey = cycle.cycleKey,
                timestampMillis = dec6
            )
        )

        val summary = PaydayCycleEngine.calculateBudgetSummary(
            cycle = cycle,
            salary = 6886.0,
            obligations = obligations,
            statuses = emptyList(),
            debts = debts,
            expensesInCycle = expenses,
            nowMillis = dec6
        )

        // 6886 - 3116 - 500 = 3270 spendable; 3270 - 270 = 3000 remaining; 3000 / 19 days
        assertEquals(3116.0, summary.totalFixedObligations, 0.01)
        assertEquals(500.0, summary.totalActiveDebtInstallments, 0.01)
        assertEquals(3000.0, summary.remainingSpendableBalance, 0.01)
        assertEquals(3000.0 / 19.0, summary.safeDailySpend, 0.01)
    }

    @Test
    fun `bank message parser extracts Al Rajhi Arabic purchase and ignores OTP`() {
        val sms = "شراء بمبلغ 64.50 ر.س من أسواق التميمي عبر بطاقة *4821"
        val parsed = BankMessageParser.parse(sms)
        assertNotNull(parsed)
        assertEquals(64.50, parsed!!.amount, 0.001)
        assertEquals(ExpenseCategory.GROCERIES, parsed.suggestedCategory)
        assertTrue(parsed.isExpenseTransaction)

        val otp = "رمز التحقق OTP لتأكيد العملية هو 4829 بمبلغ 100 ر.س"
        assertNull(BankMessageParser.parse(otp))
    }

    @Test
    fun `version comparator detects newer semantic versions`() {
        assertTrue(GitHubUpdateChecker.isRemoteNewer("v1.2.0", "1.0.0"))
        assertTrue(GitHubUpdateChecker.isRemoteNewer("1.0.2", "1.0.1"))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("1.0.0", "1.0.0"))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("1.0.0", "1.1.0"))
    }

    @Test
    fun `version comparator orders CI build numbers numerically`() {
        assertTrue(GitHubUpdateChecker.isRemoteNewer("v1.0.12", "1.0.9"))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("v1.0.9", "1.0.12"))
    }

    @Test
    fun `default settings use Al Rajhi salary 6886 paid on the 25th`() {
        val defaults = BudgetSettingsEntity()
        assertEquals(6886.0, defaults.monthlySalary, 0.0)
        assertEquals(25, defaults.paydayDay)
        assertEquals("الراجحي", defaults.bankName)
    }
}
