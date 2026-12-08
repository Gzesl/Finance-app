package com.gzesl.masareef

import android.app.Application
import androidx.work.Configuration
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.worker.NotificationHelper
import com.gzesl.masareef.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MizanApplication : Application(), Configuration.Provider {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: MizanDatabase by lazy { MizanDatabase.getInstance(this) }
    val repository: MizanRepository by lazy { MizanRepository(database.mizanDao()) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        appScope.launch {
            repository.ensureSeeded()
            runCatching { repository.cleanUpNotificationEntries() }
        }
        runCatching {
            WorkScheduler.scheduleAll(this)
        }
    }
}
