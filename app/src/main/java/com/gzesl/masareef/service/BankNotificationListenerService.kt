package com.gzesl.masareef.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.domain.BankMessageParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BankNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val combined = "$title\n$text".trim()

        if (combined.isBlank()) return
        if (!BankMessageParser.isLikelyBankNotification(pkg, title, text)) return

        val parsed = BankMessageParser.parse(combined) ?: return
        if (!parsed.isExpenseTransaction) return

        serviceScope.launch {
            val dao = MizanDatabase.getInstance(applicationContext).mizanDao()
            val repo = MizanRepository(dao)
            repo.ensureSeeded()
            repo.recordIncomingBankAlert(
                packageName = pkg,
                title = title.ifBlank { "إشعار بنكي" },
                rawText = combined,
                parsedAmount = parsed.amount,
                parsedMerchant = parsed.merchant,
                suggestedCategory = parsed.suggestedCategory
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, BankNotificationListenerService::class.java)
            return enabledListeners.contains(componentName.flattenToString()) ||
                enabledListeners.contains(componentName.flattenToShortString())
        }
    }
}
