package com.gzesl.masareef

import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.domain.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReceiptParserTest {

    private val now = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 15, 18, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun parse(text: String) = ReceiptParser.parse(text, nowMillis = now)

    @Test
    fun `restaurant receipt with subtotal, VAT and card lines`() {
        val r = parse(
            """
            ALBAIK
            Simplified Tax Invoice
            VAT No: 300012345600003
            Date: 14/12/2026   Time: 21:40
            Big Baik Meal     2    46.00
            Garlic Sauce      1     2.00
            Subtotal                41.74
            VAT 15%                  6.26
            TOTAL                   48.00
            Mada ****1234           48.00
            Cash                    50.00
            Change                   2.00
            """.trimIndent()
        )
        assertEquals(48.0, r.amount!!, 0.001)
        assertTrue(r.amountFromTotalLine)
        assertEquals("Albaik", r.merchant)
        assertEquals(ExpenseCategory.DINING_COFFEE, r.category)
        assertTrue(r.hasTime)
        val cal = Calendar.getInstance().apply { timeInMillis = r.timestampMillis!! }
        assertEquals(14, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(21, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(40, cal.get(Calendar.MINUTE))
    }

    @Test
    fun `total including VAT wins over total excluding VAT`() {
        val r = parse(
            """
            PANDA
            Total excl. VAT   86.96
            VAT 15%           13.04
            Total incl. VAT  100.00
            """.trimIndent()
        )
        assertEquals(100.0, r.amount!!, 0.001)
        assertEquals(ExpenseCategory.GROCERIES, r.category)
    }

    @Test
    fun `value printed on the line under its label and Arabic digits`() {
        val r = parse("فاتورة ضريبية مبسطة\nمحطة الدريس\nالإجمالي\n٧٥٫٥٠\n2026-12-10 08:15 PM\nUnleaded 91  32.1 L")
        assertEquals(75.5, r.amount!!, 0.001)
        assertEquals(ExpenseCategory.FUEL_CAR, r.category)
        val cal = Calendar.getInstance().apply { timeInMillis = r.timestampMillis!! }
        assertEquals(20, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `without a total label the largest price is a guess`() {
        val r = parse("Corner Shop\nWater 2.50\nBread 4.00\nMilk 7.25")
        assertEquals(7.25, r.amount!!, 0.001)
        assertFalse(r.amountFromTotalLine)
        assertEquals(ExpenseCategory.OTHER, r.category)
        assertNull(r.timestampMillis)
    }

    @Test
    fun `future or very old dates are ignored and text without prices has no amount`() {
        assertNull(parse("Shop\n01/01/2030\nTotal 10.00").timestampMillis)
        assertNull(parse("Shop\n01/01/2020\nTotal 10.00").timestampMillis)
        assertNull(parse("Thank you for visiting").amount)
    }
}
