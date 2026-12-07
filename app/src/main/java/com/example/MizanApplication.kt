package com.example

import android.app.Application
import androidx.work.Configuration
import com.example.data.local.MizanDatabase
import com.example.data.repository.MizanRepository
import com.example.worker.NotificationHelper
import com.example.worker.WorkScheduler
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
        }
        runCatching {
            WorkScheduler.scheduleAll(this)
        }
    }
}
