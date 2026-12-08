package com.gzesl.masareef

import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.domain.BankAlertAnalysis
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.IgnoreReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankMessageParserTest {

    private fun ignoredReason(text: String): IgnoreReason? =
        (BankMessageParser.analyze(text) as? BankAlertAnalysis.Ignored)?.reason

    @Test
    fun `declined and failed Arabic alerts are ignored`() {
        listOf(
            "عملية شراء مرفوضة بمبلغ 50.00 ر.س لدى بنده",
            "تم رفض عملية الشراء بمبلغ 120 ريال لدى نون",
            "فشلت عملية الدفع بمبلغ 75 ر.س",
            "عملية غير ناجحة: شراء بمبلغ 30 ر.س",
            "عملية ملغاة بمبلغ 99 ر.س لدى جرير",
            "تم استرجاع مبلغ 45 ر.س إلى بطاقتك من امازون",
            "رصيد غير كافٍ لإتمام عملية شراء بمبلغ 200 ر.س"
        ).forEach { msg ->
            assertEquals(msg, IgnoreReason.DECLINED, ignoredReason(msg))
            assertNull(msg, BankMessageParser.parse(msg))
        }
    }

    @Test
    fun `declined and reversed English alerts are ignored`() {
        listOf(
            "Transaction declined: SAR 120.00 at NOON",
            "Purchase rejected - insufficient funds. Amount SAR 55.00",
            "Payment failed for SAR 12.00 at Starbucks",
            "Reversal of SAR 40.00 at JARIR",
            "Refunded SAR 18.50 from Amazon"
        ).forEach { msg -> assertEquals(msg, IgnoreReason.DECLINED, ignoredReason(msg)) }
    }

    @Test
    fun `security footer wording does not mark a real purchase as declined`() {
        val msg = "شراء بمبلغ 25.00 ر.س لدى Starbucks. إذا لم تقم بهذه العملية يرجى الاتصال بنا لرفضها"
        val parsed = BankMessageParser.parse(msg)
        assertNotNull(parsed)
        assertEquals(25.0, parsed!!.amount, 0.001)
        assertEquals(ExpenseCategory.DINING_COFFEE, parsed.suggestedCategory)
    }

    @Test
    fun `otp messages are ignored`() {
        assertEquals(IgnoreReason.OTP, ignoredReason("رمز التحقق OTP لتأكيد العملية هو 4829 بمبلغ 100 ر.س"))
    }

    @Test
    fun `labelled multi-line SMS yields clean merchant, amount and category`() {
        val msg = "شراء عبر نقاط البيع\nبطاقة: مدى *1234\nمن: TAMIMI MARKETS 102\nمبلغ: SAR 64.50\nفي: 2026-12-07 10:22"
        val parsed = BankMessageParser.parse(msg)!!
        assertEquals(64.50, parsed.amount, 0.001)
        assertEquals("Tamimi Markets", parsed.merchant)
        assertEquals(ExpenseCategory.GROCERIES, parsed.suggestedCategory)
    }

    @Test
    fun `balance figures are not mistaken for the amount`() {
        assertEquals(45.0, BankMessageParser.parse("شراء 45.00 ر.س من بنده الرصيد 1,250.00 ر.س")!!.amount, 0.001)
        assertEquals(30.0, BankMessageParser.parse("الرصيد: 900.00 ر.س\nمبلغ: 30 ر.س لدى كودو")!!.amount, 0.001)
    }

    @Test
    fun `merchant cleaning strips order numbers, cities and card details`() {
        assertEquals("Hungerstation", BankMessageParser.cleanMerchant("HUNGERSTATION*ORDER 8812 RIYADH SA"))
        assertEquals("Starbucks", BankMessageParser.cleanMerchant("STARBUCKS-JEDDAH"))
        assertEquals("أسواق التميمي", BankMessageParser.cleanMerchant("أسواق التميمي عبر بطاقة *4821"))
    }

    @Test
    fun `known merchants are categorized instead of falling back to other`() {
        val cases = mapOf(
            "شراء بمبلغ 64.50 ر.س من أسواق التميمي عبر بطاقة *4821" to ExpenseCategory.GROCERIES,
            "عملية شراء: 22.00 SAR لدى STARBUCKS البطاقة: 1094" to ExpenseCategory.DINING_COFFEE,
            "خصم مبلغ 115.00 ريال من صيدلية النهدي مدى" to ExpenseCategory.PHARMACY,
            "شراء بمبلغ 150 ر.س لدى محطة الدريس" to ExpenseCategory.FUEL_CAR,
            "شراء بمبلغ 89 ر.س لدى HUNGERSTATION*ORDER 991" to ExpenseCategory.DINING_COFFEE,
            "شراء Apple Pay بمبلغ 12 ر.س لدى Kudu" to ExpenseCategory.DINING_COFFEE,
            "سداد فاتورة كهرباء بمبلغ 310 ر.س" to ExpenseCategory.OBLIGATIONS,
            "شراء انترنت بمبلغ 220 ر.س لدى AMAZON.SA" to ExpenseCategory.SHOPPING
        )
        cases.forEach { (msg, expected) ->
            assertEquals(msg, expected, BankMessageParser.parse(msg)!!.suggestedCategory)
        }
    }

    @Test
    fun `payment brand names do not drive the category`() {
        val parsed = BankMessageParser.parse("STC Pay: دفعت 20 ر.س لدى محل الورد")!!
        assertNotEquals(ExpenseCategory.OBLIGATIONS, parsed.suggestedCategory)
    }

    @Test
    fun `learned merchant rules override keywords`() {
        val rules = mapOf(BankMessageParser.merchantKey("Abu Fahad Kitchen") to ExpenseCategory.DINING_COFFEE)
        val parsed = BankMessageParser.parse("شراء بمبلغ 40 ر.س لدى ABU FAHAD KITCHEN 12", rules)!!
        assertEquals("Abu Fahad Kitchen", parsed.merchant)
        assertEquals(ExpenseCategory.DINING_COFFEE, parsed.suggestedCategory)

        val override = mapOf(BankMessageParser.merchantKey("Starbucks") to ExpenseCategory.OTHER)
        assertEquals(ExpenseCategory.OTHER, BankMessageParser.suggestCategory("شراء", "STARBUCKS", override))
    }

    @Test
    fun `generic merchants produce no learning key`() {
        assertTrue(BankMessageParser.isGenericMerchant(BankMessageParser.GENERIC_PURCHASE))
        assertEquals("", BankMessageParser.merchantKey(BankMessageParser.GENERIC_PURCHASE))
    }

    @Test
    fun `deposits are parsed but not treated as expenses`() {
        val parsed = BankMessageParser.parse("تم إيداع راتب بمبلغ 6000 ريال في حسابك")!!
        assertFalse(parsed.isExpenseTransaction)
    }

    @Test
    fun `notification signature is stable and depends on the source app`() {
        val a = BankMessageParser.notificationSignature("com.bank", "شراء بمبلغ 10 ر.س")
        val b = BankMessageParser.notificationSignature("com.bank", "  شراء   بمبلغ ١٠ ر.س ")
        val c = BankMessageParser.notificationSignature("com.sms", "شراء بمبلغ 10 ر.س")
        assertEquals(a, b)
        assertNotEquals(a, c)
    }
}
