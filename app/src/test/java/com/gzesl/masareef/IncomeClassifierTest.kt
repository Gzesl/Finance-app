package com.gzesl.masareef

import com.gzesl.masareef.domain.BankAlertAnalysis
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.IncomeClassifier
import com.gzesl.masareef.domain.IncomeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class IncomeClassifierTest {

    private fun at(month: Int, day: Int, year: Int = 2026): Long = Calendar.getInstance().apply {
        set(year, month, day, 9, 30, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun classify(text: String, amount: Double, ts: Long, learned: IncomeKind? = null) =
        IncomeClassifier.classify(text, amount, ts, paydayDay = 25, expectedSalaries = listOf(9000.0), learnedKind = learned)

    @Test
    fun `incoming transfers are credits, not purchases`() {
        listOf(
            "حوالة محلية واردة\nبـSAR 450\nمن: ABDULLAH SALEH\nإلى: *1234",
            "حوالة واردة بمبلغ 1,200 ر.س من وزارة الصحة",
            "إيداع راتب\nمبلغ: SAR 9,000\nحساب: *1234",
            "Incoming transfer SAR 300 from MOHAMMED ALI"
        ).forEach { msg ->
            val result = BankMessageParser.analyze(msg, sender = "AlRajhiBank")
            assertTrue(msg, result is BankAlertAnalysis.Parsed)
            assertFalse(msg, (result as BankAlertAnalysis.Parsed).alert.isExpenseTransaction)
        }
    }

    @Test
    fun `per-diem and salary wording win`() {
        assertEquals(IncomeKind.PER_DIEM, classify("حوالة واردة بدل انتداب SAR 1500", 1500.0, at(Calendar.DECEMBER, 10)))
        assertEquals(IncomeKind.SALARY, classify("إيداع راتب SAR 4000", 4000.0, at(Calendar.DECEMBER, 10)))
    }

    @Test
    fun `plain transfer without keywords is extra money unless the payer was learned`() {
        val text = "حوالة محلية واردة SAR 1500 من MINISTRY OF DEFENSE"
        assertEquals(IncomeKind.EXTRA, classify(text, 1500.0, at(Calendar.DECEMBER, 10)))
        assertEquals(IncomeKind.PER_DIEM, classify(text, 1500.0, at(Calendar.DECEMBER, 10), learned = IncomeKind.PER_DIEM))
    }

    @Test
    fun `salary-sized credit near payday is salary even a day or two early or late`() {
        val text = "حوالة واردة SAR 9,050"
        assertEquals(IncomeKind.SALARY, classify(text, 9050.0, at(Calendar.DECEMBER, 25)))
        assertEquals(IncomeKind.SALARY, classify(text, 9050.0, at(Calendar.DECEMBER, 23)))
        assertEquals(IncomeKind.SALARY, classify(text, 9050.0, at(Calendar.DECEMBER, 27)))
        // Far from payday, or a different amount, it is ordinary extra money.
        assertEquals(IncomeKind.EXTRA, classify(text, 9050.0, at(Calendar.DECEMBER, 12)))
        assertEquals(IncomeKind.EXTRA, classify("حوالة واردة SAR 500", 500.0, at(Calendar.DECEMBER, 25)))
    }

    @Test
    fun `payday window crosses month and year ends`() {
        // Payday on the 25th: the 24th of January and the 27th of December are both near a payday.
        assertTrue(IncomeClassifier.isNearPayday(at(Calendar.JANUARY, 24, 2027), 25))
        assertTrue(IncomeClassifier.isNearPayday(at(Calendar.DECEMBER, 27), 25))
        assertFalse(IncomeClassifier.isNearPayday(at(Calendar.DECEMBER, 18), 25))
        // Payday on the 1st: the 30th of the previous month is two days early.
        assertTrue(IncomeClassifier.isNearPayday(at(Calendar.NOVEMBER, 30), 1))
    }
}
