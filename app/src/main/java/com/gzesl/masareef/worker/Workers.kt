package com.gzesl.masareef.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gzesl.masareef.BuildConfig
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.network.GitHubUpdateChecker
import com.gzesl.masareef.network.UpdateCheckResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class DailySpendSummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = MizanDatabase.getInstance(applicationContext).mizanDao()
        val repo = MizanRepository(dao)
        repo.ensureSeeded()

        val settings = repo.getSettingsOnce()
        if (!settings.dailyAlertEnabled) return Result.success()

        val cycle = PaydayCycleEngine.cycleForTimestamp(paydayDay = settings.paydayDay)
        val salary = repo.observeCycleSalaryOverride(cycle.cycleKey).first()?.salaryAmount
            ?: settings.monthlySalary
        val obligations = repo.activeObligationsFlow.first()
        val statuses = repo.observeObligationStatusesForCycle(cycle.cycleKey).first()
        val debts = repo.allDebtsFlow.first()
        val expenses = repo.observeExpensesForCycle(cycle.cycleKey).first()

        val summary = PaydayCycleEngine.calculateBudgetSummary(
            cycle = cycle,
            salary = salary,
            obligations = obligations,
            statuses = statuses,
            debts = debts,
            expensesInCycle = expenses,
            fuelMonthlyBudget = settings.fuelMonthlyBudget,
            fuelBudgetMode = FuelBudgetMode.fromName(settings.fuelBudgetMode),
            extraIncome = repo.totalIncomeForCycle(cycle.cycleKey)
        )
        val fuel = summary.fuel
        val fuelNote = when {
            !fuel.isEnabled -> ""
            fuel.isOverBudget -> " • تجاوزت مخصص البنزين بـ ${PaydayCycleEngine.formatSar(fuel.overspent)}"
            else -> " • متبقي البنزين: ${PaydayCycleEngine.formatSar(fuel.remaining)}"
        }

        val title: String
        val body: String
        if (summary.isCycleDeficit) {
            title = "تنبيه: عجز في ميزانية الدورة"
            body = "تجاوزت المصاريف الميزانية المتاحة للدورة. المتبقي للصرف: ${PaydayCycleEngine.formatSar(summary.remainingSpendableBalance)}"
        } else if (summary.isOverspendingToday) {
            title = "تنبيه تجاوز الحد اليومي"
            body = "صرفت اليوم ${PaydayCycleEngine.formatSar(summary.todayExpenses)} والحد الآمن كان ${PaydayCycleEngine.formatSar(summary.safeDailySpend)}. تبقى ${cycle.remainingDays} يوماً حتى الراتب."
        } else {
            title = "ملخص مصاريف اليومي"
            body = "صرف اليوم: ${PaydayCycleEngine.formatSar(summary.todayExpenses)} • حدك الآمن: ${PaydayCycleEngine.formatSar(summary.safeDailySpend)} • المتبقي للدورة: ${PaydayCycleEngine.formatSar(summary.remainingSpendableBalance)}$fuelNote"
        }

        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_DAILY,
            notificationId = 1001,
            title = title,
            body = body
        )
        return Result.success()
    }
}

class RecurringBillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = MizanDatabase.getInstance(applicationContext).mizanDao()
        val repo = MizanRepository(dao)
        repo.ensureSeeded()

        val settings = repo.getSettingsOnce()
        if (!settings.billReminderEnabled) return Result.success()

        val cycle = PaydayCycleEngine.cycleForTimestamp(paydayDay = settings.paydayDay)
        val obligations = repo.activeObligationsFlow.first()
        val statusMap = repo.observeObligationStatusesForCycle(cycle.cycleKey)
            .first()
            .associateBy { it.obligationId }

        val unpaid = obligations.filter { statusMap[it.id]?.isPaid != true }
        if (unpaid.isNotEmpty() && cycle.elapsedDays >= 3) {
            val totalUnpaid = unpaid.sumOf { statusMap[it.id]?.amount ?: it.defaultAmount }
            val names = unpaid.take(3).joinToString("، ") { it.name }
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_BILLS,
                notificationId = 1002,
                title = "تذكير بالالتزامات الشهرية (${unpaid.size})",
                body = "متبقي لديك $names بإجمالي ${PaydayCycleEngine.formatSar(totalUnpaid)} للدورة الحالية."
            )
        }
        return Result.success()
    }
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = MizanDatabase.getInstance(applicationContext).mizanDao()
        val repo = MizanRepository(dao)
        repo.ensureSeeded()

        val settings = repo.getSettingsOnce()
        if (!settings.autoUpdateCheckEnabled) return Result.success()

        val result = GitHubUpdateChecker.checkLatestRelease(
            currentVersionName = BuildConfig.VERSION_NAME
        )

        if (result is UpdateCheckResult.UpdateAvailable &&
            result.latestVersion != settings.lastKnownRemoteVersion
        ) {
            repo.updateSettings { it.copy(lastKnownRemoteVersion = result.latestVersion) }
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_UPDATES,
                notificationId = 1003,
                title = "يتوفر تحديث جديد (${result.latestVersion})",
                body = "افتح الإعدادات واضغط «البحث عن تحديث» لتنزيل الإصدار الجديد وتثبيته."
            )
        }
        return Result.success()
    }
}

object WorkScheduler {
    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)

        val dailyWork = PeriodicWorkRequestBuilder<DailySpendSummaryWorker>(
            24, TimeUnit.HOURS
        ).setInitialDelay(6, TimeUnit.HOURS).build()

        val billsWork = PeriodicWorkRequestBuilder<RecurringBillReminderWorker>(
            24, TimeUnit.HOURS
        ).setInitialDelay(12, TimeUnit.HOURS).build()

        val updateWork = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
            12, TimeUnit.HOURS
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()

        wm.enqueueUniquePeriodicWork(
            "mizan_daily_summary",
            ExistingPeriodicWorkPolicy.KEEP,
            dailyWork
        )
        wm.enqueueUniquePeriodicWork(
            "mizan_bill_reminders",
            ExistingPeriodicWorkPolicy.KEEP,
            billsWork
        )
        wm.enqueueUniquePeriodicWork(
            "mizan_update_check",
            ExistingPeriodicWorkPolicy.UPDATE,
            updateWork
        )
    }
}
