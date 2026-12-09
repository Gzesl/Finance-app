package com.gzesl.masareef.domain

/**
 * How the monthly fuel amount affects the payday budget.
 *
 * Either way, every fuel purchase is counted exactly once.
 */
enum class FuelBudgetMode(val arabicLabel: String, val arabicDescription: String) {
    /** Fuel is a spending target only: purchases reduce the free balance like any other expense. */
    TRACK(
        arabicLabel = "متابعة فقط",
        arabicDescription = "لا يُخصم شيء مسبقاً؛ كل عملية بنزين تُخصم من المتبقي عند حدوثها، والخانة تُظهر كم صرفت من حدّك الشهري."
    ),

    /** Fuel is an envelope set aside from salary: purchases draw from it, and only overspend hits the free balance. */
    RESERVE(
        arabicLabel = "مبلغ محجوز من الراتب",
        arabicDescription = "يُحجز مبلغ البنزين من الراتب أول الدورة، وتُسحب منه عمليات البنزين دون خصمها مرة ثانية. ما يتجاوز المبلغ فقط يُخصم من المتبقي."
    );

    companion object {
        fun fromName(value: String?): FuelBudgetMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: TRACK
    }
}

data class FuelBudgetStatus(
    val monthlyBudget: Double,
    val mode: FuelBudgetMode,
    /** All fuel purchases in this payday cycle. */
    val spent: Double,
    val purchaseCount: Int,
    /** Amount set aside from salary before spending (RESERVE mode only). */
    val reservedFromSalary: Double,
    /** Part of [spent] that reduced the free balance. */
    val chargedToBalance: Double
) {
    val isEnabled: Boolean get() = monthlyBudget > 0.0
    val remaining: Double get() = (monthlyBudget - spent).coerceAtLeast(0.0)
    val overspent: Double get() = (spent - monthlyBudget).coerceAtLeast(0.0)
    val isOverBudget: Boolean get() = isEnabled && overspent > 0.01
    val usedRatio: Float
        get() = if (monthlyBudget <= 0.0) 0f else (spent / monthlyBudget).toFloat().coerceIn(0f, 1f)
}
