package com.gzesl.masareef.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.repository.MizanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives incoming SMS (android.provider.Telephony.SMS_RECEIVED) and records the ones that are
 * completed bank purchases/debits. Everything runs on the device; nothing is sent anywhere.
 */
class BankSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }
            .getOrNull()
            ?.filterNotNull()
            .orEmpty()
        if (parts.isEmpty()) return

        // A long SMS arrives in several parts from the same sender: join them back together.
        val messages = parts
            .groupBy { it.displayOriginatingAddress ?: it.originatingAddress.orEmpty() }
            .map { (sender, pieces) ->
                sender to pieces.joinToString("") { it.displayMessageBody ?: it.messageBody.orEmpty() }
            }
            .filter { (_, body) -> body.isNotBlank() }
        if (messages.isEmpty()) return

        val receivedAt = System.currentTimeMillis()
        val pending = goAsync()
        scope.launch {
            try {
                val repo = MizanRepository(MizanDatabase.getInstance(context.applicationContext).mizanDao())
                repo.ensureSeeded()
                messages.forEach { (sender, body) ->
                    runCatching { repo.recordIncomingSms(sender, body, receivedAt) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun hasSmsPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
                PackageManager.PERMISSION_GRANTED
    }
}
