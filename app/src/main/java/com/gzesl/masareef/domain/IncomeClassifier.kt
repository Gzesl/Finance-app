package com.gzesl.masareef.domain

import java.util.Calendar
import kotlin.math.abs

/** What a received amount is, which decides whether it adds to the cycle's free balance. */
enum class IncomeKind(val arabicLabel: String, val addsToBalance: Boolean) {
    /** Any other money received (transfer, gift, loan, reimbursement…). */
    EXTRA("دخل إضافي", true),
    /** Per-diem / assignment allowance ("فلوس الانتدابات"). */
    PER_DIEM("الانتدابات", true),
    /** The monthly salary. Already the base of the cycle, so never added a second time. */
    SALARY("راتب", false);

    companion object {
        fun fromName(name: String?): IncomeKind = entries.firstOrNull { it.name == name } ?: EXTRA
    }
}

/**
 * Decides whether an incoming credit SMS is the salary, a per-diem payout or other money.
 * Per-diem payouts usually arrive as plain transfers, so beyond keywords it relies on the
 * user's earlier choice for the same payer.
 */
object IncomeClassifier {

    private val salaryKeywords = listOf("راتب", "رواتب", "مسير الرواتب", "salary", "payroll")
    private val perDiemKeywords = listOf("انتداب", "انتدابات", "بدل انتداب", "per diem", "perdiem")

    /** How far (in days) from payday a salary-sized credit is still treated as salary. */
    const val PAYDAY_TOLERANCE_DAYS = 3

    /** Relative difference allowed between a credit and the expected salary amount. */
    const val SALARY_AMOUNT_TOLERANCE = 0.15

    fun hasPerDiemKeyword(text: String): Boolean {
        val match = BankMessageParser.normalizeForMatch(text)
        return perDiemKeywords.any { match.contains(it) }
    }

    fun hasSalaryKeyword(text: String): Boolean {
        val match = BankMessageParser.normalizeForMatch(text)
        return salaryKeywords.any { match.contains(it) }
    }

    /** True when [timestampMillis] is within [toleranceDays] of a payday, either side of it. */
    fun isNearPayday(timestampMillis: Long, paydayDay: Int, toleranceDays: Int = PAYDAY_TOLERANCE_DAYS): Boolean {
        val day = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val safePayday = paydayDay.coerceIn(1, 28)
        return (-1..1).any { monthOffset ->
            val payday = (day.clone() as Calendar).apply {
                add(Calendar.MONTH, monthOffset)
                set(Calendar.DAY_OF_MONTH, safePayday)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            abs(day.timeInMillis - payday.timeInMillis) <= (toleranceDays * 24L + 12L) * 3_600_000L
        }
    }

    fun looksLikeSalaryAmount(amount: Double, expectedSalaries: List<Double>): Boolean =
        expectedSalaries.filter { it > 0.0 }.any { abs(amount - it) <= it * SALARY_AMOUNT_TOLERANCE }

    /**
     * Order: explicit per-diem wording, explicit salary wording, the user's earlier choice for this
     * payer, then a salary-sized credit near payday. Anything else is extra money.
     */
    fun classify(
        text: String,
        amount: Double,
        timestampMillis: Long,
        paydayDay: Int,
        expectedSalaries: List<Double>,
        learnedKind: IncomeKind? = null
    ): IncomeKind = when {
        hasPerDiemKeyword(text) -> IncomeKind.PER_DIEM
        hasSalaryKeyword(text) -> IncomeKind.SALARY
        learnedKind != null -> learnedKind
        looksLikeSalaryAmount(amount, expectedSalaries) && isNearPayday(timestampMillis, paydayDay) -> IncomeKind.SALARY
        else -> IncomeKind.EXTRA
    }
}
