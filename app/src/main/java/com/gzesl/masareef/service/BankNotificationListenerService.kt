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
        // A group summary repeats its children's content; ongoing notifications are not alerts.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (sbn.isOngoing) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val subText = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
        ).joinToString("\n")
        val postedAt = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()

        // SMS apps group several messages into one inbox-style notification, one message per line.
        // Some bank apps instead spread ONE message over several lines ("شراء PoS" / "بـSAR 18" / "من ...").
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString().trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val bodies = when {
            lines.size > 1 && lines.count { BankMessageParser.containsAmount(it) } >= 2 -> lines
            lines.size > 1 -> listOf(lines.joinToString("\n"))
            !bigText.isNullOrBlank() -> listOf(bigText)
            !text.isNullOrBlank() -> listOf(text)
            else -> lines
        }

        val candidates = bodies.filter { BankMessageParser.isLikelyBankNotification(pkg, title, it) }
        if (candidates.isEmpty()) return

        serviceScope.launch {
            val repo = MizanRepository(MizanDatabase.getInstance(applicationContext).mizanDao())
            repo.ensureSeeded()
            candidates.forEach { body ->
                runCatching {
                    repo.recordIncomingBankAlert(
                        packageName = pkg,
                        title = title,
                        body = body,
                        extraText = subText,
                        postedAtMillis = postedAt
                    )
                }
            }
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
